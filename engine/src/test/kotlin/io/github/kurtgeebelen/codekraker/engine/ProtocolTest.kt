package io.github.kurtgeebelen.codekraker.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

/**
 * Pins the messages between two phones. If this test fails, a phone with the new app can't
 * play with one that has the old app: raise PROTOCOL_VERSION, then update the expectations.
 */
class ProtocolTest {
    private val info = GameInfo("g1", classic, hostMakes = true, hostPoints = 3, guestPoints = 5)

    @Test
    fun `the wire format is fixed`() {
        val expected = mapOf<Message, String>(
            Message.Hello(1, Player("id1", "Anna's phone"), info, rows = 2) to
                """{"type":"hello","protocol":1,"player":{"id":"id1","name":"Anna's phone"},"game":{"id":"g1","rules":{"pegs":4,"colors":6,"repeats":true,"rows":10},"hostMakes":true,"hostPoints":3,"guestPoints":5},"rows":2}""",
            Message.Hello(1, Player("id1", "P")) to """{"type":"hello","protocol":1,"player":{"id":"id1","name":"P"}}""",
            Message.Busy to """{"type":"busy"}""",
            Message.NewGame(GameInfo("g2", easy, hostMakes = false)) to
                """{"type":"new","game":{"id":"g2","rules":{"pegs":4,"colors":6,"repeats":false,"rows":10},"hostMakes":false}}""",
            Message.Ready("g1", "abc", manual = true) to """{"type":"ready","game":"g1","commitment":"abc","manual":true}""",
            Message.Guess("g1", 0, "1123") to """{"type":"guess","game":"g1","n":0,"code":"1123"}""",
            Message.Answer("g1", 0, "1123", 1, 2) to """{"type":"answer","game":"g1","n":0,"code":"1123","black":1,"white":2}""",
            Message.Reveal("g1", "1234", "salt") to """{"type":"reveal","game":"g1","code":"1234","salt":"salt"}""",
            Message.Bye to """{"type":"bye"}""",
        )
        for ((message, json) in expected) {
            assertEquals(json, Protocol.encode(message))
            assertEquals(message, Protocol.decode(json))
        }
    }

    @Test
    fun `unknown fields are ignored, garbage is not a message`() {
        assertEquals(Message.Bye, Protocol.decode("""{"type":"bye","later":42}"""))
        assertNull(Protocol.decode("hello"))
        assertNull(Protocol.decode("""{"type":"teleport"}"""))
        assertNull(Protocol.decode("""{"type":"new","game":{"id":"g","rules":{"pegs":4,"colors":1,"repeats":true,"rows":10},"hostMakes":true}}"""), "impossible rules")
    }

    @Test
    fun `the fingerprint of a code is fixed, and depends on the code and the salt`() {
        assertEquals("cca02f2304526890c6a60f5cd7e2a03f9d87ab37af0c2ab451e65968380d11fd", Protocol.commitment(code("1234"), "salt"))
        assertNotEquals(Protocol.commitment(code("1234"), "salt"), Protocol.commitment(code("1243"), "salt"))
        assertNotEquals(Protocol.commitment(code("1234"), "salt"), Protocol.commitment(code("1234"), "pepper"))
    }
}
