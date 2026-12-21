package io.github.kurtgeebelen.codekraker.net

import android.content.Context
import android.net.nsd.NsdManager
import android.net.nsd.NsdServiceInfo
import android.os.Build
import android.util.Log
import io.github.kurtgeebelen.codekraker.engine.PROTOCOL_VERSION
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

private const val TAG = "CodekrakerNet"

/** DNS-SD service type of a Codekraker game on the local network. */
private const val SERVICE_TYPE = "_codekraker._tcp"

/**
 * Finding the other phone with Android's network service discovery (mDNS/DNS-SD, as
 * printers and smart speakers use), and connecting over TCP. Local network only: nothing
 * goes to the internet.
 */
class NsdNetwork(context: Context) : Network {
    private val nsd = context.getSystemService(NsdManager::class.java)
    private val executor = context.mainExecutor

    override fun host(name: String, hostId: String): Flow<Link> = callbackFlow {
        val server = withContext(Dispatchers.IO) { ServerSocket(0) }
        val info = NsdServiceInfo().apply {
            serviceName = name.take(60)
            serviceType = SERVICE_TYPE
            port = server.localPort
            setAttribute("id", hostId)
            setAttribute("v", PROTOCOL_VERSION.toString())
        }
        val listener = object : NsdManager.RegistrationListener {
            override fun onServiceRegistered(info: NsdServiceInfo) {
                Log.i(TAG, "Offering ${info.serviceName}")
            }
            override fun onRegistrationFailed(info: NsdServiceInfo, error: Int) {
                Log.w(TAG, "Offering failed: $error")
                close(IOException("NSD registration failed: $error"))
            }
            override fun onServiceUnregistered(info: NsdServiceInfo) = Unit
            override fun onUnregistrationFailed(info: NsdServiceInfo, error: Int) = Unit
        }
        nsd.registerService(info, NsdManager.PROTOCOL_DNS_SD, listener)
        launch(Dispatchers.IO) {
            while (isActive) {
                val socket = try {
                    server.accept()
                } catch (e: IOException) {
                    break // The server socket was closed.
                }
                Log.i(TAG, "A phone connected")
                send(SocketLink(socket))
            }
        }
        awaitClose {
            quietly { nsd.unregisterService(listener) }
            quietly { server.close() }
        }
    }

    override fun browse(): Flow<List<Offer>> = callbackFlow {
        val offers = LinkedHashMap<String, Offer>() // By service name; guarded by itself.
        val watchers = HashMap<String, Any>() // Resolution callbacks (API 34+), to stop them.
        fun publish() = trySend(synchronized(offers) { offers.values.toList() })
        fun found(info: NsdServiceInfo, address: InetAddress?, port: Int) {
            val id = info.attributes["id"]?.decodeToString() ?: return
            if (address == null) return
            synchronized(offers) { offers[info.serviceName] = Offer(info.serviceName, id, address, port) }
            publish()
        }
        fun lost(serviceName: String) {
            synchronized(offers) { offers.remove(serviceName) }
            publish()
        }
        val resolver = OldResolver(nsd) { info -> found(info, @Suppress("DEPRECATION") info.host, info.port) }

        val discovery = object : NsdManager.DiscoveryListener {
            override fun onDiscoveryStarted(serviceType: String) {
                Log.i(TAG, "Looking for games")
            }
            override fun onDiscoveryStopped(serviceType: String) = Unit
            override fun onStartDiscoveryFailed(serviceType: String, error: Int) {
                Log.w(TAG, "Looking failed: $error")
                close(IOException("NSD discovery failed: $error"))
            }
            override fun onStopDiscoveryFailed(serviceType: String, error: Int) = Unit

            override fun onServiceFound(info: NsdServiceInfo) {
                Log.i(TAG, "Found ${info.serviceName}")
                if (Build.VERSION.SDK_INT >= 34) {
                    val callback = object : NsdManager.ServiceInfoCallback {
                        override fun onServiceInfoCallbackRegistrationFailed(error: Int) = Unit
                        override fun onServiceUpdated(updated: NsdServiceInfo) {
                            val address = updated.hostAddresses.firstOrNull { it is Inet4Address } ?: updated.hostAddresses.firstOrNull()
                            found(updated, address, updated.port)
                        }
                        override fun onServiceLost() = lost(info.serviceName)
                        override fun onServiceInfoCallbackUnregistered() = Unit
                    }
                    synchronized(watchers) { watchers.put(info.serviceName, callback) }
                    quietly { nsd.registerServiceInfoCallback(info, executor, callback) }
                } else {
                    resolver.resolve(info)
                }
            }

            override fun onServiceLost(info: NsdServiceInfo) {
                Log.i(TAG, "Lost ${info.serviceName}")
                lost(info.serviceName)
                if (Build.VERSION.SDK_INT >= 34) stopWatching(watchers, info.serviceName)
            }
        }
        publish()
        nsd.discoverServices(SERVICE_TYPE, NsdManager.PROTOCOL_DNS_SD, discovery)
        awaitClose {
            quietly { nsd.stopServiceDiscovery(discovery) }
            if (Build.VERSION.SDK_INT >= 34) synchronized(watchers) { watchers.keys.toList() }.forEach { stopWatching(watchers, it) }
        }
    }

    private fun stopWatching(watchers: HashMap<String, Any>, serviceName: String) {
        if (Build.VERSION.SDK_INT < 34) return
        val callback = synchronized(watchers) { watchers.remove(serviceName) } as? NsdManager.ServiceInfoCallback ?: return
        quietly { nsd.unregisterServiceInfoCallback(callback) }
    }

    override suspend fun connect(offer: Offer): Link? = withContext(Dispatchers.IO) {
        val address = offer.address ?: return@withContext null
        try {
            val socket = Socket()
            socket.connect(InetSocketAddress(address, offer.port), 5_000)
            Log.i(TAG, "Connected to ${offer.name}")
            SocketLink(socket)
        } catch (e: IOException) {
            Log.w(TAG, "Connecting to ${offer.name} failed: $e")
            null
        }
    }
}

/** Before Android 14, NsdManager resolves one service at a time: queue them. */
private class OldResolver(private val nsd: NsdManager, private val onResolved: (NsdServiceInfo) -> Unit) {
    private val queue = ArrayDeque<NsdServiceInfo>()
    private var busy = false

    @Synchronized
    fun resolve(info: NsdServiceInfo) {
        queue.addLast(info)
        next()
    }

    @Synchronized
    private fun done() {
        busy = false
        next()
    }

    @Suppress("DEPRECATION")
    private fun next() {
        if (busy) return
        val info = queue.removeFirstOrNull() ?: return
        busy = true
        nsd.resolveService(
            info,
            object : NsdManager.ResolveListener {
                override fun onResolveFailed(info: NsdServiceInfo, error: Int) = done()
                override fun onServiceResolved(info: NsdServiceInfo) {
                    onResolved(info)
                    done()
                }
            },
        )
    }
}
