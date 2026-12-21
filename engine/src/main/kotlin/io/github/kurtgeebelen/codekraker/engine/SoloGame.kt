package io.github.kurtgeebelen.codekraker.engine

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * A game on one phone: the phone makes a random code from [seed] and answers every guess.
 * Saved as the rules, the seed and the guesses; loading replays them.
 */
data class SoloGame(val rules: Rules, val seed: Long, val secret: Code, val board: Board) {
    val isOver: Boolean get() = board.isOver
    val isCracked: Boolean get() = board.isCracked

    fun canGuess(guess: Code): Boolean = board.canGuess(guess)

    /** The game after [guess], with the phone's answer; null if that guess is not allowed now. */
    fun guess(guess: Code): SoloGame? =
        if (canGuess(guess)) copy(board = board.plus(guess, Feedback.of(secret, guess))) else null

    fun toJson(): String = json.encodeToString(SavedSoloGame.serializer(), SavedSoloGame(VERSION, rules, seed, board.rows.map { it.guess.toString() }))

    companion object {
        private const val VERSION = 1
        private val json = Json { ignoreUnknownKeys = true }

        fun new(rules: Rules, seed: Long): SoloGame = SoloGame(rules, seed, Code.random(rules, Rng(seed)), Board(rules))

        /** Rebuilds a game saved with [toJson]. Null if the data is unusable. */
        fun fromJson(text: String): SoloGame? = runCatching {
            val saved = json.decodeFromString(SavedSoloGame.serializer(), text)
            if (saved.version != VERSION) return null
            saved.guesses.fold(new(saved.rules, saved.seed)) { game, guess -> game.guess(Code.parse(guess)) ?: return null }
        }.getOrNull()
    }
}

@Serializable
private data class SavedSoloGame(val version: Int, val rules: Rules, val seed: Long, val guesses: List<String>)
