package io.github.kurtgeebelen.codekraker.engine

import kotlin.test.Test
import kotlin.test.assertEquals

class PinEntryTest {
    @Test
    fun `a tap turns a hole black, then white, then empty`() {
        var pins = PinEntry(classic)
        assertEquals(fb("0b0w"), pins.toFeedback())
        pins = pins.tap(2)
        assertEquals(fb("1b0w"), pins.toFeedback())
        pins = pins.tap(2).tap(0)
        assertEquals(fb("1b1w"), pins.toFeedback())
        pins = pins.tap(2)
        assertEquals(fb("1b0w"), pins.toFeedback())
        assertEquals(pins, pins.tap(4), "no such hole")
    }

    @Test
    fun `an answer shows its black pins first`() {
        assertEquals(listOf(Pin.BLACK, Pin.WHITE, Pin.WHITE, Pin.NONE, Pin.NONE), PinEntry.of(fb("1b2w"), 5).holes)
        assertEquals(fb("1b2w"), PinEntry.of(fb("1b2w"), 5).toFeedback())
    }
}
