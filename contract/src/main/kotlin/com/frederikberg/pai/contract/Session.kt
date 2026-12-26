package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/** One answer option of a [Blocker]; [key] is what answering sends back. */
@Serializable
data class BlockerOption(
    val key: String,
    val label: String,
)

/** A prompt the session is parked on, answerable by option key. */
@Serializable
data class Blocker(
    val kind: BlockerKind,
    val question: String = "",
    val options: List<BlockerOption> = emptyList(),
)

/** What a session has running: live subagents and background shells or monitors. */
@Serializable
data class ActivityCounts(
    val agents: Int = 0,
    val tasks: Int = 0,
)

/** A session waiting for the person to unlock the secrets it was refused. */
@Serializable
data class SecretPrompt(
    val at: String,
    val names: List<String> = emptyList(),
    val vault4: List<String> = emptyList(),
    val reason: String? = null,
)

/** One session as `GET /api/sessions` and the single-session routes answer. */
@Serializable
data class Session(
    val id: String,
    @SerialName("session_type") val sessionType: String,
    val model: String? = null,
    @SerialName("live_model") val liveModel: String? = null,
    @SerialName("pending_model") val pendingModel: String? = null,
    @SerialName("ultrafast_model") val ultrafastModel: String? = null,
    val thinking: String? = null,
    @SerialName("no_memory") val noMemory: Boolean = false,
    /** The session reads pictures as text (`images_as_text`), set at launch. */
    @SerialName("images_as_text") val imagesAsText: Boolean = false,
    @SerialName("closed_unexpectedly") val closedUnexpectedly: Boolean = false,
    /** When the session last closed and why; `close_reason` is a plain string, a value this app does not know is still a close. Null while open and for a close nobody recorded. */
    @SerialName("closed_at") val closedAt: String? = null,
    @SerialName("close_reason") val closeReason: String? = null,
    val status: SessionStatus,
    val state: SessionState? = null,
    val blocker: Blocker? = null,
    @SerialName("turn_state") val turnState: TurnState? = null,
    @SerialName("display_state") val displayState: DisplayState? = null,
    @SerialName("secret_grantable") val secretGrantable: Boolean = false,
    @SerialName("secret_prompt") val secretPrompt: SecretPrompt? = null,
    val title: String? = null,
    @SerialName("title_locked") val titleLocked: Boolean = false,
    @SerialName("pinned_at") val pinnedAt: String? = null,
    /** When the session was hidden from the list; null while shown, absent from an older server. */
    @SerialName("hidden_at") val hiddenAt: String? = null,
    /** The session whose agent started this one as a worker; null for every other session. */
    @SerialName("started_by_session_id") val startedBySessionId: String? = null,
    @SerialName("initial_message") val initialMessage: String? = null,
    @SerialName("session_tokens") val sessionTokens: Long = 0,
    @SerialName("activity_counts") val activityCounts: ActivityCounts? = null,
    @SerialName("claude_session_id") val claudeSessionId: String? = null,
    @SerialName("idle_timeout_minutes") val idleTimeoutMinutes: Int? = null,
    @SerialName("effective_idle_timeout_minutes") val effectiveIdleTimeoutMinutes: Int? = null,
    @SerialName("cse_id") val cseId: String? = null,
    @SerialName("transcript_path") val transcriptPath: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
    @SerialName("updated_at") val updatedAt: String? = null,
    @SerialName("last_activity_at") val lastActivityAt: String? = null,
    @SerialName("working_dir") val workingDir: String? = null,
    val agent: String? = null,
    val kind: SessionKind? = null,
    @SerialName("parent_session_id") val parentSessionId: String? = null,
    @SerialName("subagent_name") val subagentName: String? = null,
    @SerialName("subagent_type") val subagentType: String? = null,
    @SerialName("subagent_model") val subagentModel: String? = null,
    @SerialName("subagent_description") val subagentDescription: String? = null,
    @SerialName("remote_control") val remoteControl: Boolean = false,
    val discovered: Boolean = false,
    @SerialName("source_missing") val sourceMissing: Boolean = false,
    @SerialName("git_branch") val gitBranch: String? = null,
    @SerialName("claude_version") val claudeVersion: String? = null,
    @SerialName("project_id") val projectId: String? = null,
    @SerialName("phase_id") val phaseId: String? = null,
    @SerialName("project_name") val projectName: String? = null,
    @SerialName("phase_name") val phaseName: String? = null,
    @SerialName("task_id") val taskId: String? = null,
    @SerialName("read_position_message_id") val readPositionMessageId: Long? = null,
    @SerialName("read_position_offset_px") val readPositionOffsetPx: Double? = null,
    @SerialName("read_position_at_bottom") val readPositionAtBottom: Boolean? = null,
    @SerialName("read_position_saved_at") val readPositionSavedAt: String? = null,
    @SerialName("transferred_to_session_id") val transferredToSessionId: String? = null,
    @SerialName("transferred_at") val transferredAt: String? = null,
    val namespace: String? = null,
    /** Its agent is closed off from the person's other work: nothing can be moved into it. */
    @SerialName("closed_world") val closedWorld: Boolean = false,
    /** The app a session belongs to (the Trainer's sessions), null for an ordinary session. */
    val app: String? = null,
)

/**
 * What `GET /api/sessions/search` adds to a [Session] row: the row itself decodes as a [Session]
 * from the same object, this carries the ranking. A semantic hit has a tier (1 likely, 2 less
 * likely); a fuzzy hit has neither.
 */
@Serializable
data class SessionSearchRanking(
    val score: Double? = null,
    val tier: Int? = null,
)

/** The kinds a session type picker offers (`GET /api/session-types`). */
@Serializable
data class SessionType(
    val id: String,
    val name: String,
    val icon: String,
    /** The id in the shared vocabulary of the sign drawn instead of [icon]. */
    val sign: String? = null,
    @SerialName("working_dir") val workingDir: String? = null,
    /** On a guest's namespace type: others read that namespace's sessions too. */
    val shared: Boolean = false,
)

/**
 * One entry of the model picker. A Claude entry also says which model id its name means now and how
 * a person reads it (`Opus 5.6`); an older server sends neither.
 */
@Serializable
data class SessionModelInfo(
    val id: String,
    @SerialName("effort_levels") val effortLevels: List<String> = emptyList(),
    val label: String,
    val engine: SessionEngine,
    @SerialName("model_id") val modelId: String? = null,
    @SerialName("version_label") val versionLabel: String? = null,
    /** What an engine can do, as the server states it on each entry; all null from a server that sends none. */
    @SerialName("needs_claude") val needsClaude: Boolean? = null,
    @SerialName("can_compact") val canCompact: Boolean? = null,
    @SerialName("can_fork") val canFork: Boolean? = null,
    @SerialName("no_memory_ok") val noMemoryOk: Boolean? = null,
    val billing: SessionBilling? = null,
    /** The session types it may run in; null is every type. */
    @SerialName("session_types") val sessionTypes: List<String>? = null,
    /** What a session's header shows ("Opus", "Mistral Large 4", "Kimi K2.6 · INF"), composed by the server. */
    @SerialName("badge_label") val badgeLabel: String? = null,
    /** Who pays its calls (`claude_plan`, `mistral_plan`, `infomaniak`, ...), a plain string: a payer this build does not know is still one. */
    val payer: String? = null,
    /** The payer as a person reads it ("Infomaniak"). */
    @SerialName("payer_label") val payerLabel: String? = null,
    /** The short chip a picker row shows after the name ("INF"); null where the group already names the payer. */
    @SerialName("payer_tag") val payerTag: String? = null,
    /** A Public Preview model, outside Mistral's training opt-out; its [label] already ends in "(Preview)". */
    val preview: Boolean = false,
    /** What to say about a preview model, the same words on every client. */
    @SerialName("preview_note") val previewNote: String? = null,
)

/** One group of the model picker, in the order the server lists them: the header and the small words beside it. */
@Serializable
data class SessionModelGroup(
    val engine: SessionEngine,
    val label: String,
    val caption: String = "",
)

/** Why the Mistral plan's models are not on offer to the caller right now. */
@Serializable
@JvmInline
value class MistralOfferReason(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val SignedOut = MistralOfferReason("signed_out")
        val NotInstalled = MistralOfferReason("not_installed")
        val PlanUsedUp = MistralOfferReason("plan_used_up")
        val GuestShareUsedUp = MistralOfferReason("guest_share_used_up")
        val known: Set<String> = setOf(SignedOut, NotInstalled, PlanUsedUp, GuestShareUsedUp).map { it.raw }.toSet()
    }
}

/** Whether the Mistral plan's models can be started or switched to by the caller now, and when they come back where that is known. */
@Serializable
data class MistralOffer(
    val available: Boolean,
    val reason: MistralOfferReason? = null,
    val until: String? = null,
)

/**
 * What the caller's new-session screen starts on, judged by the server: [model] and [thinking] are the
 * person's start choice, [available] says whether it can start now, and [note] is the one line to show when not.
 */
@Serializable
data class SessionStart(
    val model: String? = null,
    val thinking: String? = null,
    val available: Boolean = true,
    val note: String? = null,
)

/**
 * The Mistral account the VM's Vibe is signed in to. The server sends it to the owner only, so a
 * guest's response never carries it; percentages are 0-100 and null is unknown.
 */
@Serializable
data class VibeAccount(
    @SerialName("signed_in") val signedIn: Boolean,
    val health: CredentialHealth? = null,
    val login: JsonElement? = null,
    @SerialName("last_error") val lastError: String? = null,
    @SerialName("checked_at") val checkedAt: String? = null,
    @SerialName("signed_in_once") val signedInOnce: Boolean = false,
    @SerialName("sign_in_lost") val signInLost: Boolean = false,
    @SerialName("plan_models") val planModels: List<String> = emptyList(),
    val plan: String? = null,
    @SerialName("month_pct") val monthPct: Double? = null,
    @SerialName("month_resets_at") val monthResetsAt: String? = null,
    @SerialName("week_pct") val weekPct: Double? = null,
    @SerialName("week_resets_at") val weekResetsAt: String? = null,
    val payg: Boolean? = null,
    @SerialName("reported_at") val reportedAt: String? = null,
    /** When the sign-in first worked; absent from an older agent. */
    @SerialName("signed_in_at") val signedInAt: String? = null,
)

/** A model an API session may pick. */
@Serializable
data class ApiSessionModelInfo(
    val id: String,
    val provider: String,
    /** The model's plain name ("Haiku 5.5"), empty from a server that sends none. */
    val label: String = "",
    /** One word on how it compares with the others, where there is one. */
    val hint: String? = null,
    @SerialName("effort_levels") val effortLevels: List<String> = emptyList(),
    /** Who pays a reply on it and how a person reads that; the picker groups by [payer]. */
    val payer: String? = null,
    @SerialName("payer_label") val payerLabel: String? = null,
    @SerialName("payer_tag") val payerTag: String? = null,
    /** It reads pictures itself. */
    val vision: Boolean = false,
    val preview: Boolean = false,
    @SerialName("preview_note") val previewNote: String? = null,
)

/** One ultra-fast picker group: the models one payer answers with. */
@Serializable
data class ApiSessionGroup(
    val payer: String,
    val label: String,
)

/** What an API session may pick for itself, and what it runs on when it picks nothing. */
@Serializable
data class ApiSessionCatalog(
    @SerialName("default_model") val defaultModel: String,
    @SerialName("default_thinking") val defaultThinking: String,
    val models: List<ApiSessionModelInfo> = emptyList(),
    /** The payers in display order; absent from an older server. */
    val groups: List<ApiSessionGroup> = emptyList(),
)

/** `GET /api/session-models`. */
@Serializable
data class SessionModelsResponse(
    val models: List<SessionModelInfo> = emptyList(),
    /** The picker's groups in display order; absent from an older server, which means one flat list. */
    val groups: List<SessionModelGroup> = emptyList(),
    /** Whether the Mistral plan's models are on offer to the caller; absent from an older server. */
    @SerialName("mistral_offer") val mistralOffer: MistralOffer? = null,
    /** What new sessions start on for the caller, as the server judges it; absent from an older server. */
    val start: SessionStart? = null,
    @SerialName("fast_default_model") val fastDefaultModel: String,
    @SerialName("fast_default_thinking") val fastDefaultThinking: String,
    val ultrafast: ApiSessionCatalog,
    /** The name a session with no pick starts on; absent from an older server. */
    @SerialName("default_model") val defaultModel: String? = null,
    @SerialName("vibe_account") val vibeAccount: VibeAccount? = null,
)

/** One skill Claude Code lists for an environment. */
@Serializable
data class SkillEntry(
    val name: String,
    val description: String = "",
)

/** `GET /api/skills`: what a composer's environment lists; empty, never absent. */
@Serializable
data class SkillListing(
    val skills: List<SkillEntry> = emptyList(),
    @SerialName("updated_at") val updatedAt: String? = null,
)
