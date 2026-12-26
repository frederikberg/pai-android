package com.frederikberg.pai.transcript

import com.frederikberg.pai.attachments.AttachmentSource
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.Message
import com.frederikberg.pai.kit.fixtures.TranscriptFixtures
import com.frederikberg.pai.kit.net.RawBody
import com.frederikberg.pai.kit.transcript.ActivityFold
import com.frederikberg.pai.kit.transcript.Landing
import com.frederikberg.pai.kit.transcript.LandingTarget
import com.frederikberg.pai.kit.transcript.MessageRouting
import com.frederikberg.pai.kit.transcript.SessionHeader
import com.frederikberg.pai.kit.transcript.TranscriptPhase
import com.frederikberg.pai.kit.transcript.TranscriptRow
import com.frederikberg.pai.kit.transcript.TranscriptState
import kotlinx.serialization.builtins.ListSerializer
import java.time.ZoneOffset

/** The pieces a conversation is drawn from, for the tests of its screens. */
object ConversationParts {
    fun rows(messages: List<Message>): List<TranscriptRow> =
        ActivityFold.withTimes(ActivityFold.fold(messages.flatMap(MessageRouting::rows))) {
            it.atOffset(ZoneOffset.UTC).toLocalDate()
        }

    /** The long sample conversation, which has every kind of row. */
    val trip: List<Message> =
        ContractJson.decodeFromString(
            ListSerializer(Message.serializer()),
            TranscriptFixtures.patterns.getValue("GET /api/session/{id}/messages"),
        )

    /** Away from the end, so that a test may scroll without the list following the newest message. */
    fun state(rows: List<TranscriptRow>) =
        TranscriptState(
            phase = TranscriptPhase.Ready,
            rows = rows,
            landing = Landing(LandingTarget.End, null, 1),
            following = false,
        )

    fun header(state: DisplayState = DisplayState.Done) =
        SessionHeader(state, null, null, "Opus 5.5", false, 18_400, 0, 0, null, null)

    fun list(log: (String) -> Unit = {}) =
        ListCallbacks({}, {}, {}, {}, { _, _ -> }, { log("landed") }, { log("older") }, {})

    fun rowContext(
        running: Boolean = false,
        marked: Long? = null,
        log: (String) -> Unit = {},
    ) = RowContext(
        sessionId = "s1",
        marked = marked,
        running = running,
        source = AttachmentSource { RawBody(ByteArray(0), "image/png", null) },
        onOpen = { log("open:$it") },
        onShowAll = { log("all:$it") },
        onOpenTable = { key, index -> log("table:$key:$index") },
        onCopy = { log("copy:$it") },
        onOpenFile = { path, _ -> log("file:$path") },
        onLink = { log("link:$it") },
        onFork = { log("fork:$it") },
        onListen = { log("listen:$it") },
        onPullBack = { log("back:$it") },
        onRetry = { log("retry:$it") },
        item = { _, _ -> },
        listen = {},
    )

    fun actions(
        terminal: Boolean = true,
        log: (String) -> Unit = {},
    ) =
        TranscriptActions(
            onBack = {},
            onRetry = {},
            onJumpToEnd = { log("end") },
            onMenu = { log("menu") },
            onCloseSearch = {},
            onSearchText = {},
            onSearchKind = {},
            onSearchOlder = {},
            onSearchNewer = {},
            banners =
                BannerActions(
                    onAnswer = { log("answer:$it") },
                    onRestart = {},
                    onOpenMoved = { log("moved") },
                    onOpenTerminal = if (terminal) ({ log("terminal") }) else null,
                    onPutBack = { log("put-back:$it") },
                    onReport = { log("report") },
                ),
        )
}
