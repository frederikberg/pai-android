package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.AnswerBlockerResponse
import com.frederikberg.pai.contract.ForkResponse
import com.frederikberg.pai.contract.ImageText
import com.frederikberg.pai.contract.Message
import com.frederikberg.pai.contract.MessageFindResult
import com.frederikberg.pai.contract.ResumeResponse
import com.frederikberg.pai.kit.api.ForkAction
import com.frederikberg.pai.kit.api.MessageWindow
import com.frederikberg.pai.kit.api.answerBlocker
import com.frederikberg.pai.kit.api.closeSession
import com.frederikberg.pai.kit.api.exportSession
import com.frederikberg.pai.kit.api.findMessages
import com.frederikberg.pai.kit.api.forkSession
import com.frederikberg.pai.kit.api.getNotification
import com.frederikberg.pai.kit.api.getSessionAttachment
import com.frederikberg.pai.kit.api.getSessionAttachmentText
import com.frederikberg.pai.kit.api.listMessages
import com.frederikberg.pai.kit.api.postFeedback
import com.frederikberg.pai.kit.api.putReadPosition
import com.frederikberg.pai.kit.api.resumeSession
import com.frederikberg.pai.kit.live.ConnectionState
import com.frederikberg.pai.kit.live.SessionEvent
import com.frederikberg.pai.kit.live.StreamConnections
import com.frederikberg.pai.kit.live.StreamGone
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.RawBody
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch

/** What a session's live stream says, flattened so a store reads one flow. */
sealed interface TranscriptSignal {
    data class Event(
        val event: SessionEvent,
    ) : TranscriptSignal

    data class Link(
        val state: ConnectionState,
    ) : TranscriptSignal

    data class Gone(
        val gone: StreamGone,
    ) : TranscriptSignal
}

/** Everything a transcript reads from or tells the server; tests stand a fake in its place. */
interface TranscriptRemote {
    suspend fun page(
        sessionId: String,
        window: MessageWindow,
        limit: Int,
    ): List<Message>

    /**
     * The live stream of [sessionId], resuming after [resumeFromEventId] when given. Without a resume
     * point the server replays the whole history, so the store passes the newest id it already read.
     */
    fun signals(
        sessionId: String,
        resumeFromEventId: Long?,
    ): Flow<TranscriptSignal>

    suspend fun answerBlocker(
        sessionId: String,
        key: String,
    ): AnswerBlockerResponse

    /** Stops the session's process and launches it again. */
    suspend fun restart(sessionId: String): ResumeResponse

    /** A file the session's machine holds, fetched with the bearer. */
    suspend fun attachment(
        sessionId: String,
        path: String,
    ): RawBody

    /** The text of a picture the session names, read now. */
    suspend fun attachmentText(
        sessionId: String,
        path: String,
    ): ImageText

    suspend fun find(
        sessionId: String,
        text: String?,
        kind: String?,
    ): MessageFindResult

    /** Answers the server's time for the save. */
    suspend fun saveReadPosition(
        sessionId: String,
        messageId: Long,
        offsetPx: Int,
        atBottom: Boolean,
    ): String?

    /** The message a notification points at; null for one without an anchor. */
    suspend fun notificationMessageId(notificationId: String): Long?

    suspend fun fork(
        sessionId: String,
        messageId: Long,
        action: ForkAction,
    ): ForkResponse

    suspend fun feedback(
        sessionId: String,
        text: String,
        clientMessageId: String,
    ): Boolean

    suspend fun export(sessionId: String): RawBody
}

class ApiTranscriptRemote(
    private val api: ApiClient,
    private val streams: StreamConnections,
) : TranscriptRemote {
    override suspend fun page(
        sessionId: String,
        window: MessageWindow,
        limit: Int,
    ) = api.listMessages(sessionId, window, limit)

    override fun signals(
        sessionId: String,
        resumeFromEventId: Long?,
    ): Flow<TranscriptSignal> =
        channelFlow {
            val stream = streams.openSession(sessionId, resumeFromEventId)
            // Collectors first: the events flow replays nothing to a late subscriber.
            launch(start = CoroutineStart.UNDISPATCHED) {
                stream.events.collect { send(TranscriptSignal.Event(it)) }
            }
            launch(start = CoroutineStart.UNDISPATCHED) {
                stream.visibleConnectionState.collect { send(TranscriptSignal.Link(it)) }
            }
            launch(start = CoroutineStart.UNDISPATCHED) {
                stream.gone.filterNotNull().collect { send(TranscriptSignal.Gone(it)) }
            }
            stream.connect()
            awaitClose { streams.closeSession(stream) }
        }

    override suspend fun answerBlocker(
        sessionId: String,
        key: String,
    ) = api.answerBlocker(sessionId, key)

    override suspend fun restart(sessionId: String): ResumeResponse {
        // A close that did not take still leaves the relaunch worth trying, which reports its own failure.
        runCatching { api.closeSession(sessionId) }
        return api.resumeSession(sessionId)
    }

    override suspend fun attachment(
        sessionId: String,
        path: String,
    ) = api.getSessionAttachment(sessionId, path)

    override suspend fun attachmentText(
        sessionId: String,
        path: String,
    ) = api.getSessionAttachmentText(sessionId, path)

    override suspend fun find(
        sessionId: String,
        text: String?,
        kind: String?,
    ) = api.findMessages(sessionId, text = text, kind = kind)

    override suspend fun saveReadPosition(
        sessionId: String,
        messageId: Long,
        offsetPx: Int,
        atBottom: Boolean,
    ) = api.putReadPosition(sessionId, messageId, offsetPx, atBottom)

    override suspend fun notificationMessageId(notificationId: String): Long? =
        api
            .getNotification(
                notificationId,
            ).anchor
            ?.messageId

    override suspend fun fork(
        sessionId: String,
        messageId: Long,
        action: ForkAction,
    ) = api.forkSession(sessionId, messageId, action)

    override suspend fun feedback(
        sessionId: String,
        text: String,
        clientMessageId: String,
    ) = api.postFeedback(sessionId, text, clientMessageId)

    override suspend fun export(sessionId: String) = api.exportSession(sessionId)
}
