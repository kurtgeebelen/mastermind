package io.github.kurtgeebelen.codekraker

import android.app.Application
import android.os.Build
import android.os.Looper
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import io.github.kurtgeebelen.codekraker.engine.Code
import io.github.kurtgeebelen.codekraker.engine.Feedback
import io.github.kurtgeebelen.codekraker.engine.Match
import io.github.kurtgeebelen.codekraker.engine.Player
import io.github.kurtgeebelen.codekraker.engine.Preset
import io.github.kurtgeebelen.codekraker.engine.Settings
import io.github.kurtgeebelen.codekraker.ui.theme.CodekrakerTheme
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/** The two-phone screens, with the other phone played by a second view model on the same fake network. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class DuelScreensTest {
    @get:Rule val compose = createComposeRule()
    private val net = FakeNetwork()
    private val phones = mutableListOf<DuelViewModel>()
    private val settings = MemoryStore<Settings>()

    @Before
    fun grantPermission() {
        // On Android 17 the app asks for "Nearby devices" first; here the user has allowed it.
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).grantPermissions("android.permission.ACCESS_LOCAL_NETWORK")
    }

    @After fun tearDown() = phones.forEach { it.destroy() }

    private fun phone(id: String, name: String, store: MemoryStore<Match> = MemoryStore()) =
        DuelViewModel(net, store, Player(id, name), numbered("$id-game"), numbered("$id-salt"), seeds(), retryMillis = 500)
            .also { phones += it }

    private fun show(duel: DuelViewModel) =
        compose.setContent { CodekrakerTheme { App(GameViewModel(settingsStore = settings, newSeed = seeds()), duel) } }

    /** Lets the phones' coroutines run, including their pauses (retries). */
    private fun settle(seconds: Long = 3) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(seconds))
        compose.waitForIdle()
    }

    private fun exists(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    /** Clicks the node, scrolling to it first if it is in a scrolling column. */
    private fun click(tag: String) {
        val node = compose.onNodeWithTag(tag)
        try {
            node.performScrollTo()
        } catch (e: AssertionError) {
            // Not in a scrolling column.
        }
        node.performClick()
    }

    private fun enter(code: Code) = code.pegs.forEach { click("color-$it") }

    /** A guest on screen, joined to a host played in the background. */
    private fun guestJoined(): Pair<DuelViewModel, DuelViewModel> {
        val host = phone("h", "Host phone")
        host.host(Preset.CLASSIC.rules)
        val guest = phone("g", "Guest phone")
        show(guest)
        click("joinGame")
        settle()
        compose.onNodeWithText("Host phone").performClick()
        settle()
        return host to guest
    }

    @Test
    fun `starting a game shows this phone's name while it waits, and cancel goes back`() {
        val host = phone("h", "Host phone")
        show(host)
        click("hostGame")
        settle()
        compose.onNodeWithText("This phone is called “Host phone”.").assertExists()
        compose.onNodeWithText("Rules: Classic", substring = true).assertExists()
        click("cancel")
        settle()
        compose.onNodeWithTag("title").assertExists()
        assertNull(host.match)
    }

    @Test
    fun `when the guest joins, the host chooses who makes the code`() {
        val host = phone("h", "Host phone")
        show(host)
        click("hostGame")
        settle()
        val guest = phone("g", "Guest phone")
        guest.join()
        settle()
        guest.choose(guest.offers.single())
        settle()
        compose.onNodeWithText("Guest phone is here!").assertExists()
        click("makerThem")
        settle()
        assertTrue(guest.match!!.duel!!.isMaker)
        compose.onNodeWithText("Guest phone is making a secret code…").assertExists()
    }

    @Test
    fun `the guest waits for the host, then makes a code and answers by hand`() {
        val (host, guest) = guestJoined()
        compose.onNodeWithTag("waitingGame").assertExists()
        host.newGame(hostMakes = false)
        settle()
        compose.onNodeWithText("Make a secret code").assertExists()
        enter(Code.of(0, 1, 2, 3))
        click("manual-true")
        assertTrue("the choice is remembered", settings.value!!.manual)
        click("ready")
        settle()
        compose.onNodeWithText("Host phone has 10 guesses to crack your code.").assertExists()
        compose.onNodeWithText("Waiting for Host phone's guess…").assertExists()

        Code.of(0, 1, 3, 2).pegs.forEach(host::pick)
        host.guess()
        settle()
        compose.onNodeWithText("Place your pins").assertExists()
        click("pin-0")
        click("pin-1")
        click("pin-2")
        click("pin-2")
        click("pin-3")
        click("pin-3")
        click("answer")
        settle()
        assertEquals(Feedback(2, 2), host.match!!.duel!!.board.rows.single().feedback)
        assertEquals(Feedback(2, 2), guest.match!!.duel!!.board.rows.single().feedback)
    }

    @Test
    fun `the guest cracks the host's code and sees the check and the points`() {
        val (host, _) = guestJoined()
        host.newGame(hostMakes = true)
        settle()
        compose.onNodeWithText("Host phone is making a secret code…").assertExists()
        Code.of(5, 4, 3, 2).pegs.forEach(host::pick)
        host.ready(manual = false)
        settle()
        compose.onNodeWithText("Your turn: make a guess").assertExists()
        enter(Code.of(5, 4, 2, 3))
        click("guess")
        settle()
        compose.onNodeWithText("Guess 1: 2 black, 2 white").assertExists()
        enter(Code.of(5, 4, 3, 2))
        click("guess")
        settle()
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithTag("gameOver").assertExists()
        compose.onNodeWithText("You cracked the code of Host phone in 2 guesses.").assertExists()
        compose.onNodeWithText("Host phone gets 2 points.").assertExists()
        compose.onNodeWithText("Checked: every answer fits the code Host phone set at the start.").assertExists()
        click("gameOverOk")
        compose.onNodeWithText("You 0 – 2 Host phone").assertExists()
        compose.onNodeWithText("Waiting for Host phone to start the next game…").assertExists()
    }

    @Test
    fun `a lost connection shows a banner until it is back`() {
        val (_, guest) = guestJoined()
        net.reachable = false
        net.dropConnections()
        settle()
        compose.onNodeWithText("Connection lost. Waiting for Host phone…").assertExists()
        net.reachable = true
        settle()
        assertTrue(guest.connected)
        assertTrue(!exists("banner"))
    }

    @Test
    fun `leaving asks first, then goes back to the menu and tells the host`() {
        val (host, _) = guestJoined()
        click("leave")
        click("confirmLeave")
        settle()
        compose.onNodeWithTag("title").assertExists()
        assertEquals(DuelProblem.OPPONENT_LEFT, host.problem)
    }

    @Test
    fun `a saved match can be continued from the menu`() {
        val store = MemoryStore<Match>()
        val first = phone("h", "Host phone", store)
        first.host(Preset.CLASSIC.rules)
        val restarted = phone("h", "Host phone", store)
        show(restarted)
        compose.onNodeWithTag("continueDuel").assertExists()
        compose.onNodeWithText("Continue the game on two phones").performClick()
        settle()
        compose.onNodeWithText("This phone is called “Host phone”.").assertExists()
    }

    @Test
    fun `when the other player left, the menu says so`() {
        val (host, _) = guestJoined()
        host.leave()
        settle()
        compose.onNodeWithTag("problem").assertExists()
        compose.onNodeWithText("The other player left the game.").assertExists()
        click("problemOk")
        compose.onNodeWithTag("title").assertExists()
    }

    @Test
    fun `without the permission, nothing goes on the network`() {
        shadowOf(ApplicationProvider.getApplicationContext<Application>()).denyPermissions("android.permission.ACCESS_LOCAL_NETWORK")
        val host = phone("h", "Host phone")
        show(host)
        click("hostGame")
        settle()
        assertNull(host.phase)
        assertNull(host.match)
    }

    @Test
    fun `these tests run as Android 17, where the permission matters`() {
        assertTrue(Build.VERSION.SDK_INT >= 37)
    }

    @Test
    @Config(qualifiers = "+nl")
    fun `the two-phone texts are Dutch on a Dutch phone`() {
        val (host, _) = guestJoined()
        compose.onNodeWithText("Wachten tot Host phone een spel start…").assertExists()
        host.newGame(hostMakes = false)
        settle()
        compose.onNodeWithText("Maak een geheime code").assertExists()
        compose.onNodeWithText("Wie zet de pionnen?").performScrollTo().assertExists()
    }
}
