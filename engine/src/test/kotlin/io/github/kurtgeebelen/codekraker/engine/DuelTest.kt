package io.github.kurtgeebelen.codekraker.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DuelTest {
    /** Two phones, connected, with a game started by the host; [hostMakes] says who makes the code. */
    private fun started(rules: Rules = classic, hostMakes: Boolean = true): TwoPhones {
        val p = TwoPhones(rules)
        p.connect()
        p.deliverAll()
        p.newGame(hostMakes)
        p.deliverAll()
        return p
    }

    /**
     * One random step of [role]: the host starts a game when it may; the maker sets a random
     * code, and answers by hand when asked; the breaker guesses at random, and now and then
     * (peeking) the code itself, so some games are cracked.
     */
    private fun TwoPhones.actRandomly(role: Role, rng: Rng, manual: Boolean, lie: Boolean = false): Boolean {
        val match = match(role)
        if (match.duel == null) return role == Role.HOST && match.canStartGame && newGame(rng.nextInt(2) == 0)
        val duel = match.duel
        return when {
            duel.isMaker && duel.secret == null ->
                act(role) { it.setCode(Code.random(duel.rules, rng), "salt-${rng.nextInt(1000)}", manual) }
            duel.awaitsAnswer -> {
                val right = Feedback.of(duel.secret!!, duel.pending!!)
                val answer = if (lie && right.black > 0) Feedback(right.black - 1, right.white) else right
                act(role) { it.answer(answer) }
            }
            duel.canGuess -> {
                val secret = match(if (role == Role.HOST) Role.GUEST else Role.HOST).duel?.secret
                val guess = if (secret != null && rng.nextInt(6) == 0) secret else Code.random(duel.rules, rng)
                act(role) { it.guess(guess) }
            }
            else -> false
        }
    }

    private fun bothDone(p: TwoPhones) = p.host.duel?.verdict != null && p.guest.duel?.verdict != null

    private fun checkFinished(p: TwoPhones, verdict: Verdict = Verdict.RIGHT) {
        val host = p.host.duel!!
        val guest = p.guest.duel!!
        assertTrue(host.isOver && guest.isOver)
        assertEquals(host.board, guest.board)
        assertEquals(host.code, guest.code, "the breaker sees the code after the game")
        assertNotNull(host.code)
        assertEquals(verdict, host.verdict)
        assertEquals(verdict, guest.verdict)
        assertEquals(host.wrongRows, guest.wrongRows)
        assertEquals(p.host.score.mine, p.guest.score.theirs)
        assertEquals(p.host.score.theirs, p.guest.score.mine)
    }

    @Test
    fun `the guest gets the game from the host, and guessing starts once the code is set`() {
        val p = started(hostMakes = false)
        assertEquals(p.host.duel!!.info, p.guest.duel!!.info)
        assertEquals("Host", p.guest.opponent?.name)
        assertEquals(Part.MAKER, p.guest.duel!!.part)
        assertEquals(Part.BREAKER, p.host.duel!!.part)
        assertFalse(p.host.duel!!.canGuess, "no guess before the code is set")
        assertNull(p.host.guess(code("1234")))

        p.act(Role.GUEST) { it.setCode(code("1234"), "s", manual = false) }
        p.deliverAll()
        assertTrue(p.host.duel!!.canGuess)
        assertNull(p.host.duel!!.code, "the code itself stays secret")
        assertNull(p.guest.setCode(code("4321"), "s", manual = false), "the code is set once")
    }

    @Test
    fun `automatic answers come at once from the maker's phone`() {
        val p = started()
        p.act(Role.HOST) { it.setCode(code("1234"), "s", manual = false) }
        p.deliverAll()
        p.act(Role.GUEST) { it.guess(code("1243")) }
        assertFalse(p.guest.duel!!.canGuess, "no second guess before the answer")
        p.deliverAll()
        assertEquals(Row(code("1243"), fb("2b2w")), p.guest.duel!!.board.rows.single())
        assertEquals(p.host.duel!!.board, p.guest.duel!!.board)
        assertTrue(p.guest.duel!!.canGuess)
        p.act(Role.GUEST) { it.guess(code("1234")) }
        p.deliverAll()
        assertTrue(p.guest.duel!!.board.isCracked)
        checkFinished(p)
        assertEquals(Score(2, 0), p.host.score, "the maker gets a point per guess")
    }

    @Test
    fun `by hand, a guess waits for the maker's pins`() {
        val p = started()
        p.act(Role.HOST) { it.setCode(code("1234"), "s", manual = true) }
        p.deliverAll()
        assertTrue(p.guest.duel!!.manual, "the breaker knows the pins come by hand")
        p.act(Role.GUEST) { it.guess(code("1243")) }
        p.deliverAll()
        assertTrue(p.host.duel!!.awaitsAnswer)
        assertEquals(code("1243"), p.host.duel!!.pending)
        assertTrue(p.guest.duel!!.board.rows.isEmpty())
        assertNull(p.host.answer(Feedback(3, 2)), "more pins than pegs")
        p.act(Role.HOST) { it.answer(fb("2b2w")) }
        p.deliverAll()
        assertFalse(p.host.duel!!.awaitsAnswer)
        assertEquals(Row(code("1243"), fb("2b2w")), p.guest.duel!!.board.rows.single())
        assertNull(p.guest.answer(fb("0b0w")), "only the maker answers")
    }

    @Test
    fun `random games end the same on both phones, and every answer checks out`() {
        for (preset in Preset.entries) for (manual in listOf(false, true)) for (seed in 1L..15L) {
            val p = TwoPhones(preset.rules)
            val rng = Rng(seed)
            p.connect()
            var steps = 0
            while (!bothDone(p)) {
                check(++steps < 1_000) { "No end: $preset seed $seed" }
                p.deliverAll()
                if (!p.actRandomly(Role.HOST, rng, manual)) p.actRandomly(Role.GUEST, rng, manual)
            }
            checkFinished(p)
        }
    }

    @Test
    fun `dropped connections and killed apps lose nothing`() {
        for (preset in Preset.entries) for (manual in listOf(false, true)) for (seed in 1L..40L) {
            val p = TwoPhones(preset.rules)
            val rng = Rng(seed * 31)
            p.connect()
            var steps = 0
            while (!bothDone(p)) {
                check(++steps < 20_000) { "No end: $preset seed $seed" }
                when (rng.nextInt(20)) {
                    0 -> p.connect() // The connection drops; whatever was in flight is lost.
                    1 -> {
                        p.restart(if (rng.nextInt(2) == 0) Role.HOST else Role.GUEST)
                        p.connect()
                    }
                    in 2..7 -> p.deliverOne(Role.HOST)
                    in 8..13 -> p.deliverOne(Role.GUEST)
                    else -> if (!p.actRandomly(Role.HOST, rng, manual)) p.actRandomly(Role.GUEST, rng, manual)
                }
            }
            checkFinished(p)
        }
    }

    @Test
    fun `pins placed wrong by hand are marked after the game, on both phones`() {
        for (seed in 1L..20L) {
            val p = TwoPhones(classic)
            val rng = Rng(seed)
            p.connect()
            while (!bothDone(p)) {
                p.deliverAll()
                if (!p.actRandomly(Role.HOST, rng, manual = true, lie = true)) p.actRandomly(Role.GUEST, rng, manual = true, lie = true)
            }
            val duel = p.match(p.maker).duel!!
            val expected = duel.board.rows.indices.filter { Feedback.of(duel.secret!!, duel.board.rows[it].guess) != duel.board.rows[it].feedback }
            checkFinished(p, if (expected.isEmpty()) Verdict.RIGHT else Verdict.MISTAKES)
            assertEquals(expected, p.match(p.breaker).duel!!.wrongRows)
        }
    }

    @Test
    fun `mistakes stay hidden until the game is over`() {
        val p = started()
        p.act(Role.HOST) { it.setCode(code("1234"), "s", manual = true) }
        p.deliverAll()
        p.act(Role.GUEST) { it.guess(code("1111")) }
        p.deliverAll()
        p.act(Role.HOST) { it.answer(fb("0b0w")) } // Should be one black.
        p.deliverAll()
        assertNull(p.host.duel!!.verdict)
        assertEquals(emptyList(), p.host.duel!!.wrongRows)
        assertEquals(emptyList(), p.guest.duel!!.wrongRows)
    }

    @Test
    fun `a phone that changes its code during the game is caught at the end`() {
        val p = TwoPhones()
        // The host's app answers for 1234, but announced the fingerprint of 5566.
        p.tamper = { from, m -> if (from == Role.HOST && m is Message.Ready) m.copy(commitment = Protocol.commitment(code("5566"), "s")) else m }
        p.connect()
        p.deliverAll()
        p.newGame(hostMakes = true)
        p.act(Role.HOST) { it.setCode(code("1234"), "s", manual = false) }
        p.deliverAll()
        p.act(Role.GUEST) { it.guess(code("1234")) }
        p.deliverAll()
        assertEquals(Verdict.DISHONEST, p.guest.duel!!.verdict)
        assertEquals(Verdict.RIGHT, p.host.duel!!.verdict)
    }

    @Test
    fun `an app that answers wrong by itself is caught at the end`() {
        val p = TwoPhones()
        p.tamper = { from, m -> if (from == Role.HOST && m is Message.Answer && m.n == 0) m.copy(white = 0) else m }
        p.connect()
        p.deliverAll()
        p.newGame(hostMakes = true)
        p.act(Role.HOST) { it.setCode(code("1234"), "s", manual = false) }
        p.deliverAll()
        p.act(Role.GUEST) { it.guess(code("4321")) }
        p.deliverAll()
        p.act(Role.GUEST) { it.guess(code("1234")) }
        p.deliverAll()
        assertEquals(Verdict.DISHONEST, p.guest.duel!!.verdict)
        assertEquals(listOf(0), p.guest.duel!!.wrongRows)
    }

    private fun duel(part: Part, manual: Boolean = false): Duel {
        val info = GameInfo("g", classic, hostMakes = part == Part.MAKER)
        val duel = Duel(info, Role.HOST)
        return if (part == Part.MAKER) {
            duel.setCode(code("1234"), "s", manual).value
        } else {
            duel.receive(Message.Ready("g", Protocol.commitment(code("1234"), "s"), manual)).value
        }
    }

    @Test
    fun `impossible messages are refused`() {
        val maker = duel(Part.MAKER)
        val breaker = duel(Part.BREAKER)
        val waiting = breaker.guess(code("1111"))!!.value
        assertFailsWith<ProtocolException>("a guess out of step") { maker.receive(Message.Guess("g", 1, "1111")) }
        assertFailsWith<ProtocolException>("not a code") { maker.receive(Message.Guess("g", 0, "1117")) }
        assertFailsWith<ProtocolException>("a guess for the breaker") { breaker.receive(Message.Guess("g", 0, "1111")) }
        assertFailsWith<ProtocolException>("an answer for the maker") { maker.receive(Message.Answer("g", 0, "1111", 1, 0)) }
        assertFailsWith<ProtocolException>("an answer to another guess") { waiting.receive(Message.Answer("g", 0, "2222", 1, 0)) }
        assertFailsWith<ProtocolException>("too many pins") { waiting.receive(Message.Answer("g", 0, "1111", 4, 1)) }
        assertFailsWith<ProtocolException>("a changed code") { breaker.receive(Message.Ready("g", "other", false)) }
        assertFailsWith<ProtocolException>("the code before the end") { breaker.receive(Message.Reveal("g", "1234", "s")) }
        assertFailsWith<ProtocolException>("a guess before the code is set") {
            Duel(GameInfo("g", classic, hostMakes = true), Role.HOST).receive(Message.Guess("g", 0, "1111"))
        }
        assertFailsWith<ProtocolException>("not a game message") { maker.receive(Message.Bye) }
    }

    @Test
    fun `a repeated guess gets the same answer again, and a repeated answer is ignored`() {
        val maker = duel(Part.MAKER)
        val first = maker.receive(Message.Guess("g", 0, "1111"))
        assertEquals(listOf<Message>(Message.Answer("g", 0, "1111", 1, 0)), first.send)
        val again = first.value.receive(Message.Guess("g", 0, "1111"))
        assertEquals(first.send, again.send)
        assertEquals(first.value, again.value)

        val breaker = duel(Part.BREAKER).guess(code("1111"))!!.value
        val answered = breaker.receive(Message.Answer("g", 0, "1111", 1, 0)).value
        assertEquals(answered, answered.receive(Message.Answer("g", 0, "1111", 1, 0)).value)

        val byHand = duel(Part.MAKER, manual = true).receive(Message.Guess("g", 0, "1111")).value
        assertEquals(Step(byHand), byHand.receive(Message.Guess("g", 0, "1111")), "the guess still waits for the pins")
    }

    @Test
    fun `after a reconnect the maker repeats its code, its answers and, at the end, the code itself`() {
        var maker = duel(Part.MAKER)
        maker = maker.receive(Message.Guess("g", 0, "1111")).value
        maker = maker.receive(Message.Guess("g", 1, "1234")).value
        val resent = maker.resend(theirRows = 1)
        assertEquals(
            listOf(
                Message.Ready("g", Protocol.commitment(code("1234"), "s"), false),
                Message.Answer("g", 1, "1234", 4, 0),
                Message.Reveal("g", "1234", "s"),
            ),
            resent,
        )
        val breaker = duel(Part.BREAKER).guess(code("1111"))!!.value
        assertEquals(listOf<Message>(Message.Guess("g", 0, "1111")), breaker.resend(0))
    }
}
