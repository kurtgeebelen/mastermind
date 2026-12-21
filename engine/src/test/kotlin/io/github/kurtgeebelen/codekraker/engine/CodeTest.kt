package io.github.kurtgeebelen.codekraker.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class CodeTest {
    @Test
    fun `a code is written with one digit per peg, colours counting from 1`() {
        assertEquals(Code.of(0, 0, 1, 2), code("1123"))
        assertEquals("1123", Code.of(0, 0, 1, 2).toString())
        assertEquals("98765", code("98765").toString())
        for (bad in listOf("", "0123", "12a4", "12 4", "-123")) assertFailsWith<IllegalArgumentException>(bad) { code(bad) }
    }

    @Test
    fun `the rules decide which codes are allowed`() {
        assertTrue(classic.isValid(code("1166")))
        assertFalse(classic.isValid(code("1167")), "only 6 colours")
        assertFalse(classic.isValid(code("116")), "4 pegs")
        assertFalse(easy.isValid(code("1123")), "no repeats in the easy game")
        assertTrue(easy.isValid(code("6123")))
        assertTrue(hard.isValid(code("88712")))
    }

    @Test
    fun `every code is listed once`() {
        assertEquals(6 * 6 * 6 * 6, Code.all(classic).count())
        assertEquals(6 * 5 * 4 * 3, Code.all(easy).count())
        assertEquals(8 * 8 * 8 * 8 * 8, Code.all(hard).count())
        assertEquals(Code.all(classic).toSet().size, Code.all(classic).count())
        assertEquals(code("1111"), Code.all(classic).first())
        assertEquals(code("6666"), Code.all(classic).last())
        assertEquals(code("1234"), Code.all(easy).first())
    }

    @Test
    fun `random codes follow the rules and are fixed per seed`() {
        // Pins the codes: a saved game against the phone is only its seed. Never change these.
        assertEquals(listOf("3446", "6221", "5556"), (1L..3L).map { Code.random(classic, Rng(it)).toString() })
        assertEquals(listOf("2164", "2315", "4236"), (1L..3L).map { Code.random(easy, Rng(it)).toString() })
        assertEquals(listOf("14865", "82835", "75184"), (1L..3L).map { Code.random(hard, Rng(it)).toString() })
        for (preset in Preset.entries) for (seed in 1L..200L) {
            assertTrue(preset.rules.isValid(Code.random(preset.rules, Rng(seed))), "$preset $seed")
        }
    }

    @Test
    fun `every colour turns up in every place`() {
        for (preset in Preset.entries) {
            val rng = Rng(9)
            val codes = List(2_000) { Code.random(preset.rules, rng) }
            for (place in 0 until preset.rules.pegs) {
                assertEquals((0 until preset.rules.colors).toSet(), codes.map { it[place] }.toSet(), "$preset place $place")
            }
        }
    }
}
