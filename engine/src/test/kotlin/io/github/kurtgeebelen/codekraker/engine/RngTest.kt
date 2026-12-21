package io.github.kurtgeebelen.codekraker.engine

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * Pins the generator. If this test fails, saved games no longer replay the same way:
 * fix the generator, never the expected values.
 */
class RngTest {
    @Test
    fun `matches the SplitMix64 reference output`() {
        val rng = Rng(0)
        assertEquals("e220a8397b1dcdaf", rng.nextLong().toULong().toString(16))
        assertEquals("6e789e6aa1b965f4", rng.nextLong().toULong().toString(16))
        assertEquals("6c45d188009454f", rng.nextLong().toULong().toString(16))
    }

    @Test
    fun `nextInt gives fixed numbers for a seed`() {
        val rng = Rng(42)
        assertEquals(listOf(6, 45, 29, 82, 25, 31, 62, 54, 2, 87), List(10) { rng.nextInt(100) })
    }

    @Test
    fun `shuffling gives a fixed order for a seed`() {
        assertEquals(listOf(49, 40, 43, 8, 47), (0 until 100).toList().shuffled(Rng(1)).take(5))
    }

    @Test
    fun `nextInt stays in range and reaches every value`() {
        val rng = Rng(7)
        val seen = List(10_000) { rng.nextInt(10) }.toSet()
        assertEquals((0 until 10).toSet(), seen)
    }
}
