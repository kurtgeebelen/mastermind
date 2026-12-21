package io.github.kurtgeebelen.codekraker.engine

/**
 * A row of coloured pegs: a secret code, or a guess. Colours are numbered from 0. Written
 * down, a code has one digit per peg, counting colours from 1: "1123" is two pegs of the
 * first colour, then one of the second and one of the third.
 */
data class Code(val pegs: List<Int>) {
    val size: Int get() = pegs.size

    operator fun get(index: Int): Int = pegs[index]

    override fun toString(): String = pegs.joinToString("") { (it + 1).toString() }

    companion object {
        fun of(vararg pegs: Int): Code = Code(pegs.toList())

        /** The code written by [toString]. Throws [IllegalArgumentException] if [text] is not one. */
        fun parse(text: String): Code {
            require(text.isNotEmpty() && text.all { it in '1'..'9' }) { "Not a code: $text" }
            return Code(text.map { it - '1' })
        }

        /**
         * A random code for [rules], every code equally likely. Never change how it picks: a
         * saved game against the phone is its seed, and `CodeTest` pins the codes.
         */
        fun random(rules: Rules, rng: Rng): Code =
            if (rules.repeats) {
                Code(List(rules.pegs) { rng.nextInt(rules.colors) })
            } else {
                Code((0 until rules.colors).toList().shuffled(rng).take(rules.pegs))
            }

        /** Every code for [rules], in order. */
        fun all(rules: Rules): Sequence<Code> = sequence {
            val pegs = IntArray(rules.pegs)
            while (true) {
                val code = Code(pegs.toList())
                if (rules.isValid(code)) yield(code)
                var i = pegs.lastIndex
                while (i >= 0 && pegs[i] == rules.colors - 1) pegs[i--] = 0
                if (i < 0) break
                pegs[i]++
            }
        }
    }
}
