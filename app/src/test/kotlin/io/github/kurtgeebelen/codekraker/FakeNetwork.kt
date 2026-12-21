package io.github.kurtgeebelen.codekraker

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.ViewModelStore
import io.github.kurtgeebelen.codekraker.net.Link
import io.github.kurtgeebelen.codekraker.net.Network
import io.github.kurtgeebelen.codekraker.net.Offer
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

/** One end of an in-memory connection. [close] delivers what was sent first; [drop] loses it, like a dead network. */
class MemoryLink private constructor(private val inbox: Channel<String>) : Link {
    private lateinit var peer: MemoryLink
    private var closed = false

    override fun send(line: String) {
        if (!closed) peer.inbox.trySend(line)
    }

    override suspend fun receive(): String? = inbox.receiveCatching().getOrNull()

    override fun close() {
        if (closed) return
        closed = true
        inbox.close()
        peer.closed = true
        peer.inbox.close() // What was already sent can still be read.
    }

    /** The connection dies: both sides lose whatever was in flight. */
    fun drop() {
        closed = true
        peer.closed = true
        inbox.cancel()
        peer.inbox.cancel()
    }

    companion object {
        fun pair(): Pair<MemoryLink, MemoryLink> {
            val a = MemoryLink(Channel(Channel.UNLIMITED))
            val b = MemoryLink(Channel(Channel.UNLIMITED))
            a.peer = b
            b.peer = a
            return a to b
        }
    }
}

/** A local network in memory, shared by the phones (view models) of a test. */
class FakeNetwork : Network {
    private class Hosted(val offer: Offer, val incoming: Channel<Link>)

    private val hosts = MutableStateFlow<Map<String, Hosted>>(emptyMap())
    private val links = mutableListOf<MemoryLink>()

    /** False: connecting fails, as when the other phone is out of reach. */
    var reachable = true

    override fun host(name: String, hostId: String): Flow<Link> = channelFlow {
        val incoming = Channel<Link>(Channel.UNLIMITED)
        hosts.update { it + (hostId to Hosted(Offer(name, hostId), incoming)) }
        try {
            for (link in incoming) send(link)
        } finally {
            hosts.update { it - hostId }
        }
    }

    override fun browse(): Flow<List<Offer>> = hosts.map { all -> all.values.map { it.offer } }

    override suspend fun connect(offer: Offer): Link? {
        if (!reachable) return null
        val hosted = hosts.value[offer.hostId] ?: return null
        val (mine, theirs) = MemoryLink.pair()
        links += mine
        links += theirs
        hosted.incoming.send(theirs)
        return mine
    }

    /** Every connection dies at once, e.g. the Wi-Fi blinked. */
    fun dropConnections() {
        links.forEach { it.drop() }
        links.clear()
    }
}

/** Ends a view model as Android does when its screen goes for good (e.g. the app is killed). */
fun ViewModel.destroy() {
    val store = ViewModelStore()
    val vm = this
    ViewModelProvider(
        store,
        object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = vm as T
        },
    )[vm::class.java]
    store.clear()
}

/** "game-1", "game-2", ...: fixed ids, so tests are repeatable. */
fun numbered(prefix: String): () -> String {
    var next = 1
    return { "$prefix-${next++}" }
}
