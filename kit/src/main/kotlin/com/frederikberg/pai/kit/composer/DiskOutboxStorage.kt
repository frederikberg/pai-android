package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.kit.cache.DiskStore
import com.frederikberg.pai.kit.drafts.PickedFile
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.util.Base64

/**
 * The outbox as one document of [disk], replaced whole on every change, so a process death leaves
 * either the list before the change or the one after it. Entries are few and short-lived, so one
 * document costs nothing a file per entry would save.
 */
class DiskOutboxStorage(
    private val disk: DiskStore,
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : OutboxStorage {
    private val lock = Any()

    override suspend fun loadAll(): List<OutboxEntry> =
        withContext(io) {
            read().mapNotNull { runCatching { it.toEntry() }.getOrNull() }.sortedBy { it.createdAtMs }
        }

    override suspend fun put(entry: OutboxEntry) =
        withContext(io) {
            synchronized(lock) { write(read().filter { it.id != entry.id } + Stored.of(entry)) }
        }

    override suspend fun remove(id: String) =
        withContext(io) {
            synchronized(lock) { write(read().filter { it.id != id }) }
        }

    override suspend fun clear() = withContext(io) { disk.delete(DOCUMENT) }

    private fun read(): List<Stored> = disk.read(DOCUMENT, SERIALIZER).orEmpty()

    private fun write(entries: List<Stored>) {
        if (entries.isEmpty()) disk.delete(DOCUMENT) else disk.write(DOCUMENT, SERIALIZER, entries)
    }

    @Serializable
    private class StoredFile(
        val filename: String,
        val contentType: String,
        val base64: String,
    )

    @Serializable
    private class Stored(
        val id: String,
        val sessionId: String? = null,
        val sessionType: String? = null,
        val workingDir: String? = null,
        val model: String? = null,
        val thinking: String? = null,
        val noMemory: Boolean = false,
        val namespace: String? = null,
        val text: String,
        val draftAttachmentIds: List<String> = emptyList(),
        val inline: List<StoredFile> = emptyList(),
        val supersededUploadIds: List<String> = emptyList(),
        val state: String,
        val attempts: Int = 0,
        val nextAttemptAtMs: Long = 0,
        val lastError: String? = null,
        val createdAtMs: Long,
        val resultSessionId: String? = null,
        val resultMessageId: Long? = null,
        val resultAtMs: Long = 0,
        val draftVersion: Long? = null,
        val seenMessageId: Long? = null,
        val landsAtUserCount: Int = 0,
        val clientMode: String? = null,
        val mayHaveArrived: Boolean? = null,
    ) {
        fun toEntry(): OutboxEntry {
            val target =
                if (sessionId != null) {
                    OutboxTarget.Session(sessionId)
                } else {
                    OutboxTarget.NewSession(sessionType, workingDir, model, thinking, noMemory, namespace)
                }
            return OutboxEntry(
                id = id,
                target = target,
                text = text,
                draftAttachmentIds = draftAttachmentIds,
                inline = inline.map { PickedFile(it.filename, it.contentType, Base64.getDecoder().decode(it.base64)) },
                supersededUploadIds = supersededUploadIds,
                state = OutboxState.entries.first { it.name == state },
                attempts = attempts,
                nextAttemptAtMs = nextAttemptAtMs,
                lastError = lastError,
                createdAtMs = createdAtMs,
                result =
                    if (resultSessionId != null && resultMessageId != null) {
                        OutboxResult(resultSessionId, resultMessageId, resultAtMs)
                    } else {
                        null
                    },
                draftVersion = draftVersion,
                seenMessageId = seenMessageId,
                landsAtUserCount = landsAtUserCount,
                clientMode = clientMode,
                // An entry kept without the answer: any attempt may have arrived.
                mayHaveArrived = mayHaveArrived ?: (attempts > 0),
            )
        }

        companion object {
            fun of(entry: OutboxEntry): Stored {
                val session = entry.target as? OutboxTarget.Session
                val created = entry.target as? OutboxTarget.NewSession
                return Stored(
                    id = entry.id,
                    sessionId = session?.sessionId,
                    sessionType = created?.sessionType,
                    workingDir = created?.workingDir,
                    model = created?.model,
                    thinking = created?.thinking,
                    noMemory = created?.noMemory ?: false,
                    namespace = created?.namespace,
                    text = entry.text,
                    draftAttachmentIds = entry.draftAttachmentIds,
                    inline =
                        entry.inline.map {
                            StoredFile(it.filename, it.contentType, Base64.getEncoder().encodeToString(it.bytes))
                        },
                    supersededUploadIds = entry.supersededUploadIds,
                    state = entry.state.name,
                    attempts = entry.attempts,
                    nextAttemptAtMs = entry.nextAttemptAtMs,
                    lastError = entry.lastError,
                    createdAtMs = entry.createdAtMs,
                    resultSessionId = entry.result?.sessionId,
                    resultMessageId = entry.result?.messageId,
                    resultAtMs = entry.result?.atMs ?: 0,
                    draftVersion = entry.draftVersion,
                    seenMessageId = entry.seenMessageId,
                    landsAtUserCount = entry.landsAtUserCount,
                    clientMode = entry.clientMode,
                    mayHaveArrived = entry.mayHaveArrived,
                )
            }
        }
    }

    private companion object {
        const val DOCUMENT = "outbox"
        val SERIALIZER = ListSerializer(Stored.serializer())
    }
}
