package io.github.kurtgeebelen.codekraker.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class FeedbackTest {
    private fun check(secret: String, guess: String, expected: String) =
        assertEquals(fb(expected), Feedback.of(code(secret), code(guess)), "code $secret, guess $guess")

    @Test
    fun `black for the right colour in the right place, white for a right colour in a wrong place`() {
        check("1234", "1234", "4b0w")
        check("1234", "4321", "0b4w")
        check("1234", "5656", "0b0w")
        check("1234", "1243", "2b2w")
        check("1234", "1562", "1b1w")
    }

    @Test
    fun `every peg counts only once, also with repeated colours`() {
        check("1122", "1111", "2b0w")
        check("1122", "2211", "0b4w")
        check("1123", "3111", "1b2w")
        check("1234", "1111", "1b0w")
        check("1111", "1234", "1b0w")
        check("1213", "3111", "1b2w")
        check("6655", "5566", "0b4w")
        check("12345", "11111", "1b0w")
        check("11223", "32211", "1b4w")
    }

    @Test
    fun `the answer is the same both ways round, and never has more pins than pegs`() {
        val codes = Code.all(classic).toList()
        val rng = Rng(3)
        repeat(5_000) {
            val a = codes[rng.nextInt(codes.size)]
            val b = codes[rng.nextInt(codes.size)]
            val answer = Feedback.of(a, b)
            assertEquals(answer, Feedback.of(b, a))
            assertTrue(classic.isValid(answer))
            assertTrue(answer != Feedback(3, 1), "three black and one white can't be")
        }
    }

    @Test
    fun `the answers the rules allow`() {
        assertTrue(classic.isValid(fb("0b0w")))
        assertTrue(classic.isValid(fb("2b2w")))
        assertTrue(!classic.isValid(fb("3b2w")))
        assertTrue(!classic.isValid(Feedback(-1, 2)))
        assertTrue(hard.isValid(fb("5b0w")))
    }
}
