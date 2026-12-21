package io.github.kurtgeebelen.codekraker

import io.github.kurtgeebelen.codekraker.engine.Code
import io.github.kurtgeebelen.codekraker.engine.Feedback
import io.github.kurtgeebelen.codekraker.engine.Match
import io.github.kurtgeebelen.codekraker.engine.Player
import io.github.kurtgeebelen.codekraker.engine.Preset
import io.github.kurtgeebelen.codekraker.engine.Role
import io.github.kurtgeebelen.codekraker.engine.Score
import io.github.kurtgeebelen.codekraker.engine.Verdict
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class DuelViewModelTest {
    private val dispatcher = StandardTestDispatcher()
    private val net = FakeNetwork()
    private val hostStore = MemoryStore<Match>()
    private val guestStore = MemoryStore<Match>()
    private val phones = mutableListOf<DuelViewModel>()

    @Before fun setUp() = Dispatchers.setMain(dispatcher)

    @After
    fun tearDown() {
        phones.forEach { it.destroy() } // Stops their network loops.
        Dispatchers.resetMain()
    }

    private fun phone(store: MemoryStore<Match>, id: String, name: String) =
        DuelViewModel(net, store, Player(id, name), numbered("$id-game"), numbered("$id-salt"), seeds(), retryMillis = 1_000)
            .also { phones += it }

    private fun host() = phone(hostStore, "h", "Host phone")
    private fun guest() = phone(guestStore, "g", "Guest phone")

    /** Lets the phones talk; also lets a few retry pauses pass. */
    private fun TestScope.settle() {
        advanceTimeBy(5_000)
        runCurrent()
    }

    /** A host and a guest, joined, no game yet. */
    private fun TestScope.joined(preset: Preset = Preset.CLASSIC): Pair<DuelViewModel, DuelViewModel> {
        val host = host()
        host.host(preset.rules)
        val guest = guest()
        guest.join()
        settle()
        guest.choose(guest.offers.single())
        settle()
        return host to guest
    }

    /** Joined, and a game started: the guest makes the code [secret] (by hand if [manual]), the host guesses. */
    private fun TestScope.guestMakes(secret: Code = Code.of(0, 1, 2, 3), manual: Boolean = false): Pair<DuelViewModel, DuelViewModel> {
        val (host, guest) = joined()
        host.newGame(hostMakes = false)
        settle()
        guest.enter(secret)
        guest.ready(manual)
        settle()
        return host to guest
    }

    private fun DuelViewModel.enter(code: Code) = code.pegs.forEach(::pick)

    private val DuelViewModel.duel get() = match!!.duel!!

    @Test
    fun `the guest finds the host's game and joins it, and the host chooses who makes the code`() {
        runTest(dispatcher) {
            val host = host()
            host.host(Preset.HARD.rules)
            assertEquals(DuelPhase.HOSTING, host.phase)
            val guest = guest()
            guest.join()
            settle()
            assertEquals(DuelPhase.JOINING, guest.phase)
            assertEquals(listOf("Host phone"), guest.offers.map { it.name })

            guest.choose(guest.offers.single())
            settle()
            assertEquals(DuelPhase.PLAYING, host.phase)
            assertEquals(DuelPhase.PLAYING, guest.phase)
            assertTrue(host.connected && guest.connected)
            assertEquals("Guest phone", host.match!!.opponent!!.name)
            assertEquals("Host phone", guest.match!!.opponent!!.name)
            assertTrue(host.match!!.canStartGame)
            assertNull(guest.match!!.duel)

            host.newGame(hostMakes = true)
            settle()
            assertEquals(Preset.HARD.rules, guest.duel.rules)
            assertNotNull("the host makes the code", host.entry)
            assertNull("the guest waits for the code", guest.entry)
        }
    }

    @Test
    fun `the maker's code stays on its phone, and the app answers every guess`() = runTest(dispatcher) {
        val (host, guest) = guestMakes()
        assertNull(guest.entry)
        assertNull("the host only has the fingerprint", host.duel.code)
        assertTrue(host.duel.canGuess)
        host.enter(Code.of(0, 1, 3, 2))
        assertTrue(host.guess())
        settle()
        assertEquals(Feedback(2, 2), host.duel.board.rows.single().feedback)
        assertEquals(host.duel.board, guest.duel.board)
        assertTrue("a fresh row for the next guess", host.entry!!.isEmpty)
        assertEquals("saved after every change", host.match, hostStore.value)
        assertEquals(guest.match, guestStore.value)
    }

    @Test
    fun `by hand, the maker places the pins`() = runTest(dispatcher) {
        val (host, guest) = guestMakes(manual = true)
        host.enter(Code.of(0, 1, 3, 2))
        host.guess()
        settle()
        assertTrue(host.duel.board.rows.isEmpty())
        val pins = guest.pins!!
        assertEquals(Feedback(0, 0), pins.toFeedback())
        guest.tapPin(0) // black
        guest.tapPin(1) // black
        guest.tapPin(3)
        guest.tapPin(3) // white
        guest.answer()
        settle()
        assertNull(guest.pins)
        assertEquals(Feedback(2, 1), host.duel.board.rows.single().feedback)
    }

    @Test
    fun `a whole game ends the same on both phones, with the points for the maker`() = runTest(dispatcher) {
        val (host, guest) = guestMakes(manual = true)
        for (guess in listOf(Code.of(5, 5, 5, 5), Code.of(0, 1, 2, 3))) {
            host.enter(guess)
            host.guess()
            settle()
            repeat(Feedback.of(Code.of(0, 1, 2, 3), guess).black) { guest.tapPin(it) }
            guest.answer()
            settle()
        }
        assertTrue(host.duel.isOver && guest.duel.isOver)
        assertTrue(host.duel.board.isCracked)
        assertEquals(Code.of(0, 1, 2, 3), host.duel.code)
        assertEquals(Verdict.RIGHT, host.duel.verdict)
        assertEquals(Score(0, 2), host.match!!.score)
        assertEquals(Score(2, 0), guest.match!!.score)

        host.newGame(hostMakes = true)
        settle()
        assertEquals(host.duel.info, guest.duel.info)
        assertNotNull(host.entry)
        assertEquals("the score stays", Score(2, 0), guest.match!!.score)
    }

    @Test
    fun `wrong pins by hand are marked after the game`() = runTest(dispatcher) {
        val (host, guest) = guestMakes(manual = true)
        host.enter(Code.of(5, 5, 5, 5))
        host.guess()
        settle()
        guest.tapPin(0) // Should be no pins at all.
        guest.answer()
        settle()
        host.enter(Code.of(0, 1, 2, 3))
        host.guess()
        settle()
        repeat(4) { guest.tapPin(it) }
        guest.answer()
        settle()
        assertEquals(Verdict.MISTAKES, host.duel.verdict)
        assertEquals(listOf(0), host.duel.wrongRows)
        assertEquals(listOf(0), guest.duel.wrongRows)
    }

    @Test
    fun `a dropped connection comes back by itself, and the guess in flight is not lost`() = runTest(dispatcher) {
        val (host, guest) = guestMakes()
        host.enter(Code.of(0, 0, 0, 0))
        host.guess()
        net.dropConnections() // Before the guest got the guess.
        runCurrent()
        assertFalse(host.connected)
        assertEquals(Code.of(0, 0, 0, 0), host.duel.pending)
        settle()
        assertTrue(host.connected && guest.connected)
        assertNull(host.duel.pending)
        assertEquals(1, guest.duel.board.rows.size)
    }

    @Test
    fun `a guess being put together survives a reconnect`() = runTest(dispatcher) {
        val (host, _) = guestMakes()
        host.pick(4)
        host.pick(5)
        net.dropConnections()
        settle()
        assertTrue(host.connected)
        assertEquals(listOf(4, 5, null, null), host.entry!!.slots)
    }

    @Test
    fun `after the app was killed, the match continues from the menu`() = runTest(dispatcher) {
        val (host, guest) = guestMakes()
        host.enter(Code.of(0, 0, 0, 0))
        host.guess()
        settle()
        guest.destroy()
        net.dropConnections()
        runCurrent()

        val restarted = guest()
        assertNull("back in the menu", restarted.phase)
        assertEquals("Host phone", restarted.resumable)
        restarted.resume()
        settle()
        assertTrue(restarted.connected && host.connected)
        assertEquals(host.duel.board, restarted.duel.board)
        assertEquals(Code.of(0, 1, 2, 3), restarted.duel.secret)
    }

    @Test
    fun `a third phone is turned away, and the match goes on`() = runTest(dispatcher) {
        val (host, guest) = joined()
        val stranger = phone(MemoryStore(), "s", "Stranger")
        stranger.join()
        settle()
        stranger.choose(stranger.offers.single())
        settle()
        assertEquals(DuelProblem.BUSY, stranger.problem)
        assertNull(stranger.phase)
        assertTrue(host.connected && guest.connected)
        assertEquals("Guest phone", host.match!!.opponent!!.name)
    }

    @Test
    fun `leaving tells the other phone, and both forget the match`() = runTest(dispatcher) {
        val (host, guest) = guestMakes()
        guest.leave()
        settle()
        assertNull(guest.phase)
        assertNull(guestStore.value)
        assertEquals(DuelProblem.OPPONENT_LEFT, host.problem)
        assertNull(host.phase)
        assertNull(hostStore.value)
        assertNull(host.resumable)
    }

    @Test
    fun `a random code can be the start, and is ready to send`() = runTest(dispatcher) {
        val (host, guest) = joined()
        host.newGame(hostMakes = true)
        settle()
        host.randomCode()
        val code = host.entry!!.toCode()!!
        host.ready(manual = false)
        settle()
        assertEquals(code, host.duel.secret)
        assertTrue(guest.duel.canGuess)
    }

    @Test
    fun `only the host starts a game, and only when none runs`() = runTest(dispatcher) {
        val (host, guest) = guestMakes()
        val game = host.duel.info
        host.newGame(hostMakes = true)
        guest.newGame(hostMakes = true)
        settle()
        assertEquals(game, host.duel.info)
        assertEquals(game, guest.duel.info)
    }

    @Test
    fun `a game that can't be reached is reported`() = runTest(dispatcher) {
        host().host(Preset.CLASSIC.rules)
        val guest = guest()
        guest.join()
        settle()
        net.reachable = false
        guest.choose(guest.offers.single())
        settle()
        assertEquals(DuelProblem.CONNECT_FAILED, guest.problem)
        assertNull(guest.phase)
        guest.dismissProblem()
        assertNull(guest.problem)
    }

    @Test
    fun `cancelling the wait as host forgets the match`() = runTest(dispatcher) {
        val host = host()
        host.host(Preset.CLASSIC.rules)
        settle()
        host.leave()
        settle()
        assertNull(host.phase)
        assertNull(hostStore.value)
        val guest = guest()
        guest.join()
        settle()
        assertTrue("no longer offered", guest.offers.isEmpty())
    }

    @Test
    fun `the host's role and the guest's role are saved with the match`() = runTest(dispatcher) {
        joined()
        assertEquals(Role.HOST, hostStore.value!!.role)
        assertEquals(Role.GUEST, guestStore.value!!.role)
    }
}
