package io.github.kurtgeebelen.codekraker

import io.github.kurtgeebelen.codekraker.engine.Code
import io.github.kurtgeebelen.codekraker.engine.Feedback
import io.github.kurtgeebelen.codekraker.engine.Preset
import io.github.kurtgeebelen.codekraker.engine.Settings
import io.github.kurtgeebelen.codekraker.engine.SoloGame
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GameViewModelTest {
    private val store = MemoryStore<SoloGame>()
    private val settingsStore = MemoryStore<Settings>()

    private fun vm() = GameViewModel(store, settingsStore, newSeed = seeds())

    private fun GameViewModel.enter(code: Code) = code.pegs.forEach(::pick)

    @Test
    fun `without a game it starts at the menu`() {
        val vm = vm()
        assertEquals(Screen.MENU, vm.screen)
        assertFalse(vm.canContinue)
    }

    @Test
    fun `choices are remembered`() {
        val vm = vm()
        vm.choose(Preset.HARD)
        vm.chooseManual(true)
        assertEquals(Settings(Preset.HARD, manual = true), settingsStore.value)
        assertEquals(Preset.HARD, vm().settings.preset)
    }

    @Test
    fun `a new game uses the chosen rules, and every guess gets the phone's answer`() {
        val vm = vm()
        vm.choose(Preset.EASY)
        vm.newGame()
        assertEquals(Screen.SOLO, vm.screen)
        val game = vm.game!!
        assertEquals(Preset.EASY.rules, game.rules)
        vm.enter(Code.of(0, 1, 2, 3))
        assertTrue(vm.guess())
        val row = vm.game!!.board.rows.single()
        assertEquals(Feedback.of(game.secret, Code.of(0, 1, 2, 3)), row.feedback)
        assertTrue("a fresh row for the next guess", vm.entry!!.isEmpty)
        assertEquals("saved after every guess", vm.game, store.value)
    }

    @Test
    fun `an incomplete guess is not sent`() {
        val vm = vm()
        vm.newGame()
        vm.pick(0)
        vm.pick(1)
        assertFalse(vm.guess())
        assertTrue(vm.game!!.board.rows.isEmpty())
        vm.erase()
        assertEquals(listOf(0, null, null, null), vm.entry!!.slots)
        vm.tapSlot(3)
        vm.pick(5)
        assertEquals(listOf(0, null, null, 5), vm.entry!!.slots)
    }

    @Test
    fun `cracking the code ends the game`() {
        val vm = vm()
        vm.newGame()
        vm.enter(vm.game!!.secret)
        assertTrue(vm.guess())
        assertTrue(vm.game!!.isCracked)
        assertNull(vm.entry)
        assertFalse(vm.canContinue)
    }

    @Test
    fun `a game in progress opens where it was`() {
        val first = vm()
        first.newGame()
        first.enter(Code.of(0, 0, 1, 1))
        first.guess()
        val reopened = vm()
        assertEquals(Screen.SOLO, reopened.screen)
        assertEquals(first.game, reopened.game)
        assertTrue(reopened.entry!!.isEmpty)
        reopened.toMenu()
        assertTrue(reopened.canContinue)
        reopened.newGame()
        assertTrue(reopened.game!!.board.rows.isEmpty())
    }
}
