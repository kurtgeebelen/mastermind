package io.github.kurtgeebelen.codekraker.net

import kotlinx.coroutines.flow.Flow
import java.net.InetAddress

/** A game offered by a phone on the local network. [hostId] is the host's player id. */
data class Offer(val name: String, val hostId: String, val address: InetAddress? = null, val port: Int = 0)

/** How phones find each other and connect. On the phone: [NsdNetwork]; in tests: an in-memory fake. */
interface Network {
    /**
     * Offers a game on the local network under [name] while the flow is collected, and emits
     * every phone that connects. Stops offering when the collector stops.
     */
    fun host(name: String, hostId: String): Flow<Link>

    /** The games offered on the local network, updated live while collected. */
    fun browse(): Flow<List<Offer>>

    /** Connects to [offer]; null if that fails. */
    suspend fun connect(offer: Offer): Link?
}
