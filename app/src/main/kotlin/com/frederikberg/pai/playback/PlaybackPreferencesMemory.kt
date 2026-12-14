package com.frederikberg.pai.playback

import android.content.SharedPreferences
import androidx.core.content.edit
import com.frederikberg.pai.kit.playback.PlaybackMemory
import com.frederikberg.pai.kit.playback.SessionPlayback
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

/** The sessions with playback on and the replies heard, kept in the app's preferences. An unreadable value starts over. */
class PlaybackPreferencesMemory(
    private val prefs: SharedPreferences,
) : PlaybackMemory {
    private val modesSerializer = MapSerializer(String.serializer(), Boolean.serializer())
    private val heardSerializer = ListSerializer(Long.serializer())

    override var modes: Map<String, SessionPlayback>
        get() =
            read(MODES, modesSerializer, emptyMap()).mapValues { (_, autoplay) -> SessionPlayback(autoplay) }
        set(
        value
        ) = prefs.edit { putString(MODES, Json.encodeToString(modesSerializer, value.mapValues { it.value.autoplay })) }

    override var heard: List<Long>
        get() = read(HEARD, heardSerializer, emptyList())
        set(value) = prefs.edit { putString(HEARD, Json.encodeToString(heardSerializer, value)) }

    private fun <T> read(
        key: String,
        serializer: kotlinx.serialization.KSerializer<T>,
        fallback: T,
    ): T =
        prefs.getString(key, null)?.let { runCatching { Json.decodeFromString(serializer, it) }.getOrNull() }
            ?: fallback

    private companion object {
        const val MODES = "modes"
        const val HEARD = "heard"
    }
}
