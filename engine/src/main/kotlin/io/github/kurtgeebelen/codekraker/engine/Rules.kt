package io.github.kurtgeebelen.codekraker.engine

import kotlinx.serialization.Serializable

/**
 * The rules of one game: a secret code of [pegs] pegs, each one of [colors] colours, that
 * the code breaker must find within [rows] guesses. With [repeats], a colour may appear more
 * than once in a code, and in a guess.
 */
@Serializable
data class Rules(val pegs: Int, val colors: Int, val repeats: Boolean, val rows: Int) {
    init {
        require(pegs in 2..MAX_PEGS) { "Pegs: $pegs" }
        require(colors in 2..MAX_COLORS) { "Colours: $colors" }
        require(rows in 1..MAX_ROWS) { "Rows: $rows" }
        require(repeats || colors >= pegs) { "Too few colours for a code without repeats" }
    }

    /** Whether [code] is a code (or a guess) for these rules. */
    fun isValid(code: Code): Boolean =
        code.size == pegs && code.pegs.all { it in 0 until colors } && (repeats || code.pegs.toSet().size == pegs)

    /** Whether [feedback] can be an answer at all: no more pins than pegs. */
    fun isValid(feedback: Feedback): Boolean =
        feedback.black >= 0 && feedback.white >= 0 && feedback.black + feedback.white <= pegs

    companion object {
        const val MAX_PEGS = 6

        /** A code is written with one digit per peg, so at most 9 colours. */
        const val MAX_COLORS = 9
        const val MAX_ROWS = 15
    }
}

/** The rule sets the app offers. */
enum class Preset(val rules: Rules) {
    /** 4 pegs, 6 colours, every colour at most once. */
    EASY(Rules(pegs = 4, colors = 6, repeats = false, rows = 10)),

    /** 4 pegs, 6 colours, colours may repeat. */
    CLASSIC(Rules(pegs = 4, colors = 6, repeats = true, rows = 10)),

    /** 5 pegs, 8 colours, colours may repeat. */
    HARD(Rules(pegs = 5, colors = 8, repeats = true, rows = 12)),
    ;

    companion object {
        /** The preset with these rules, if any. */
        fun of(rules: Rules): Preset? = entries.firstOrNull { it.rules == rules }
    }
}
