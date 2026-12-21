package io.github.kurtgeebelen.codekraker.engine

/**
 * The answer to a guess, in pins: [black] for each peg of the right colour in the right
 * place, [white] for each peg of a right colour in a wrong place. Every peg of the code and
 * of the guess counts at most once, so black + white is the number of colours they share.
 */
data class Feedback(val black: Int, val white: Int) {
    override fun toString(): String = "${black}b${white}w"

    companion object {
        /** The right answer to [guess] for the code [secret]. */
        fun of(secret: Code, guess: Code): Feedback {
            require(secret.size == guess.size) { "$guess doesn't fit $secret" }
            val black = secret.pegs.indices.count { secret[it] == guess[it] }
            val shared = secret.pegs.toSet().sumOf { color ->
                minOf(secret.pegs.count { it == color }, guess.pegs.count { it == color })
            }
            return Feedback(black, shared - black)
        }
    }
}
