package io.github.kurtgeebelen.codekraker.engine

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SettingsTest {
    @Test
    fun `settings survive saving`() {
        val settings = Settings(Preset.HARD, manual = true, playerId = "abc")
        assertEquals(settings, Settings.fromJson(settings.toJson()))
    }

    @Test
    fun `missing values get their defaults, unknown ones are ignored`() {
        assertEquals(Settings(), Settings.fromJson("{}"))
        assertEquals(Settings(Preset.EASY), Settings.fromJson("""{"preset":"EASY","later":true}"""))
        assertNull(Settings.fromJson("""{"preset":"NO_SUCH_PRESET"}"""))
    }
}
