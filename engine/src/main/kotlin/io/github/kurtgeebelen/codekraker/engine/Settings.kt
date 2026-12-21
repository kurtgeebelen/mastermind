package io.github.kurtgeebelen.codekraker.engine

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** What the player chose last time. */
@Serializable
data class Settings(
    /** The rules for a game alone, and for a two-phone match this phone starts. */
    val preset: Preset = Preset.CLASSIC,
    /** As code maker on two phones: place the pins by hand (true), or let the app do it. */
    val manual: Boolean = false,
    /** This installation's random id in two-phone play; empty until first needed. */
    val playerId: String = "",
) {
    fun toJson(): String = json.encodeToString(this)

    companion object {
        /** Null if the data is unusable. */
        fun fromJson(text: String): Settings? = runCatching { json.decodeFromString<Settings>(text) }.getOrNull()

        private val json = Json {
            ignoreUnknownKeys = true
            encodeDefaults = true
        }
    }
}
