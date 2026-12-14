package com.frederikberg.pai.kit.playback

import com.frederikberg.pai.contract.PlaybackVoices
import com.frederikberg.pai.kit.api.PlaybackPreferences
import com.frederikberg.pai.kit.api.fetchVoiceSample
import com.frederikberg.pai.kit.api.getPlaybackPreferences
import com.frederikberg.pai.kit.api.getPlaybackVoices
import com.frederikberg.pai.kit.api.patchPlaybackPreferences
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

/** The reads and writes the voices page makes; the real one is [ApiVoicesRemote]. */
interface VoicesRemote {
    suspend fun voices(): PlaybackVoices

    suspend fun preferences(): PlaybackPreferences

    /** [voiceId] null with [clearVoice] puts the voice back to the default. */
    suspend fun save(
        voiceId: String? = null,
        clearVoice: Boolean = false,
        speed: Double? = null,
    ): PlaybackPreferences

    suspend fun sample(voiceId: String): ByteArray
}

class ApiVoicesRemote(
    private val api: ApiClient,
) : VoicesRemote {
    override suspend fun voices() = refusing { api.getPlaybackVoices() }

    override suspend fun preferences() = api.getPlaybackPreferences()

    override suspend fun save(
        voiceId: String?,
        clearVoice: Boolean,
        speed: Double?,
    ) = api.patchPlaybackPreferences(voiceId, clearVoice, speed)

    override suspend fun sample(voiceId: String) = refusing { api.fetchVoiceSample(voiceId) }
}

/** The speaker a voice sample plays through; separate from the reply's player so trying a voice never replaces the reply in hand. */
interface VoiceSamplePlayer {
    /** The sample played to its end. */
    var onFinished: (() -> Unit)?

    @Throws(PlaybackOutputException::class)
    fun play(audio: ByteArray)

    fun stop()
}

enum class VoiceSampleState { Idle, Loading, Playing }

/** One row of the voice list: the voice and the language heading it sits under. */
data class VoiceOption(
    val voiceId: String,
    val label: String,
    val group: String?,
)

/** What the voices page draws. */
data class VoicesState(
    /** Null until the first answer. */
    val voices: PlaybackVoices? = null,
    val preferences: PlaybackPreferences? = null,
    /** The sentence for a list or setting that could not be read. */
    val loadError: String? = null,
    val saveError: String? = null,
    val sample: VoiceSampleState = VoiceSampleState.Idle,
    val sampleError: String? = null,
) {
    val options: List<VoiceOption> get() = voices?.let(VoiceChoices::options).orEmpty()

    /** The voice the picker stands on: the person's own when the list holds it, else the default (what the server uses too). */
    val pickedVoiceId: String?
        get() = preferences?.voiceId?.takeIf { id -> options.any { it.voiceId == id } }

    /** The voice the person hears: their own, else the default. */
    val effectiveVoiceId: String? get() = pickedVoiceId ?: voices?.defaultVoiceId

    val defaultLabel: String
        get() = voices?.let { VoiceChoices.labelOf(it, it.defaultVoiceId) }.orEmpty()
}

object VoiceChoices {
    /** The model's voices as a picker lists them: name and gender when known, with the language name added once there are several. */
    fun options(voices: PlaybackVoices): List<VoiceOption> {
        val many =
            voices.voices
                .map { it.language }
                .toSet()
                .size > 1
        return voices.voices.map { voice ->
            val group = voice.language?.let(::languageName)
            val name = voice.gender?.let { "${voice.name}, $it" } ?: voice.name
            VoiceOption(voice.voiceId, if (many && group != null) "$name, $group" else name, group)
        }
    }

    /** A voice id as the person reads it: its listed label, else the id itself. */
    fun labelOf(
        voices: PlaybackVoices,
        voiceId: String,
    ): String = options(voices).firstOrNull { it.voiceId == voiceId }?.label ?: voiceId

    /** `de-DE` as "German (Germany)"; a code the platform cannot name stays as written. */
    fun languageName(code: String): String =
        Locale.forLanguageTag(code).getDisplayName(Locale.ENGLISH).takeIf { it.isNotBlank() && it != code } ?: code
}

/**
 * The voice and speed replies are read aloud with, and the Try button's sample. Both settings are the
 * person's own and follow them to every device. Trying a voice plays the server's cached demo sentence;
 * pressing it again while it plays stops it, and so does a change of voice.
 */
class PlaybackVoicesStore(
    private val scope: CoroutineScope,
    private val remote: VoicesRemote,
    private val player: VoiceSamplePlayer,
) {
    private val _state = MutableStateFlow(VoicesState())
    val state: StateFlow<VoicesState> = _state.asStateFlow()

    /** Bumped by every Try and stop; an answer that finds it moved is stale and dropped. */
    private var epoch = 0

    init {
        player.onFinished = { _state.update { it.copy(sample = VoiceSampleState.Idle) } }
    }

    /** Reads the person's own voice and speed, which the player needs before anything else. */
    fun loadPreferences() {
        scope.launch {
            runCatchingApi { remote.preferences() }
                .onSuccess { prefs -> _state.update { it.copy(preferences = prefs, loadError = null) } }
                .onFailure { e -> _state.update { it.copy(loadError = e.message) } }
        }
    }

    /** Reads the person's settings and the voice list; either failing is said, never an endless wait. */
    fun load() {
        scope.launch {
            val failure = StringBuilder()
            runCatchingApi { remote.preferences() }
                .onSuccess { prefs -> _state.update { it.copy(preferences = prefs) } }
                .onFailure { failure.append(it.message) }
            runCatchingApi { remote.voices() }
                .onSuccess { voices -> _state.update { it.copy(voices = voices) } }
                .onFailure { if (failure.isEmpty()) failure.append(it.message) }
            _state.update { it.copy(loadError = failure.toString().ifEmpty { null }) }
        }
    }

    /** Picks [voiceId], or the default for null; shown at once, put back if the server refuses. */
    fun pickVoice(voiceId: String?) {
        stopSample()
        val before = _state.value.preferences ?: return
        if (before.voiceId == voiceId) return
        save(before, before.copy(voiceId = voiceId)) { remote.save(voiceId = voiceId, clearVoice = voiceId == null) }
    }

    fun pickSpeed(speed: Double) {
        val before = _state.value.preferences ?: return
        if (before.speed == speed) return
        save(before, before.copy(speed = speed)) { remote.save(speed = speed) }
    }

    /** Takes a speed the player's own buttons set, so the page shows it without reading again. */
    fun speedChanged(speed: Double) = _state.update { it.copy(preferences = it.preferences?.copy(speed = speed)) }

    private fun save(
        before: PlaybackPreferences,
        shown: PlaybackPreferences,
        write: suspend () -> PlaybackPreferences,
    ) {
        _state.update { it.copy(preferences = shown, saveError = null) }
        scope.launch {
            runCatchingApi { write() }
                .onSuccess { saved -> _state.update { it.copy(preferences = saved) } }
                .onFailure { e -> _state.update { it.copy(preferences = before, saveError = e.message) } }
        }
    }

    /** Plays the demo sentence of [voiceId] (null: the one the person hears), or stops it while it plays. */
    fun tryVoice(voiceId: String? = _state.value.effectiveVoiceId) {
        if (_state.value.sample != VoiceSampleState.Idle) {
            stopSample()
            return
        }
        val id = voiceId ?: return
        val mine = ++epoch
        _state.update { it.copy(sample = VoiceSampleState.Loading, sampleError = null) }
        scope.launch {
            runCatchingApi { remote.sample(id) }
                .onSuccess { audio ->
                    if (mine != epoch) return@onSuccess
                    try {
                        player.play(audio)
                        _state.update { it.copy(sample = VoiceSampleState.Playing) }
                    } catch (e: PlaybackOutputException) {
                        _state.update { it.copy(sample = VoiceSampleState.Idle, sampleError = e.message) }
                    }
                }.onFailure { e ->
                    if (mine ==
                        epoch
                    ) {
                        _state.update { it.copy(sample = VoiceSampleState.Idle, sampleError = e.message) }
                    }
                }
        }
    }

    fun stopSample() {
        epoch++
        player.stop()
        _state.update { it.copy(sample = VoiceSampleState.Idle) }
    }

    private suspend fun <T> runCatchingApi(block: suspend () -> T): Result<T> =
        try {
            Result.success(block())
        } catch (e: CancellationException) {
            throw e
        } catch (e: PlaybackRefusal) {
            Result.failure(e)
        } catch (e: ApiError) {
            Result.failure(e)
        }
}
