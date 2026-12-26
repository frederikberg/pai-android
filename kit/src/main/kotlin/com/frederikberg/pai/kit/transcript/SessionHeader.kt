package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.Blocker
import com.frederikberg.pai.contract.BlockerKind
import com.frederikberg.pai.contract.BlockerOption
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.SessionEngine
import com.frederikberg.pai.contract.SessionModelsResponse
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionState
import com.frederikberg.pai.contract.SseStatusEvent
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
    /** Messages the server holds and has not handed over yet; it goes on trying by itself. */
    val heldAtServer: Int = 0,
    /** The session is out of the list; its header says so and offers to put it back. */
    val hidden: Boolean = false,
) {
    companion object {
        fun of(
            session: Session?,
            status: SseStatusEvent?,
            streamTokens: Long?,
            catalog: SessionModelsResponse? = null,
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
                        catalog,
                    ),
                noMemory = status?.noMemory ?: session?.noMemory ?: false,
                tokens = streamTokens ?: session?.sessionTokens ?: 0,
                agents = (status?.activityCounts ?: session?.activityCounts)?.agents ?: 0,
                tasks = (status?.activityCounts ?: session?.activityCounts)?.tasks ?: 0,
                workingDir = session?.workingDir?.takeIf { it.isNotEmpty() },
                lastError = status?.lastError?.takeIf { it.isNotBlank() },
                heldAtServer = status?.queuedTexts?.size ?: 0,
                hidden = session?.hiddenAt != null,
            )
    }
}

/** Model ids and aliases as a person reads them: `claude-opus-5-5` reads "Opus 5.5", `hermes:kimi` "Hermes · Kimi", `vibe:large` "Vibe · Large". */
object ModelLabels {
    private val ENGINE_PREFIXES = mapOf("hermes:" to "Hermes", "vibe:" to "Vibe")

    /**
     * A switch on its way wins, then the model the process reports, then the alias it was started with. A model of
     * another engine reads as the server's own badge for it ("Mistral Large 4", "Kimi K2.6 · INF") where the
     * catalogue has it, else as its id made readable.
     */
    fun badge(
        pending: String?,
        live: String?,
        alias: String?,
        catalog: SessionModelsResponse? = null,
    ): String? {
        fun named(id: String) =
            catalog?.models?.firstOrNull { it.id == id && it.engine != SessionEngine.Claude }?.badgeLabel ?: label(id)
        pending?.takeIf { it.isNotEmpty() }?.let { return named(it) }
        alias?.takeIf(::isOtherEngine)?.let { return named(it) }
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

    /** Something waits that the API cannot express; [unexpected] when not even its kind is known. */
    data class TerminalOnly(
        val unexpected: Boolean,
    ) : BlockerBanner

    companion object {
        fun of(
            state: SessionState?,
            blocker: Blocker?,
        ): BlockerBanner? {
            if (state != SessionState.Blocked && state != SessionState.Attention) return null
            blocker ?: return if (state == SessionState.Attention) TerminalOnly(unexpected = false) else null
            return when (blocker.kind) {
                BlockerKind.LoginRequired -> SignInWait
                BlockerKind.TrustPromptConfirmed -> AutoConfirmed(blocker.question)
                BlockerKind.NotRegistered -> Unreachable(blocker.question)
                BlockerKind.Unknown -> TerminalOnly(unexpected = true)
                else -> Question(blocker.question, blocker.options, error = state != SessionState.Blocked)
            }
        }
    }
}

/** Which sessions offer "From this message", the same rule as on the web and the iPhone. */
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
}
