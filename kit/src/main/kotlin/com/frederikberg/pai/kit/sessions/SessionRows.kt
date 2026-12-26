package com.frederikberg.pai.kit.sessions

import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionState
import com.frederikberg.pai.contract.SseStatusEvent
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.format.DateTimeParseException
import java.time.format.FormatStyle
import java.util.Locale

/** What a session's dot shows. The server computes the display state once and nothing here re-derives it. */
enum class Dot { Starting, Working, Done, Blocked, Error, Closed }

/** What a row of the list is made of, decided here so that no view decides it. */
object SessionRows {
    /** A payload without the field, or one this build predates, reads as closed: a closed session never paints green. */
    fun dot(session: Session): Dot =
        when (session.displayState) {
            DisplayState.Starting -> Dot.Starting
            DisplayState.Working -> Dot.Working
            DisplayState.Done -> Dot.Done
            DisplayState.Blocked -> Dot.Blocked
            DisplayState.Error -> Dot.Error
            else -> Dot.Closed
        }

    /** The grey dot "hide closed" leaves out. */
    fun hasGreyDot(session: Session): Boolean = dot(session) == Dot.Closed

    /** Kinds with no process of their own are never typed into. */
    fun hasNoProcess(kind: SessionKind?): Boolean =
        kind == SessionKind.Subagent || kind == SessionKind.Supervisor || kind == SessionKind.Computer

    /** PAI has a live process for it exactly when its state is anything but closed. */
    fun isDrivable(session: Session): Boolean =
        !hasNoProcess(session.kind) && session.state != null && session.state != SessionState.Closed

    /**
     * Whether a session is a row of the list at all. A subagent is opened from its conversation and a
     * supervisor from its worker; both ride the same sync and must never surface as a row.
     */
    fun isListed(session: Session): Boolean =
        session.kind != SessionKind.Subagent && session.kind != SessionKind.Supervisor

    /** The server's naming of the session, or null when it has none and the view says "New session". */
    fun ownTitle(session: Session): String? {
        session.title?.takeIf { it.isNotEmpty() }?.let { return it }
        val fallback =
            session.initialMessage?.takeIf { it.isNotEmpty() }
                ?: session.workingDir?.let(::basename)?.takeIf { it.isNotEmpty() }
        return fallback?.let { truncate(it, TITLE_FALLBACK_CHARS) }
    }

    /** The row's title: the session's own name, behind its project when it has one ("project : name"). */
    fun title(session: Session): String? {
        val own = ownTitle(session)
        val project = session.projectName?.takeIf { it.isNotEmpty() }
        return when {
            own == null -> project
            project == null -> own
            else -> "$project : $own"
        }
    }

    /**
     * What a row says about the session beside its name: how it began, where the name does not say so already. A list
     * row carries nothing of the replies.
     */
    fun preview(session: Session): String? {
        val words =
            session.initialMessage
                ?.lineSequence()
                ?.map { it.trim() }
                ?.firstOrNull { it.isNotEmpty() }
                ?: return null
        val name = ownTitle(session).orEmpty().removeSuffix("...")
        return words.takeUnless { it.startsWith(name, ignoreCase = true) && name.isNotEmpty() }
    }

    fun basename(path: String): String = path.trimEnd('/').substringAfterLast('/')

    private fun truncate(
        text: String,
        maxLength: Int,
    ) = if (text.length <= maxLength) text else text.take(maxLength) + "..."

    /** `12k`, `1.4m`; null while the session has used none. */
    fun tokens(count: Long): String? =
        when {
            count <= 0 -> null
            count >= 1_000_000 -> String.format(Locale.ROOT, "%.1fm", count / 1_000_000.0)
            count >= 1_000 -> "${Math.round(count / 1_000.0)}k"
            else -> count.toString()
        }

    /** The timestamp a row shows: the last activity, or the creation when nothing happened yet. */
    fun activityAt(session: Session): String? = session.lastActivityAt ?: session.createdAt

    /** [session] with what a `status` event of its own stream says; the event carries the fields that move, never the rest. */
    fun withStatus(
        session: Session,
        status: SseStatusEvent,
    ): Session =
        session.copy(
            state = status.state ?: session.state,
            blocker = status.blocker,
            turnState = status.turnState ?: session.turnState,
            displayState = status.displayState ?: session.displayState,
            activityCounts = status.activityCounts ?: session.activityCounts,
            secretGrantable = status.secretGrantable,
            secretPrompt = status.secretPrompt,
            liveModel = status.liveModel ?: session.liveModel,
            model = status.model ?: session.model,
            pendingModel = status.pendingModel,
            ultrafastModel = status.ultrafastModel ?: session.ultrafastModel,
            thinking = status.thinking ?: session.thinking,
            noMemory = status.noMemory,
            imagesAsText = status.imagesAsText,
            closedUnexpectedly = status.closedUnexpectedly,
            closedAt = status.closedAt ?: session.closedAt,
            closeReason = status.closeReason ?: session.closeReason,
            transferredToSessionId = status.transferredToSessionId ?: session.transferredToSessionId,
            transferredAt = status.transferredAt ?: session.transferredAt,
        )

    /** [answer] (a single-session route's row, without project or phase names) over the [held] row the list read. */
    fun answeredOver(
        held: Session?,
        answer: Session,
    ): Session =
        if (held == null) {
            answer
        } else {
            answer.copy(
                projectName = answer.projectName ?: held.projectName,
                phaseName = answer.phaseName ?: held.phaseName,
            )
        }

    /** What a close the server confirmed leaves on the row: the state the server wrote, nothing it did not. */
    fun closed(session: Session): Session =
        session.copy(
            state = SessionState.Closed,
            blocker = null,
            displayState = DisplayState.Closed,
        )

    private const val TITLE_FALLBACK_CHARS = 40
}

/** The row's time, by how far back it is: a clock time today, a weekday and time this week, a date before. */
object SessionTime {
    private const val WEEK_SECONDS = 7 * 24 * 3600L

    fun label(
        iso: String?,
        now: Instant,
        zone: ZoneId,
        locale: Locale,
    ): String? {
        val at = instantOf(iso) ?: return null
        val time = DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT).withLocale(locale).withZone(zone)
        val date = at.atZone(zone).toLocalDate()
        return when {
            date == now.atZone(zone).toLocalDate() -> time.format(at)
            now.epochSecond - at.epochSecond < WEEK_SECONDS ->
                DateTimeFormatter.ofPattern("EEE ", locale).withZone(zone).format(at) + time.format(at)
            else -> DateTimeFormatter.ofPattern("MMM d", locale).withZone(zone).format(at)
        }
    }

    internal fun instantOf(iso: String?): Instant? =
        try {
            iso?.let { OffsetDateTime.parse(it).toInstant() }
        } catch (_: DateTimeParseException) {
            null
        }
}
