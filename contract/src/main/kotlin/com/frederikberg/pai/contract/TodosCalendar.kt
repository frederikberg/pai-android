package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/*
 * The calendar sync's wire (`/api/todos/calendar/...`), as the Todos OpenAPI document declares it. Times are
 * ISO text, read through `parseIsoInstant`. A request that carries a password redacts it from `toString`.
 */

/** An account's standing; an unknown value is shown as a problem with the raw text. */
@Serializable
@JvmInline
value class CalendarAccountState(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known
    val isOk: Boolean get() = raw == Ok.raw

    companion object {
        val Ok = CalendarAccountState("ok")
        val SignInRefused = CalendarAccountState("sign_in_refused")
        val Unreachable = CalendarAccountState("unreachable")
        val Refused = CalendarAccountState("refused")
        val known: Set<String> = setOf(Ok, SignInRefused, Unreachable, Refused).map { it.raw }.toSet()
    }
}

/** What a link is doing: `preview` (made, nothing written), `active`, `paused`, `held`, `broken` or `closing`. */
@Serializable
@JvmInline
value class CalendarLinkState(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Preview = CalendarLinkState("preview")
        val Active = CalendarLinkState("active")
        val Paused = CalendarLinkState("paused")
        val Held = CalendarLinkState("held")
        val Broken = CalendarLinkState("broken")
        val Closing = CalendarLinkState("closing")
        val known: Set<String> = setOf(Preview, Active, Paused, Held, Broken, Closing).map { it.raw }.toSet()
    }
}

@Serializable
data class CalendarAccount(
    val id: String,
    val label: String = "",
    @SerialName("server_url") val serverUrl: String = "",
    val username: String = "",
    val state: CalendarAccountState = CalendarAccountState.Ok,
    @SerialName("last_error") val lastError: String? = null,
    /** Every host the password is sent to, the entered one first. */
    val hosts: List<String> = emptyList(),
    @SerialName("created_at") val createdAt: String? = null,
)

/** One calendar of an account, as step 2 of connecting lists it. */
@Serializable
data class CalendarInfo(
    val url: String,
    val name: String,
    val color: String? = null,
    /** How many objects it holds; null when it could not be counted. */
    val items: Int? = null,
    @SerialName("shared_with") val sharedWith: Int = 0,
    val writable: Boolean = true,
    @SerialName("holds_events") val holdsEvents: Boolean = true,
    /** A link of the person already syncs it. */
    val linked: Boolean = false,
    /** More than the sync takes: it cannot be linked. */
    @SerialName("too_large") val tooLarge: Boolean = false,
    /** Objects in it named like this app's events of the person's todos: a floor, 0 when unknown or not offered yet. */
    @SerialName("todo_events") val todoEvents: Int = 0,
)

@Serializable
data class CalendarsAnswer(
    val calendars: List<CalendarInfo> = emptyList(),
)

/** `POST /calendar/accounts`. The password is never part of an answer; here it only leaves. */
@Serializable
data class CalendarAccountCreate(
    val url: String,
    val username: String,
    val password: String,
    val label: String? = null,
) {
    override fun toString() = "CalendarAccountCreate(url=$url, username=$username, password=<hidden>)"
}

/** `PATCH /calendar/accounts/{id}`: a new password. */
@Serializable
data class CalendarAccountUpdate(
    val password: String? = null,
    val label: String? = null,
) {
    override fun toString() = "CalendarAccountUpdate(password=<hidden>)"
}

@Serializable
data class CalendarCreate(
    val name: String,
)

/** What a link does; sent with only the fields that change. */
@Serializable
data class CalendarLinkOptionsRequest(
    @SerialName("keep_done") val keepDone: Boolean? = null,
    @SerialName("on_deleted") val onDeleted: String? = null,
    @SerialName("import_new") val importNew: Boolean? = null,
)

@Serializable
data class CalendarLinkOptions(
    @SerialName("keep_done") val keepDone: Boolean = true,
    /** `unschedule` takes the day off the todo; `delete` deletes it. */
    @SerialName("on_deleted") val onDeleted: String = "unschedule",
    @SerialName("import_new") val importNew: Boolean = true,
)

/** `POST /calendar/links`: a link in `preview`; nothing is written to either side until start. */
@Serializable
data class CalendarLinkCreate(
    @SerialName("account_id") val accountId: String,
    @SerialName("calendar_url") val calendarUrl: String,
    val list: String,
    val tag: String? = null,
    val options: CalendarLinkOptionsRequest? = null,
)

/** `PATCH /calendar/links/{id}`: pause (`true`) or resume (`false`), or options. */
@Serializable
data class CalendarLinkUpdate(
    val options: CalendarLinkOptionsRequest? = null,
    val paused: Boolean? = null,
)

/** A pair the sync leaves alone until what holds it is gone. */
@Serializable
data class CalendarHeldPair(
    val uid: String,
    @SerialName("todo_id") val todoId: String? = null,
    @SerialName("todo_number") val todoNumber: Int? = null,
    val title: String = "",
    val reason: String = "",
    /** What lifts it, in one sentence. */
    val lift: String = "",
    val since: String? = null,
)

@Serializable
data class CalendarLeftAloneItem(
    val uid: String,
    val title: String = "",
    val day: String? = null,
    /** Whether "Make a todo" can turn this event into one; offered only where true. */
    val importable: Boolean = false,
)

/** Events the sync leaves alone, by reason; [items] holds the first ones. */
@Serializable
data class CalendarLeftAloneGroup(
    val reason: String,
    val count: Int = 0,
    val items: List<CalendarLeftAloneItem> = emptyList(),
)

@Serializable
data class CalendarLinkCounts(
    val synced: Int = 0,
    val held: Int = 0,
    @SerialName("left_alone") val leftAlone: Int = 0,
    val frozen: Int = 0,
    /** Writes the calendar still has to take. */
    val waiting: Int = 0,
)

/** Why a link stopped; for a guard also the pass it stopped, which Apply or Keep my todos settles. */
@Serializable
data class CalendarHold(
    val reason: String,
    val message: String = "",
    val since: String? = null,
    val preview: CalendarPreview? = null,
)

@Serializable
data class CalendarLink(
    val id: String,
    @SerialName("account_id") val accountId: String,
    @SerialName("calendar_url") val calendarUrl: String = "",
    @SerialName("calendar_name") val calendarName: String = "",
    @SerialName("list_id") val listId: String = "",
    val tag: String? = null,
    val options: CalendarLinkOptions = CalendarLinkOptions(),
    val state: CalendarLinkState = CalendarLinkState.Active,
    val hold: CalendarHold? = null,
    /** Why a `broken` link runs no pass. */
    val broken: String? = null,
    val counts: CalendarLinkCounts = CalendarLinkCounts(),
    @SerialName("held_pairs") val heldPairs: List<CalendarHeldPair> = emptyList(),
    @SerialName("left_alone") val leftAlone: List<CalendarLeftAloneGroup> = emptyList(),
    /** Events a disconnect with `events=remove` still has to delete. */
    @SerialName("closing_left") val closingLeft: Int? = null,
    @SerialName("session_id") val sessionId: String = "",
    @SerialName("last_pass_at") val lastPassAt: String? = null,
    @SerialName("last_ok_at") val lastOkAt: String? = null,
    @SerialName("last_error") val lastError: String? = null,
    /** Since when a link that should be running has finished no sync; null while it runs or is not meant to. */
    @SerialName("stalled_since") val stalledSince: String? = null,
    @SerialName("created_at") val createdAt: String? = null,
)

@Serializable
data class CalendarLimits(
    val accounts: Int = 0,
    val links: Int = 0,
    @SerialName("calendar_items") val calendarItems: Int = 0,
)

/** `GET /calendar`: everything the Calendar section draws. */
@Serializable
data class CalendarOverview(
    val accounts: List<CalendarAccount> = emptyList(),
    val links: List<CalendarLink> = emptyList(),
    val limits: CalendarLimits = CalendarLimits(),
    /** Hosts the instance's owner allowed, offered in step 1 as suggestions. */
    @SerialName("suggested_hosts") val suggestedHosts: List<String> = emptyList(),
    /** The person's zone: times are read and written in it. */
    val timezone: String = "",
)

/** One thing a pass would do to a todo. [kind] is `import`, `move`, `rename`, `unschedule`, `skip`, `delete` or `day_back`. */
@Serializable
data class CalendarEffect(
    val kind: String,
    @SerialName("todo_id") val todoId: String,
    @SerialName("todo_number") val todoNumber: Int? = null,
    val title: String = "",
    val text: String = "",
)

@Serializable
data class CalendarOtherConnection(
    val count: Int = 0,
    val newest: String? = null,
)

/** What a pass would do, nothing written. [id] stands for its effects on todos; start and resolve name it. */
@Serializable
data class CalendarPreview(
    val id: String,
    @SerialName("link_id") val linkId: String = "",
    val creates: Int = 0,
    val updates: Int = 0,
    val removes: Int = 0,
    /** Events already there that belong to a todo; Todos' values win. */
    val paired: Int = 0,
    val effects: List<CalendarEffect> = emptyList(),
    @SerialName("effects_total") val effectsTotal: Int = 0,
    /** Events already there that would become todos with `existing: from_today`. */
    val importable: Int = 0,
    @SerialName("left_alone") val leftAlone: List<CalendarLeftAloneGroup> = emptyList(),
    @SerialName("other_connection") val otherConnection: CalendarOtherConnection? = null,
    val timezone: String = "",
    @SerialName("zone_warning") val zoneWarning: String? = null,
    @SerialName("shared_with") val sharedWith: Int = 0,
    /** Over a guard's limit: what start or resolve would stop on. */
    val guard: String? = null,
)

/** `POST /calendar/links/{id}/preview` body: preview what resolving these events would do, so its id is the one resolve accepts. */
@Serializable
data class CalendarPreviewRequest(
    val pairs: List<String>? = null,
)

/** `POST /calendar/links/{id}/start`. */
@Serializable
data class CalendarStartRequest(
    @SerialName("preview_id") val previewId: String,
    /** `leave` or `from_today`. */
    val existing: String,
    @SerialName("beside_other") val besideOther: Boolean,
)

/** `POST /calendar/links/{id}/resolve`: [action] is `apply` or `keep_todos`. */
@Serializable
data class CalendarResolveRequest(
    @SerialName("preview_id") val previewId: String,
    val action: String,
    val pairs: List<String>? = null,
)

/** A pass ran (`ran`), one was running and another is owed (`busy`), or it failed (`failed`). */
@Serializable
data class CalendarSyncAnswer(
    val status: String,
    val link: CalendarLink,
)

@Serializable
data class CalendarActivityLine(
    val id: String,
    val at: String? = null,
    val kind: String = "",
    @SerialName("todo_number") val todoNumber: Int? = null,
    val text: String = "",
    /** The change Undo on this line takes back; null for a calendar-only line. */
    @SerialName("change_id") val changeId: String? = null,
    /** The log's seq before that change: "Undo since" this line starts here. */
    @SerialName("seq_before") val seqBefore: Long? = null,
    /** The line's change was taken back already, by its own Undo or by "Undo since": no live Undo. */
    val undone: Boolean = false,
)

@Serializable
data class CalendarActivityAnswer(
    val lines: List<CalendarActivityLine> = emptyList(),
)

/** `POST /calendar/links/{id}/undo`: every change of the link after [sinceSeq], as one change; a dry run counts. */
@Serializable
data class CalendarUndoRequest(
    @SerialName("since_seq") val sinceSeq: Long,
    @SerialName("dry_run") val dryRun: Boolean,
    @SerialName("change_id") val changeId: String? = null,
)

@Serializable
data class CalendarUndoAnswer(
    /** Changes the undo takes back. */
    val changes: Int = 0,
    /** Todos those changes touched. */
    val todos: Int = 0,
    /** Todos the calendar created that the undo removes. */
    @SerialName("removes_todos") val removesTodos: Int = 0,
)

/** `DELETE /calendar/links/{id}`: a dry run counts the events a removal would delete. */
@Serializable
data class CalendarDisconnectAnswer(
    val removed: Boolean = false,
    val events: Int = 0,
    val link: CalendarLink? = null,
)
