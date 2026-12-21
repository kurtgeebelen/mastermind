package io.github.kurtgeebelen.codekraker.engine

/** One guess and its answer. */
data class Row(val guess: Code, val feedback: Feedback)

/**
 * The rows of one game so far, the same for both players: the guesses and their answers.
 * The game ends when an answer is all black (the code is cracked), or when every row is used.
 */
data class Board(val rules: Rules, val rows: List<Row> = emptyList()) {
    /** Whether the last answer was all black. */
    val isCracked: Boolean get() = rows.lastOrNull()?.feedback?.black == rules.pegs

    val isOver: Boolean get() = isCracked || rows.size >= rules.rows

    /** The number of guesses left. */
    val rowsLeft: Int get() = rules.rows - rows.size

    fun canGuess(guess: Code): Boolean = !isOver && rules.isValid(guess)

    /** The board with one more row. Throws if the game is over, or the guess or answer can't be. */
    fun plus(guess: Code, feedback: Feedback): Board {
        require(canGuess(guess)) { "Cannot guess $guess now" }
        require(rules.isValid(feedback)) { "Not an answer: $feedback" }
        return copy(rows = rows + Row(guess, feedback))
    }

    /** The rows whose answer is wrong for the code [secret], counting from 0. */
    fun wrongRows(secret: Code): List<Int> = rows.indices.filter { rows[it].feedback != Feedback.of(secret, rows[it].guess) }

    /**
     * The code maker's points for this game, once it is over: one per guess, and one more if
     * the code was not cracked. Players take turns making the code; the most points wins.
     */
    val makerPoints: Int get() = rows.size + if (isCracked) 0 else 1
}
