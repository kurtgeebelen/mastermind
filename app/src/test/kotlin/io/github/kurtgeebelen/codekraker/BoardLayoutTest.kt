package io.github.kurtgeebelen.codekraker

import androidx.compose.ui.geometry.Offset
import io.github.kurtgeebelen.codekraker.engine.Preset
import io.github.kurtgeebelen.codekraker.ui.BoardLayout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class BoardLayoutTest {
    private val sizes = listOf(1080f to 1500f, 1500f to 800f, 300f to 3000f, 2400f to 1400f)

    private fun layouts() = sequence {
        for (preset in Preset.entries) for ((w, h) in sizes) yield(BoardLayout(w, h, preset.rules.pegs, preset.rules.rows))
    }

    @Test
    fun `the board fits, centred, as large as it can be`() {
        for (l in layouts()) {
            val b = l.board
            assertTrue(b.left >= -0.01f && b.top >= -0.01f && b.right <= l.width + 0.01f && b.bottom <= l.height + 0.01f)
            assertEquals(l.width / 2, b.center.x, 0.5f)
            assertEquals(l.height / 2, b.center.y, 0.5f)
            assertTrue("touches two sides", b.width >= l.width - 0.5f || b.height >= l.height - 0.5f)
        }
    }

    @Test
    fun `a cell is never larger than the maximum`() {
        val l = BoardLayout(2000f, 3000f, 4, 10, maxCell = 100f)
        assertEquals(100f, l.cell, 0.001f)
        assertEquals(1000f, l.board.center.x, 0.5f)
    }

    @Test
    fun `pegs go left to right, rows top to bottom, the secret above the first row`() {
        for (l in layouts()) {
            for (row in 0 until l.rows) for (slot in 1 until l.pegs) {
                assertTrue(l.pegCenter(row, slot).x > l.pegCenter(row, slot - 1).x)
                assertEquals(l.pegCenter(row, slot).y, l.pegCenter(row, slot - 1).y, 0.001f)
            }
            for (row in 1 until l.rows) assertTrue(l.pegCenter(row, 0).y > l.pegCenter(row - 1, 0).y)
            assertTrue(l.secret.bottom <= l.rowRect(0).top)
            for (slot in 0 until l.pegs) assertEquals(l.pegCenter(0, slot).x, l.secretCenter(slot).x, 0.001f)
            assertTrue(l.rowRect(l.rows - 1).bottom <= l.board.bottom)
        }
    }

    @Test
    fun `the pins sit right of the pegs, inside the board and their row`() {
        for (l in layouts()) for (row in 0 until l.rows) {
            val pins = l.pinsRect(row)
            assertTrue(pins.left > l.pegCenter(row, l.pegs - 1).x + l.pegRadius)
            assertTrue(pins.right <= l.board.right)
            for (i in 0 until l.pegs) {
                val p = l.pinCenter(row, i)
                assertTrue("pin $i of row $row", pins.contains(p))
                assertTrue(p.y - l.pinRadius >= l.rowRect(row).top - 0.01f && p.y + l.pinRadius <= l.rowRect(row).bottom + 0.01f)
            }
            assertEquals("no two pins in one place", l.pegs, (0 until l.pegs).map { l.pinCenter(row, it) }.toSet().size)
        }
    }

    @Test
    fun `a tap finds the slot of the given row, and nothing elsewhere`() {
        for (l in layouts()) {
            for (slot in 0 until l.pegs) {
                assertEquals(slot, l.slotAt(l.pegCenter(3, slot), 3))
                assertNull("another row", l.slotAt(l.pegCenter(3, slot), 4))
            }
            assertNull("the row number", l.slotAt(l.labelCenter(3), 3))
            assertNull("the pins", l.slotAt(l.pinCenter(3, 0), 3))
            assertNull("outside", l.slotAt(Offset(-10f, -10f), 0))
        }
    }
}
