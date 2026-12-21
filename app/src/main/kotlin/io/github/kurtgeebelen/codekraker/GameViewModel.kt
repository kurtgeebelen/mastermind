package io.github.kurtgeebelen.codekraker

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import io.github.kurtgeebelen.codekraker.engine.Entry
import io.github.kurtgeebelen.codekraker.engine.Preset
import io.github.kurtgeebelen.codekraker.engine.Settings
import io.github.kurtgeebelen.codekraker.engine.SoloGame
import kotlin.random.Random

enum class Screen { MENU, SOLO }

/**
 * The menu, the settings, and the game alone against the phone: turns UI events into
 * engine calls. Survives screen rotation (an Android ViewModel outlives the Activity being
 * recreated). Contains no rules: every decision is delegated to the engine.
 */
class GameViewModel(
    private val store: Store<SoloGame>? = null,
    private val settingsStore: Store<Settings>? = null,
    initialGame: SoloGame? = null,
    /** Seeds for new games; fixed in tests. */
    private val newSeed: () -> Long = { Random.nextLong() },
) : ViewModel() {
    var settings by mutableStateOf(settingsStore?.load() ?: Settings())
        private set

    /** The current game alone: in progress or finished. Null before the first game. */
    var game by mutableStateOf(initialGame ?: store?.load())
        private set

    /** The guess being put together. */
    var entry by mutableStateOf(game?.takeIf { !it.isOver }?.let { Entry(it.rules) })
        private set

    var screen by mutableStateOf(if (game?.isOver == false) Screen.SOLO else Screen.MENU)
        private set

    val canContinue: Boolean get() = game?.isOver == false

    /** Saves the game; called after every guess and when the app goes to the background. */
    fun save() {
        game?.let { store?.save(it) }
    }

    fun choose(preset: Preset) = updateSettings(settings.copy(preset = preset))

    /** As code maker on two phones: place the pins by hand, or let the app. */
    fun chooseManual(manual: Boolean) = updateSettings(settings.copy(manual = manual))

    /** A new game with the chosen rules: the phone makes a new code. */
    fun newGame() {
        val next = SoloGame.new(settings.preset.rules, newSeed())
        game = next
        entry = Entry(next.rules)
        screen = Screen.SOLO
        save()
    }

    fun continueGame() {
        if (canContinue) screen = Screen.SOLO
    }

    fun toMenu() {
        screen = Screen.MENU
    }

    fun pick(color: Int) {
        entry = entry?.put(color)
    }

    fun tapSlot(slot: Int) {
        entry = entry?.tap(slot)
    }

    fun erase() {
        entry = entry?.erase()
    }

    /** Sends the guess to the phone, which answers it. Refused while the guess is not complete. */
    fun guess(): Boolean {
        val code = entry?.toCode() ?: return false
        val next = game?.guess(code) ?: return false
        game = next
        entry = if (next.isOver) null else Entry(next.rules)
        save()
        return true
    }

    private fun updateSettings(new: Settings) {
        settings = new
        settingsStore?.save(new)
    }
}
