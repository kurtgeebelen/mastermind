package io.github.kurtgeebelen.codekraker.net

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.Socket

/**
 * A connection to the other phone that carries lines of text (one message per line). The
 * game only sees this interface, so another way to connect (Bluetooth) can be added later.
 */
interface Link {
    /** Queues [line] to be sent; lines go out in order. Ignored once the link is closed. */
    fun send(line: String)

    /** The next line from the other phone, or null once the connection is closed or dead. */
    suspend fun receive(): String?

    /** Closes the connection, after sending what is still queued (within a second). */
    fun close()
}

/**
 * A [Link] over a TCP socket. Both sides send an empty line every [heartbeatMillis]; when
 * nothing at all arrives for [timeoutMillis], the connection counts as dead. Without that, a
 * phone that walked out of the Wi-Fi would only be noticed after minutes.
 */
class SocketLink(
    private val socket: Socket,
    heartbeatMillis: Long = 2_000,
    timeoutMillis: Int = 8_000,
) : Link {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val outgoing = Channel<String>(Channel.UNLIMITED)
    private val reader = socket.getInputStream().bufferedReader(Charsets.UTF_8)
    private val writer = socket.getOutputStream().bufferedWriter(Charsets.UTF_8)

    init {
        socket.soTimeout = timeoutMillis
        socket.tcpNoDelay = true
        scope.launch {
            try {
                for (line in outgoing) {
                    writer.write(line)
                    writer.write("\n")
                    writer.flush()
                }
            } catch (e: IOException) {
                // The connection is gone; receive() notices too.
            }
            quietly { socket.close() }
        }
        scope.launch {
            while (isActive) {
                delay(heartbeatMillis)
                outgoing.trySend("")
            }
        }
    }

    override fun send(line: String) {
        outgoing.trySend(line)
    }

    override suspend fun receive(): String? = withContext(Dispatchers.IO) {
        try {
            while (true) {
                val line = reader.readLine() ?: return@withContext null
                if (line.isNotEmpty()) return@withContext line // Empty lines are heartbeats.
            }
            @Suppress("UNREACHABLE_CODE")
            null
        } catch (e: IOException) {
            null // Closed, reset, or nothing heard for too long.
        }
    }

    override fun close() {
        outgoing.close() // The writer sends what is queued, then closes the socket.
        scope.launch {
            delay(1_000)
            quietly { socket.close() }
            scope.cancel()
        }
    }
}

/** Runs [block], ignoring any error: for closing and unregistering, where a failure changes nothing. */
internal inline fun quietly(block: () -> Unit) {
    try {
        block()
    } catch (e: Exception) {
        // Already closed or gone.
    }
}
