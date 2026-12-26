package com.frederikberg.pai.kit.dictation

import com.frederikberg.pai.kit.cache.DiskStore
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.File

/** One recording this phone keeps: the audio is in [RecordingFiles] under [id], the rest is here. */
@Serializable
data class KeptRecording(
    val id: String,
    /** What the take was for: a session id, the new-session key or the name another field gave. */
    val target: String,
    val startedAtMs: Long,
    val samples: Int = 0,
    /** What was heard, without the prefix a draft carries; empty until there is something. */
    val words: String = "",
    /** False while part of what was said is not in [words]: no connection, or the app was closed during the take. */
    val complete: Boolean = false,
    /** The take is still running; one found so at a start belongs to a process that died. */
    val open: Boolean = false,
    /** Taken out of the list; its audio goes once Undo is over. */
    val deleted: Boolean = false,
) {
    val durationMs: Long get() = samples * 1000L / VoiceFrames.UPLINK_HZ
}

/** Where the audio of recordings lives. Calls block. */
interface RecordingFiles {
    fun create(id: String): TakeRecording

    /** The audio of [id] as it stands; null when there is none. */
    fun open(id: String): TakeRecording?

    fun ids(): Set<String>
}

class DirectoryRecordings(
    private val directory: File,
) : RecordingFiles {
    private fun file(id: String) = File(directory, "$id$SUFFIX")

    override fun create(id: String): TakeRecording = FileTakeRecording(file(id))

    override fun open(id: String): TakeRecording? =
        file(id).takeIf { it.isFile }?.let { FileTakeRecording(it, keep = true) }

    override fun ids(): Set<String> =
        directory
            .list()
            .orEmpty()
            .filter { it.endsWith(SUFFIX) }
            .map { it.removeSuffix(SUFFIX) }
            .toSet()

    private companion object {
        const val SUFFIX = ".pcm"
    }
}

/** For tests and fixture runs. */
class InMemoryRecordings : RecordingFiles {
    private val held = HashMap<String, InMemoryTakeRecording>()

    override fun create(id: String): TakeRecording =
        InMemoryTakeRecording().also { synchronized(held) { held[id] = it } }

    override fun open(id: String): TakeRecording? = synchronized(held) { held[id] }?.takeIf { !it.deleted }

    override fun ids(): Set<String> = synchronized(held) { held.filterValues { !it.deleted }.keys.toSet() }
}

/** What asking for the words of a recording came to. */
sealed interface TranscribeResult {
    data class Words(
        val text: String,
    ) : TranscribeResult

    data object NoConnection : TranscribeResult

    data object Failed : TranscribeResult
}

/**
 * The recordings of this phone, newest first. Every take is written here from its first sample, so what somebody said
 * outlives a lost connection, a cancelled take and a killed process; the newest [KEEP] stay, and one whose words are
 * not all in goes last.
 */
class RecordingLibrary(
    private val scope: CoroutineScope,
    private val disk: DiskStore,
    private val files: RecordingFiles,
    private val transcribe: suspend (String, ByteArray, String?) -> String,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) {
    private val _recordings = MutableStateFlow<List<KeptRecording>>(emptyList())

    /** The list as a person sees it: a running take and a deleted one are not in it. */
    val recordings: StateFlow<List<KeptRecording>> = _recordings.asStateFlow()

    private val _transcribing = MutableStateFlow<Set<String>>(emptySet())
    val transcribing: StateFlow<Set<String>> = _transcribing.asStateFlow()

    private val lock = Any()
    private var all: List<KeptRecording> = emptyList()

    init {
        // What an earlier process left: a take it died in becomes a recording, audio nothing refers to goes.
        val stored = disk.read(NAME, SERIALIZER).orEmpty()
        val present = files.ids()
        val kept =
            stored.filter { it.id in present && !it.deleted }.map { recording ->
                if (!recording.open) {
                    recording
                } else {
                    val samples = files.open(recording.id)?.let { audio -> audio.samples.also { audio.close() } } ?: 0
                    recording.copy(open = false, samples = samples)
                }
            }
        (present - kept.map { it.id }.toSet()).forEach { files.open(it)?.delete() }
        publish(kept.filter { it.samples >= WORTH_KEEPING_SAMPLES })
    }

    fun begin(
        id: String,
        target: String,
        atMs: Long,
    ): TakeRecording {
        val audio = files.create(id)
        change { list -> listOf(KeptRecording(id, target, atMs, open = true)) + list }
        return audio
    }

    /** The words of the running take [id] so far, so a process death leaves them with the recording. */
    fun note(
        id: String,
        words: String,
    ) = change { list -> list.map { if (it.id == id) it.copy(words = words) else it } }

    /** The take [id] is over. A tap too short to hold a word is not kept. */
    fun finish(
        id: String,
        samples: Int,
        words: String,
        complete: Boolean,
    ) {
        if (samples < WORTH_KEEPING_SAMPLES && words.isEmpty()) {
            files.open(id)?.delete()
            return change { list -> list.filter { it.id != id } }
        }
        change { list ->
            list.map {
                if (it.id != id) it else it.copy(samples = samples, words = words, complete = complete, open = false)
            }
        }
        evict()
    }

    fun delete(id: String) {
        change { list -> list.map { if (it.id == id) it.copy(deleted = true) else it } }
        scope.launch {
            delay(UNDO_MS)
            val gone = synchronized(lock) { all.any { it.id == id && it.deleted } }
            if (gone) remove(id)
        }
    }

    fun undoDelete(id: String) = change { list -> list.map { if (it.id == id) it.copy(deleted = false) else it } }

    /** Asks the server for the words of the whole recording [id] and keeps them with it. */
    suspend fun transcribe(id: String): TranscribeResult {
        if (id in _transcribing.value) return TranscribeResult.Failed
        _transcribing.update { it + id }
        try {
            val audio = withContext(io) { files.open(id) } ?: return TranscribeResult.Failed
            var words = ""
            try {
                var start = 0
                while (start < audio.samples) {
                    val piece = SampleRange(start, minOf(audio.samples, start + Dictation.MAX_PIECE_SAMPLES))
                    val wav = withContext(io) { wavOf(audio.read(piece)) }
                    val previous = words.takeLast(TakeText.PREVIOUS_TEXT_CHARS).ifEmpty { null }
                    words = "$words ${transcribe(id, wav, previous).trim()}".trim()
                    start = piece.end
                }
            } finally {
                audio.close()
            }
            change { list -> list.map { if (it.id == id) it.copy(words = words, complete = true) else it } }
            return TranscribeResult.Words(words)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            return if (e.statusCode == null) TranscribeResult.NoConnection else TranscribeResult.Failed
        } finally {
            _transcribing.update { it - id }
        }
    }

    private fun remove(id: String) {
        files.open(id)?.delete()
        change { list -> list.filter { it.id != id } }
    }

    private fun evict() {
        val settled = synchronized(lock) { all.filter { !it.open && !it.deleted } }
        if (settled.size <= KEEP) return
        settled
            .sortedWith(compareBy<KeptRecording> { !it.complete }.thenBy { it.startedAtMs })
            .take(settled.size - KEEP)
            .forEach { remove(it.id) }
    }

    private fun change(edit: (List<KeptRecording>) -> List<KeptRecording>) =
        synchronized(lock) { publish(edit(all)) }

    private fun publish(next: List<KeptRecording>) {
        all = next.sortedByDescending { it.startedAtMs }
        disk.write(NAME, SERIALIZER, all)
        _recordings.value = all.filter { !it.open && !it.deleted }
    }

    companion object {
        const val KEEP = 10

        /** Half a second: less is a slip of the finger. */
        const val WORTH_KEEPING_SAMPLES = VoiceFrames.UPLINK_HZ / 2

        /** Longer than any message with Undo stays up. */
        const val UNDO_MS = 30_000L

        private const val NAME = "recordings"
        private val SERIALIZER = ListSerializer(KeptRecording.serializer())
    }
}
