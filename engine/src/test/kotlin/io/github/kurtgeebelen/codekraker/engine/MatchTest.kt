package io.github.kurtgeebelen.codekraker.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class MatchTest {
    private fun joined(rules: Rules = classic): TwoPhones {
        val p = TwoPhones(rules)
        p.connect()
        p.deliverAll()
        return p
    }

    /** Plays a game to the end: the breaker guesses 1111 until the last guess, which is [lastGuess]. */
    private fun TwoPhones.play(secret: String, guesses: Int, lastGuess: String) {
        act(maker) { it.setCode(code(secret), "s", manual = false) }
        deliverAll()
        repeat(guesses - 1) {
            act(breaker) { it.guess(code("1111")) }
            deliverAll()
        }
        act(breaker) { it.guess(code(lastGuess)) }
        deliverAll()
    }

    @Test
    fun `only the host starts games, once someone joined and no game runs`() {
        val lonely = Match(Role.HOST, Player("h", "Host"), classic)
        assertFalse(lonely.canStartGame, "nobody joined yet")
        val p = joined()
        assertTrue(p.host.canStartGame)
        assertFalse(p.guest.canStartGame)
        assertFailsWith<IllegalStateException> { p.guest.newGame("x", hostMakes = true) }
        p.newGame(hostMakes = false)
        p.deliverAll()
        assertFalse(p.host.canStartGame, "a game runs")
        assertFailsWith<IllegalStateException> { p.host.newGame("x", hostMakes = true) }
        assertEquals(Role.GUEST, p.maker)
    }

    @Test
    fun `the maker gets a point per guess, and one more if the code was not cracked`() {
        val p = joined()
        assertEquals(Score(0, 0), p.host.score)
        assertTrue(p.host.hostMakesNext, "the host makes the first code if they take turns")
        p.newGame(hostMakes = true)
        p.deliverAll()
        p.play("1234", guesses = 3, lastGuess = "1234")
        assertEquals(Score(3, 0), p.host.score)
        assertEquals(Score(0, 3), p.guest.score)

        assertFalse(p.host.hostMakesNext)
        p.newGame(hostMakes = false)
        p.deliverAll()
        assertEquals(Score(0, 3), p.guest.score, "the score goes along with the new game")
        p.play("6543", guesses = 10, lastGuess = "1111")
        assertEquals(Score(3, 11), p.host.score)
        assertEquals(Score(11, 3), p.guest.score)
    }

    @Test
    fun `a third phone is turned away, the same phone may come back`() {
        val p = joined()
        assertFalse(p.host.accepts(Message.Hello(PROTOCOL_VERSION, Player("other", "Other"))))
        assertTrue(p.host.accepts(Message.Hello(PROTOCOL_VERSION, Player("guest-id", "Guest, renamed"))))
        assertEquals(MatchEvent.BUSY, p.guest.receive(Message.Busy).event)
    }

    @Test
    fun `a phone with another version is noticed`() {
        val host = Match(Role.HOST, Player("h", "Host"), classic)
        assertEquals(MatchEvent.VERSION_MISMATCH, host.receive(Message.Hello(PROTOCOL_VERSION + 1, Player("g", "Guest"))).event)
    }

    @Test
    fun `leaving is noticed`() {
        assertEquals(MatchEvent.OPPONENT_LEFT, joined().host.receive(Message.Bye).event)
    }

    @Test
    fun `messages about an earlier game are ignored`() {
        val p = joined()
        p.newGame(hostMakes = true)
        p.deliverAll()
        p.play("1234", guesses = 1, lastGuess = "1234")
        p.newGame(hostMakes = false)
        p.deliverAll()
        val before = p.host
        assertEquals(before, p.host.receive(Message.Guess("game-1", 1, "1234")).match)
        assertEquals(before, p.host.receive(Message.NewGame(before.duel!!.info)).match)
    }

    @Test
    fun `a guest that was away gets the new game when it comes back`() {
        val p = joined()
        p.newGame(hostMakes = true)
        p.deliverAll()
        p.play("1234", guesses = 2, lastGuess = "1234")
        p.connect() // The guest left the Wi-Fi; the host starts a new game meanwhile.
        p.newGame(hostMakes = false)
        p.connect()
        p.deliverAll()
        assertEquals(p.host.duel!!.info, p.guest.duel!!.info)
        assertEquals(Score(0, 2), p.guest.score)
    }

    @Test
    fun `a saved match loads the same, at every step of a game`() {
        for (manual in listOf(false, true)) for (hostMakes in listOf(true, false)) {
            val p = joined()
            val saves = mutableListOf<Match>()
            fun saveBoth() {
                saves += p.host
                saves += p.guest
            }
            saveBoth()
            p.newGame(hostMakes)
            p.deliverAll()
            saveBoth()
            p.act(p.maker) { it.setCode(code("1234"), "salt", manual) }
            p.deliverAll()
            saveBoth()
            for (guess in listOf("1111", "4321", "1234")) {
                p.act(p.breaker) { it.guess(code(guess)) }
                saveBoth()
                p.deliverAll()
                saveBoth()
                if (manual) {
                    p.act(p.maker) { it.answer(Feedback.of(code("1234"), code(guess))) }
                    p.deliverAll()
                    saveBoth()
                }
            }
            assertTrue(p.host.duel!!.isOver)
            for (match in saves) assertEquals(match, Match.fromJson(match.toJson()), "manual $manual, host makes $hostMakes")
        }
    }

    @Test
    fun `broken saves don't load`() {
        assertNull(Match.fromJson("nonsense"))
        val p = joined()
        p.newGame(hostMakes = true)
        p.act(Role.HOST) { it.setCode(code("1234"), "salt", manual = false) }
        val json = p.host.toJson()
        assertNotNull(Match.fromJson(json))
        assertNull(Match.fromJson(json.replace("\"version\":1", "\"version\":2")))
        assertNull(Match.fromJson(json.replace("\"secret\":\"1234\"", "\"secret\":\"1237\"")), "not a code")
    }
}
