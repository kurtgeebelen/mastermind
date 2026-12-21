package io.github.kurtgeebelen.codekraker.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import kotlin.math.floor

/**
 * Geometry of the board: the secret code on top, then one row per guess, the first right
 * under the code. Each row has its number on the left, the [pegs], and the answer pins on
 * the right in two lines. As large as fits in [width] × [height] pixels, centred, with a
 * cell (the square of one peg) no larger than [maxCell]. Pure geometry, unit-tested on the JVM.
 */
class BoardLayout(
    val width: Float,
    val height: Float,
    val pegs: Int,
    val rows: Int,
    maxCell: Float = Float.POSITIVE_INFINITY,
) {
    /** The answer pins of a row sit in two lines of this many. */
    val pinColumns: Int = (pegs + 1) / 2

    /** The side of the square of one peg. */
    val cell: Float = minOf(width / widthCells(pegs), height / heightCells(rows), maxCell)

    /** The board, centred. */
    val board: Rect = run {
        val w = cell * widthCells(pegs)
        val h = cell * heightCells(rows)
        val left = (width - w) / 2
        val top = (height - h) / 2
        Rect(left, top, left + w, top + h)
    }

    private val pegsLeft = board.left + cell * (PADDING + LABEL)
    private val pinsLeft = pegsLeft + cell * (pegs + PIN_GAP)

    val pegRadius: Float = cell * 0.38f
    val holeRadius: Float = cell * 0.15f
    val pinRadius: Float = cell * PIN_CELL * 0.38f
    val pinHoleRadius: Float = cell * PIN_CELL * 0.17f

    /** The secret code's row, around its pegs. */
    val secret: Rect = Rect(
        pegsLeft - cell * 0.1f,
        board.top + cell * PADDING,
        pegsLeft + cell * (pegs + 0.1f),
        board.top + cell * (PADDING + 1),
    )

    fun secretCenter(slot: Int): Offset = Offset(pegsLeft + (slot + 0.5f) * cell, secret.center.y)

    private fun rowTop(row: Int): Float = board.top + cell * (PADDING + 1 + SECRET_GAP + row)

    /** Row [row] (counting from 0) across the board, for highlighting it. */
    fun rowRect(row: Int): Rect = Rect(board.left + cell * PADDING * 0.5f, rowTop(row), board.right - cell * PADDING * 0.5f, rowTop(row) + cell)

    fun pegCenter(row: Int, slot: Int): Offset = Offset(pegsLeft + (slot + 0.5f) * cell, rowTop(row) + cell / 2)

    /** Pin [index] of row [row]: the first line holds [pinColumns] pins, the second the rest. */
    fun pinCenter(row: Int, index: Int): Offset {
        val column = index % pinColumns
        val line = index / pinColumns
        val pin = cell * PIN_CELL
        return Offset(pinsLeft + (column + 0.5f) * pin, rowTop(row) + cell / 2 + (line - 0.5f) * pin)
    }

    /** Around the pins of row [row], for marking a wrong answer. */
    fun pinsRect(row: Int): Rect {
        val pin = cell * PIN_CELL
        val middle = rowTop(row) + cell / 2
        return Rect(pinsLeft - pin * 0.1f, middle - pin * 1.1f, pinsLeft + pinColumns * pin + pin * 0.1f, middle + pin * 1.1f)
    }

    fun labelCenter(row: Int): Offset = Offset(board.left + cell * (PADDING + LABEL / 2), rowTop(row) + cell / 2)

    /** The slot of row [row] under [point]; null if the point is not on that row's pegs. */
    fun slotAt(point: Offset, row: Int): Int? {
        val top = rowTop(row)
        if (point.y < top || point.y >= top + cell) return null
        return floor((point.x - pegsLeft) / cell).toInt().takeIf { it in 0 until pegs }
    }

    companion object {
        /** Room around the rows, the row numbers, the gap before the pins, and the gap under the secret, in cells. */
        const val PADDING = 0.25f
        const val LABEL = 0.8f
        const val PIN_GAP = 0.2f
        const val SECRET_GAP = 0.35f

        /** The square of one answer pin, in cells. */
        const val PIN_CELL = 0.45f

        fun widthCells(pegs: Int): Float = 2 * PADDING + LABEL + pegs + PIN_GAP + (pegs + 1) / 2 * PIN_CELL

        fun heightCells(rows: Int): Float = 2 * PADDING + 1 + SECRET_GAP + rows
    }
}
