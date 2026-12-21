package io.github.kurtgeebelen.codekraker.engine

/**
 * The game's own random number generator: SplitMix64, a tiny, well-known PRNG with a
 * fixed specification. The same seed gives the same numbers forever, unlike
 * kotlin.random, whose seeded sequence may change between Kotlin versions. Saved
 * games are a seed plus moves and rely on this; `RngTest` pins the output.
 */
class Rng(seed: Long) {
    private var state = seed

    fun nextLong(): Long {
        state += -0x61c8864680b583ebL // 0x9E3779B97F4A7C15
        var z = state
        z = (z xor (z ushr 30)) * -0x40a7b892e31b1a47L // 0xBF58476D1CE4E5B9
        z = (z xor (z ushr 27)) * -0x6b2fb644ecceee15L // 0x94D049BB133111EB
        return z xor (z ushr 31)
    }

    /** Uniform in [0, bound), without modulo bias. */
    fun nextInt(bound: Int): Int {
        require(bound > 0)
        val limit = Long.MAX_VALUE - (Long.MAX_VALUE % bound)
        while (true) {
            val r = nextLong() ushr 1
            if (r < limit) return (r % bound).toInt()
        }
    }
}

/** A shuffled copy (Fisher-Yates), the same for the same generator state. */
fun <T> List<T>.shuffled(rng: Rng): List<T> {
    val items = toMutableList()
    for (i in items.lastIndex downTo 1) {
        val j = rng.nextInt(i + 1)
        items[i] = items[j].also { items[j] = items[i] }
    }
    return items
}
