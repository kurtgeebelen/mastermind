package io.github.kurtgeebelen.codekraker

import io.github.kurtgeebelen.codekraker.net.SocketLink
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket

/** The TCP link, over real sockets on this computer's loopback network. */
class SocketLinkTest {
    private val server = ServerSocket(0, 1, InetAddress.getLoopbackAddress())

    @After fun tearDown() = server.close()

    private fun connectedPair(heartbeatMillis: Long = 100, timeoutMillis: Int = 2_000): Pair<SocketLink, SocketLink> {
        val client = Socket(InetAddress.getLoopbackAddress(), server.localPort)
        val accepted = server.accept()
        return SocketLink(client, heartbeatMillis, timeoutMillis) to SocketLink(accepted, heartbeatMillis, timeoutMillis)
    }

    @Test
    fun `lines arrive in order, in both directions, and heartbeats are not lines`() = runBlocking {
        val (a, b) = connectedPair()
        repeat(20) { a.send("""{"n":$it}""") }
        b.send("pong")
        withTimeout(5_000) {
            repeat(20) { assertEquals("""{"n":$it}""", b.receive()) }
            assertEquals("pong", a.receive())
        }
        Thread.sleep(400) // A few heartbeats pass.
        a.send("after")
        assertEquals("after", withTimeout(5_000) { b.receive() })
        a.close()
        b.close()
    }

    @Test
    fun `a peer that falls silent counts as gone`() = runBlocking {
        val client = Socket(InetAddress.getLoopbackAddress(), server.localPort)
        val silent = server.accept() // Never writes, not even heartbeats.
        val link = SocketLink(client, heartbeatMillis = 100, timeoutMillis = 500)
        val started = System.currentTimeMillis()
        assertNull(withTimeout(5_000) { link.receive() })
        assertTrue(System.currentTimeMillis() - started >= 400)
        silent.close()
        link.close()
    }

    @Test
    fun `closing sends what is queued first, then the other side sees the end`() = runBlocking {
        val (a, b) = connectedPair()
        a.send("bye")
        a.close()
        withTimeout(5_000) {
            assertEquals("bye", b.receive())
            assertNull(b.receive())
        }
        b.close()
    }
}
