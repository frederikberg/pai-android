package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.AnswerBlockerResponse
import com.frederikberg.pai.contract.AnswerBlockerStatus
import com.frederikberg.pai.contract.ForkResponse
import com.frederikberg.pai.contract.ImageText
import com.frederikberg.pai.contract.ImageTextState
import com.frederikberg.pai.contract.Message
import com.frederikberg.pai.contract.MessageFindResult
import com.frederikberg.pai.contract.MessageType
import com.frederikberg.pai.contract.ResumeResponse
import com.frederikberg.pai.contract.ResumeStatus
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionStatus
import com.frederikberg.pai.kit.api.ForkAction
import com.frederikberg.pai.kit.api.MessageWindow
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.net.RawBody
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.receiveAsFlow

const val SESSION = "s1"

fun user(
    id: Long,
    text: String = "message $id",
    subtype: String? = null,
) = Message(id, SESSION, MessageType.User, subtype = subtype, content = text, timestamp = "2026-11-20T09:00:00+00:00")

fun reply(
    id: Long,
    text: String = "reply $id",
) = Message(id, SESSION, MessageType.Assistant, content = text, timestamp = "2026-11-20T09:00:00+00:00")

fun session(
    id: String = SESSION,
    block: Session.() -> Session = { this },
) = Session(id = id, sessionType = "home", status = SessionStatus.Active).block()

/** A server held in memory: [history] is the whole transcript, pages are cut from it the way the server cuts them. */
class FakeTranscriptRemote(
    var history: List<Message> = (1L..10L).map { if (it % 2 == 1L) user(it) else reply(it) },
) : TranscriptRemote {
    val pages = mutableListOf<MessageWindow>()
    val streamsOpened = mutableListOf<Long?>()
    val saves = mutableListOf<Triple<Long, Int, Boolean>>()
    val finds = mutableListOf<Pair<String?, String?>>()
    var signals = Channel<TranscriptSignal>(Channel.UNLIMITED)
    var findResult = MessageFindResult()
    var notificationAnchor: Long? = null
    var failPages = false

    override suspend fun page(
        sessionId: String,
        window: MessageWindow,
        limit: Int,
    ): List<Message> {
        pages += window
        if (failPages) throw ApiError.Http(500, "Internal Server Error")
        val sorted = history.sortedBy { it.id }
        return when (window) {
            MessageWindow.Tail -> sorted.takeLast(limit)
            is MessageWindow.Before -> sorted.filter { it.id < window.beforeId }.takeLast(limit)
            is MessageWindow.After -> sorted.filter { it.id > window.afterId }.take(limit)
            is MessageWindow.Around -> {
                if (sorted.none { it.id == window.aroundId }) throw ApiError.Detail("No message", 404)
                sorted.filter { it.id <= window.aroundId }.takeLast((limit + 1) / 2) +
                    sorted.filter { it.id > window.aroundId }.take(limit / 2)
            }
        }
    }

    override fun signals(
        sessionId: String,
        resumeFromEventId: Long?,
    ): Flow<TranscriptSignal> {
        streamsOpened += resumeFromEventId
        return signals.receiveAsFlow()
    }

    override suspend fun answerBlocker(
        sessionId: String,
        key: String,
    ) = AnswerBlockerResponse(AnswerBlockerStatus.Ok)

    override suspend fun restart(sessionId: String) = ResumeResponse(ResumeStatus.Resumed)

    override suspend fun attachment(
        sessionId: String,
        path: String,
    ) = RawBody(ByteArray(0), "image/png", null)

    override suspend fun attachmentText(
        sessionId: String,
        path: String,
    ) = ImageText(ImageTextState.Ready, "text of $path")

    override suspend fun find(
        sessionId: String,
        text: String?,
        kind: String?,
    ): MessageFindResult {
        finds += text to kind
        return findResult
    }

    override suspend fun saveReadPosition(
        sessionId: String,
        messageId: Long,
        offsetPx: Int,
        atBottom: Boolean,
    ): String {
        saves += Triple(messageId, offsetPx, atBottom)
        return "2026-11-20T10:00:00+00:00"
    }

    override suspend fun notificationMessageId(notificationId: String) = notificationAnchor

    override suspend fun fork(
        sessionId: String,
        messageId: Long,
        action: ForkAction,
    ) = ForkResponse(action.wire, session())

    override suspend fun feedback(
        sessionId: String,
        text: String,
        clientMessageId: String,
    ) = false

    override suspend fun export(sessionId: String) = RawBody(ByteArray(0), "application/json", "export.json")
}
