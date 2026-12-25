package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.Blocker
import com.frederikberg.pai.contract.BlockerKind
import com.frederikberg.pai.contract.BlockerOption
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.ForkResponse
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionState
import com.frederikberg.pai.contract.SseStatusEvent
import com.frederikberg.pai.kit.api.ForkAction
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.util.Locale

/**
 * The fields of a session the open session shows above its transcript, with the stream's newer word
 * taking over from the row once it has said anything.
 */
data class SessionHeader(
    val displayState: DisplayState?,
    val state: SessionState?,
    val blocker: Blocker?,
    val modelLabel: String?,
    val noMemory: Boolean,
    val tokens: Long,
    val agents: Int,
    val tasks: Int,
    val workingDir: String?,
    val lastError: String?,
) {
    /** The reason a send failed for good, or null; the server's own words. */
    val deliveryFailure: String? get() = lastError?.takeIf { it.isNotBlank() }

    companion object {
        fun of(
            session: Session?,
            status: SseStatusEvent?,
            streamTokens: Long?,
        ): SessionHeader =
            SessionHeader(
                displayState = status?.displayState ?: session?.displayState,
                state = status?.state ?: session?.state,
                blocker = if (status != null) status.blocker else session?.blocker,
                modelLabel =
                    ModelLabels.badge(
                        status?.pendingModel ?: session?.pendingModel,
                        status?.liveModel ?: session?.liveModel,
                        status?.model ?: session?.model,
                    ),
                noMemory = status?.noMemory ?: session?.noMemory ?: false,
                tokens = streamTokens ?: session?.sessionTokens ?: 0,
                agents = (status?.activityCounts ?: session?.activityCounts)?.agents ?: 0,
                tasks = (status?.activityCounts ?: session?.activityCounts)?.tasks ?: 0,
                workingDir = session?.workingDir?.takeIf { it.isNotEmpty() },
                lastError = status?.lastError,
            )
    }
}

/** Model ids and aliases as a person reads them: `claude-opus-5-5` reads "Opus 5.5", `hermes:kimi` "Hermes · Kimi", `vibe:large` "Vibe · Large". */
object ModelLabels {
    private val ENGINE_PREFIXES = mapOf("hermes:" to "Hermes", "vibe:" to "Vibe")

    /** A switch on its way wins, then the model the process reports, then the alias it was started with. */
    fun badge(
        pending: String?,
        live: String?,
        alias: String?,
    ): String? {
        pending?.takeIf { it.isNotEmpty() }?.let { return label(it) }
        alias?.takeIf(::isOtherEngine)?.let { return label(it) }
        live?.takeIf { it.isNotEmpty() }?.let { return label(it) }
        return alias?.takeIf { it.isNotEmpty() }?.let(::label)
    }

    fun label(id: String): String {
        ENGINE_PREFIXES.forEach { (prefix, engine) ->
            if (id.startsWith(prefix)) {
                return "$engine · " + id.removePrefix(prefix).replaceFirstChar { it.titlecase(Locale.ROOT) }
            }
        }
        val parts = id.removePrefix("claude-").split('-').filter { it.isNotEmpty() }
        val name = parts.takeWhile { part -> part.any { !it.isDigit() } }
        val version = parts.drop(name.size).takeWhile { part -> part.all { it.isDigit() } && part.length <= 2 }
        if (name.isEmpty()) return id
        val words = name.joinToString(" ") { word -> word.replaceFirstChar { it.titlecase(Locale.ROOT) } }
        return if (version.isEmpty()) words else "$words ${version.joinToString(".")}"
    }

    /** A route of another engine, read off its id: a session on one has no Claude Code transcript to fork. */
    fun isOtherEngine(id: String?): Boolean = id != null && ENGINE_PREFIXES.keys.any { id.startsWith(it) }
}

/** What the banner above a transcript says about a session waiting on its person; the branching of the web's blocker banner. */
sealed interface BlockerBanner {
    /** The Claude sign-in is account-wide; the session relaunches by itself afterwards. */
    data object SignInWait : BlockerBanner

    /** A workspace-trust prompt was answered on the person's behalf. */
    data class AutoConfirmed(
        val text: String,
    ) : BlockerBanner

    /** The pane is alive and cannot be reached; only a restart repairs it. */
    data class Unreachable(
        val paneText: String,
    ) : BlockerBanner

    /** A prompt only the person can answer; no options means only the terminal can. [error] when the session needs attention rather than an answer. */
    data class Question(
        val text: String,
        val options: List<BlockerOption>,
        val error: Boolean,
    ) : BlockerBanner

    /** Something waits that the API cannot express. */
    data class TerminalOnly(
        val message: String,
    ) : BlockerBanner

    companion object {
        const val UNEXPECTED = "Something unexpected is waiting — open the terminal to see what Claude needs."
        const val ATTENTION = "Something needs you — open the terminal to handle it."

        fun of(
            state: SessionState?,
            blocker: Blocker?,
        ): BlockerBanner? {
            if (state != SessionState.Blocked && state != SessionState.Attention) return null
            blocker ?: return if (state == SessionState.Attention) TerminalOnly(ATTENTION) else null
            return when (blocker.kind) {
                BlockerKind.LoginRequired -> SignInWait
                BlockerKind.TrustPromptConfirmed -> AutoConfirmed(blocker.question)
                BlockerKind.NotRegistered -> Unreachable(blocker.question)
                BlockerKind.Unknown -> TerminalOnly(UNEXPECTED)
                else -> Question(blocker.question, blocker.options, error = state != SessionState.Blocked)
            }
        }
    }
}

/** The line above the transcript of a conversation that moved to another machine. */
object MovedMarker {
    fun text(
        session: Session,
        zone: ZoneId = ZoneId.systemDefault(),
    ): String? {
        session.transferredToSessionId ?: return null
        val at =
            session.transferredAt?.let {
                try {
                    OffsetDateTime.parse(it).atZoneSameInstant(zone)
                } catch (_: DateTimeParseException) {
                    null
                }
            }
        val machine = "another machine"
        return if (at == null) {
            "This conversation moved to $machine."
        } else {
            "This conversation moved to $machine on ${at.format(
                DateTimeFormatter.ofPattern("MMM d, HH:mm", Locale.ENGLISH),
            )}."
        }
    }
}

/** The "From this message" dialog's rules and words, shared with the web and the iPhone. */
object MessageFork {
    /**
     * Whether a session's messages offer clone and reset: a conversation run by Claude Code with a
     * conversation of its own. A no-memory session would leave a copy its deletion does not reach, a
     * moved one lives elsewhere now, and another engine's transcript is not Claude Code's.
     */
    fun isOffered(session: Session?): Boolean {
        session ?: return false
        if (session.kind != null && session.kind != SessionKind.Conversation) return false
        if (session.claudeSessionId == null || session.noMemory || session.transferredToSessionId != null) return false
        return !ModelLabels.isOtherEngine(session.model)
    }

    const val TITLE = "From this message"
    const val CLONE_TITLE = "Clone from here"
    const val CLONE_TEXT =
        "A new session with this conversation up to and including this message. This session stays as it is."
    const val RESET_TITLE = "Reset to here"

    fun resetText(running: Boolean): String =
        "This session continues from this message. Everything after it is removed from the conversation and " +
            "from this session’s history, and cannot be brought back. " +
            "Files and other changes it made stay as they are. " +
            "Open decisions asked after it are withdrawn." +
            (if (running) " The session is running: it is stopped first, and a turn in progress is cut off." else "")

    fun doneText(
        answer: ForkResponse,
        action: ForkAction,
    ): String {
        val removed = "${answer.removed} later message${if (answer.removed == 1) "" else "s"} removed"
        val error = answer.launchError
        return when (action) {
            ForkAction.Clone ->
                if (error ==
                    null
                ) {
                    "Cloned: the new session is open."
                } else {
                    "Cloned, but the new session did not start: $error. Resume it to start it."
                }
            ForkAction.Reset ->
                if (error ==
                    null
                ) {
                    "Reset to that message: $removed."
                } else {
                    "Reset ($removed), but the session did not start: $error. Resume it to start it."
                }
        }
    }
}

/** The words of the feedback sheet. */
object FeedbackWords {
    const val TITLE = "Feedback"
    const val PLACEHOLDER = "What did you like, or not like?"
    const val SENT = "Feedback on its way — thank you"
    const val WHERE_OWNER =
        "Anything you liked or did not like, about this session or PAI. A small model sends it where it helps: " +
            "your memory, or the weekly system review that makes PAI work better."
    const val WHERE_GUEST =
        "Anything you liked or did not like, about this session or PAI. A small model sends it where it helps: " +
            "your own memory, the guest issues the admin works through so it gets fixed, " +
            "or, when it is about how well " +
            "PAI works in general, the agent that improves PAI across all accounts."

    fun explanation(isGuest: Boolean): String = if (isGuest) WHERE_GUEST else WHERE_OWNER
}

/** The words a session's state is read as beside its dot. */
object StateWords {
    fun of(state: DisplayState?): String? =
        when (state) {
            DisplayState.Starting -> "Starting"
            DisplayState.Working -> "Working"
            DisplayState.Done -> "Done"
            DisplayState.Blocked -> "Waiting for you"
            DisplayState.Error -> "Error"
            DisplayState.Closed -> "Closed"
            else -> null
        }
}
