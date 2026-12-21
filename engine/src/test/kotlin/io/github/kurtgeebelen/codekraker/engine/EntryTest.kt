package io.github.kurtgeebelen.codekraker.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class EntryTest {
    @Test
    fun `colours fill the slots from left to right`() {
        var entry = Entry(classic)
        assertTrue(entry.isEmpty)
        assertNull(entry.toCode())
        entry = entry.put(0).put(0).put(5)
        assertEquals(listOf(0, 0, 5, null), entry.slots)
        assertEquals(3, entry.cursor)
        entry = entry.put(2)
        assertTrue(entry.isComplete)
        assertNull(entry.cursor, "no slot left to fill")
        assertEquals(code("1163"), entry.toCode())
        assertEquals(entry, entry.put(1), "a full entry takes no more colours")
    }

    @Test
    fun `tapping a slot selects it, tapping it again empties it`() {
        var entry = Entry(classic).put(0).put(1).put(2).put(3)
        entry = entry.tap(1)
        assertEquals(1, entry.cursor)
        entry = entry.put(5)
        assertEquals(code("1634"), entry.toCode())
        assertNull(entry.cursor)
        entry = entry.tap(2).tap(2)
        assertEquals(listOf(0, 5, null, 3), entry.slots)
        assertEquals(2, entry.cursor)
        assertEquals(entry, entry.tap(7), "no such slot")
    }

    @Test
    fun `after filling a slot in the middle, the cursor goes to the next empty one`() {
        val entry = Entry(classic).tap(2).put(4)
        assertEquals(listOf(null, null, 4, null), entry.slots)
        assertEquals(3, entry.cursor)
        assertEquals(0, entry.put(1).cursor, "and round to the start")
    }

    @Test
    fun `erase empties the last filled slot`() {
        val entry = Entry(classic).put(0).put(1).put(2).erase()
        assertEquals(listOf(0, 1, null, null), entry.slots)
        assertEquals(2, entry.cursor)
        assertEquals(Entry(classic), Entry(classic).erase())
    }

    @Test
    fun `without repeats, a colour that is used elsewhere can't be put again`() {
        var entry = Entry(easy).put(0).put(1)
        assertFalse(entry.canPut(0))
        assertEquals(entry, entry.put(1))
        assertTrue(entry.canPut(2))
        entry = entry.tap(1)
        assertTrue(entry.canPut(1), "the selected slot's own colour may go back")
        assertFalse(entry.canPut(0))
        assertFalse(entry.canPut(6), "only 6 colours")
    }

    @Test
    fun `an entry can start from a code`() {
        val entry = Entry.of(classic, code("1234"))
        assertEquals(code("1234"), entry.toCode())
        assertNull(entry.cursor)
    }
}
