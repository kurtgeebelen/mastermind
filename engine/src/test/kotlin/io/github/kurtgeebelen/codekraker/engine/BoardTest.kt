package io.github.kurtgeebelen.codekraker.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BoardTest {
    @Test
    fun `the game ends when the code is cracked`() {
        val board = board(classic, "1122 1b0w", "1344 0b2w")
        assertFalse(board.isOver)
        assertEquals(8, board.rowsLeft)
        val cracked = board.plus(code("3415"), fb("4b0w"))
        assertTrue(cracked.isCracked)
        assertTrue(cracked.isOver)
        assertFalse(cracked.canGuess(code("1111")))
        assertFailsWith<IllegalArgumentException> { cracked.plus(code("1111"), fb("0b0w")) }
        assertEquals(3, cracked.makerPoints, "one point per guess")
    }

    @Test
    fun `the game ends when every row is used`() {
        var board = Board(classic)
        repeat(9) { board = board.plus(code("1111"), fb("0b0w")) }
        assertFalse(board.isOver)
        board = board.plus(code("2222"), fb("1b0w"))
        assertTrue(board.isOver)
        assertFalse(board.isCracked)
        assertEquals(11, board.makerPoints, "one more point when the code was not cracked")
    }

    @Test
    fun `guesses and answers must fit the rules`() {
        val board = Board(easy)
        assertFailsWith<IllegalArgumentException>("no repeats") { board.plus(code("1123"), fb("0b0w")) }
        assertFailsWith<IllegalArgumentException>("too many pins") { board.plus(code("1234"), fb("3b2w")) }
        assertFailsWith<IllegalArgumentException>("too short") { board.plus(code("123"), fb("0b0w")) }
    }

    @Test
    fun `answers that don't fit the code are found`() {
        // The code is 1536: 3344 deserved a white pin, and 1516 three black ones.
        val board = board(classic, "1122 1b0w", "3344 0b0w", "1515 2b0w", "1516 4b0w")
        assertEquals(listOf(1, 3), board.wrongRows(code("1536")))
        assertEquals(emptyList(), board(classic, "1122 1b0w", "1536 4b0w").wrongRows(code("1536")))
    }
}
