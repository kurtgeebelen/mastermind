package io.github.kurtgeebelen.codekraker.engine

/** One hole of an answer, as the code maker fills it in by hand. */
enum class Pin {
    NONE, BLACK, WHITE;

    /** What a tap makes of it: empty, black, white, empty again. */
    val next: Pin get() = entries[(ordinal + 1) % entries.size]
}

/**
 * The pins the code maker places by hand for one answer, one per hole. Only how many of
 * each colour counts, not where: the holes don't belong to the pegs of the guess.
 */
data class PinEntry(val holes: List<Pin>) {
    constructor(rules: Rules) : this(List(rules.pegs) { Pin.NONE })

    /** Tapping hole [index] changes it from empty to black to white, and back to empty. */
    fun tap(index: Int): PinEntry =
        if (index in holes.indices) copy(holes = holes.toMutableList().also { it[index] = it[index].next }) else this

    fun toFeedback(): Feedback = Feedback(holes.count { it == Pin.BLACK }, holes.count { it == Pin.WHITE })

    companion object {
        /** The holes for [feedback]: black pins first, then white ones, then empty holes. */
        fun of(feedback: Feedback, pegs: Int): PinEntry =
            PinEntry(List(pegs) { if (it < feedback.black) Pin.BLACK else if (it < feedback.black + feedback.white) Pin.WHITE else Pin.NONE })
    }
}
