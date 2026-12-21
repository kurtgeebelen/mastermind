package io.github.kurtgeebelen.codekraker

import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import io.github.kurtgeebelen.codekraker.engine.Code
import io.github.kurtgeebelen.codekraker.engine.Match
import io.github.kurtgeebelen.codekraker.engine.Player
import io.github.kurtgeebelen.codekraker.engine.Preset
import io.github.kurtgeebelen.codekraker.engine.Settings
import io.github.kurtgeebelen.codekraker.engine.SoloGame
import io.github.kurtgeebelen.codekraker.ui.theme.CodekrakerTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** The menu and the game alone, on the JVM. */
@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "w411dp-h891dp")
class ScreensTest {
    @get:Rule val compose = createComposeRule()
    private val store = MemoryStore<SoloGame>()
    private val settingsStore = MemoryStore<Settings>()

    private fun show(game: SoloGame? = null): GameViewModel {
        val vm = GameViewModel(store, settingsStore, initialGame = game, newSeed = seeds())
        val duel = DuelViewModel(FakeNetwork(), MemoryStore<Match>(), Player("me", "Me"))
        compose.setContent { CodekrakerTheme { App(vm, duel) } }
        return vm
    }

    private fun exists(tag: String) = compose.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()

    private fun enter(code: Code) = code.pegs.forEach { compose.onNodeWithTag("color-$it").performClick() }

    @Test
    fun `the menu offers the rules and both ways to play`() {
        show()
        compose.onNodeWithTag("title").assertExists()
        for (tag in listOf("preset-EASY", "preset-CLASSIC", "preset-HARD", "newGame", "hostGame", "joinGame")) {
            compose.onNodeWithTag(tag).performScrollTo().assertExists()
        }
        compose.onNodeWithTag("continue").assertDoesNotExist()
    }

    @Test
    fun `a new game alone, a guess put together and sent, and its answer`() {
        val vm = show()
        compose.onNodeWithTag("preset-EASY").performScrollTo().performClick()
        compose.onNodeWithTag("newGame").performScrollTo().performClick()
        assertTrue(exists("board"))
        compose.onNodeWithText("Crack the code in 10 guesses.").assertExists()
        compose.onNodeWithTag("guess").assertIsNotEnabled()
        enter(Code.of(0, 1, 2))
        compose.onNodeWithTag("color-1").assertIsNotEnabled() // Easy: no colour twice.
        enter(Code.of(3))
        compose.onNodeWithTag("guess").assertIsEnabled().performClick()
        assertEquals(Code.of(0, 1, 2, 3), vm.game!!.board.rows.single().guess)
        compose.onNodeWithText("Guess 1:", substring = true).assertExists()
    }

    @Test
    fun `erase takes back the last colour`() {
        val vm = show()
        compose.onNodeWithTag("newGame").performScrollTo().performClick()
        compose.onNodeWithTag("erase").assertIsNotEnabled()
        enter(Code.of(4, 5))
        compose.onNodeWithTag("erase").performClick()
        assertEquals(listOf(4, null, null, null), vm.entry!!.slots)
    }

    @Test
    fun `cracking the code shows the code and says so`() {
        val game = SoloGame.new(Preset.CLASSIC.rules, seed = 7)
        show(game)
        enter(game.secret)
        compose.onNodeWithTag("guess").performClick()
        compose.mainClock.advanceTimeBy(2_000)
        compose.onNodeWithTag("gameOver").assertExists()
        compose.onNodeWithText("You cracked the code in 1 guess!").assertExists()
        compose.onNodeWithTag("playAgain").performClick()
        compose.onNodeWithTag("gameOver").assertDoesNotExist()
        compose.onNodeWithText("Crack the code in 10 guesses.").assertExists()
    }

    @Test
    fun `the menu button keeps the game, and it can be continued`() {
        show(SoloGame.new(Preset.CLASSIC.rules, seed = 7))
        compose.onNodeWithTag("menu").performClick()
        compose.onNodeWithTag("continue").performClick()
        assertTrue(exists("board"))
    }

    @Test
    fun `a new game from the menu asks first when one is running`() {
        val vm = show(SoloGame.new(Preset.CLASSIC.rules, seed = 7).guess(Code.of(0, 0, 0, 0))!!)
        compose.onNodeWithTag("menu").performClick()
        compose.onNodeWithTag("newGame").performScrollTo().performClick()
        compose.onNodeWithTag("confirmNewGame").performClick()
        assertTrue(vm.game!!.board.rows.isEmpty())
    }

    @Test
    @Config(qualifiers = "+nl")
    fun `the texts are Dutch on a Dutch phone`() {
        show()
        compose.onNodeWithText("Codekraker", substring = true).assertExists()
        compose.onNodeWithText("Spelregels").assertExists()
        compose.onNodeWithText("Nieuw spel").performScrollTo().performClick()
        compose.onNodeWithText("Kraak de code in 10 beurten.").assertExists()
        compose.onNodeWithText("Jouw beurt: doe een gok").assertExists()
    }
}
