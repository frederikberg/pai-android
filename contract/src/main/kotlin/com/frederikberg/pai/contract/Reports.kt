package com.frederikberg.pai.contract

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonObject

/** `session`: a page a session published; `pai`: a report the report engine filed. */
@Serializable
@JvmInline
value class DynamicReportKind(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Session = DynamicReportKind("session")
        val Pai = DynamicReportKind("pai")
        val known: Set<String> = setOf(Session, Pai).map { it.raw }.toSet()
    }
}

/** What a report's stored body is: a finished `page`, an HTML `content` fragment or a PAI report's `markdown`. */
@Serializable
@JvmInline
value class DynamicReportFormat(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Page = DynamicReportFormat("page")
        val Content = DynamicReportFormat("content")
        val Markdown = DynamicReportFormat("markdown")
        val known: Set<String> = setOf(Page, Content, Markdown).map { it.raw }.toSet()
    }
}

/** What still waits inside a report: open decisions and open suggestions. */
@Serializable
data class ReportOpenItems(
    val decisions: Int = 0,
    val acts: Int = 0,
)

/** How many decisions a report holds and how many of them are answered. */
@Serializable
data class ReportDecisionCount(
    val answered: Int = 0,
    val total: Int = 0,
)

/** What an element an agent marked inside a report is: a decision, a suggestion (`act`) or a votable topic. */
@Serializable
@JvmInline
value class ReportItemKind(
    val raw: String,
) {
    val isKnown: Boolean get() = raw in known

    companion object {
        val Decision = ReportItemKind("decision")
        val Act = ReportItemKind("act")
        val Topic = ReportItemKind("topic")
        val known: Set<String> = setOf(Decision, Act, Topic).map { it.raw }.toSet()
    }
}

/**
 * One element an agent marked inside a report, keyed by its element's `id`. A decision and a suggestion
 * carry the open item behind them; a topic carries a thumb.
 */
@Serializable
data class ReportItem(
    val key: String,
    val kind: ReportItemKind,
    val title: String = "",
    val detail: String = "",
    /** The open item behind a decision or a suggestion; null for a topic. */
    val item: OpenItem? = null,
    val state: OpenItemState = OpenItemState.Open,
    val pick: String? = null,
    /** A decision's item as a session's decision while a session owns it; the app reads the open item instead. */
    val decision: JsonObject? = null,
    @SerialName("todo_id") val todoId: String? = null,
    /** A topic's thumb: -1, 0 or 1. */
    val vote: Int = 0,
    /** False once a republish no longer holds the item. */
    val present: Boolean = true,
    @SerialName("updated_at") val updatedAt: String = "",
)

/** What the vote route answers: `{item}`. */
@Serializable
data class ReportItemResponse(
    val item: ReportItem,
)

/**
 * One report of the Reports app as `GET /api/dynamic-reports` lists it. The detail route adds the
 * report's items and the fingerprints of the reader's last read, which the viewer reads and the list
 * does not.
 */
@Serializable
data class DynamicReport(
    val id: String,
    val title: String,
    /** The owner session's, null while the slot or nobody owns the report. */
    @SerialName("session_id") val sessionId: String? = null,
    @SerialName("session_title") val sessionTitle: String? = null,
    val owner: OpenItemOwner = OpenItemOwner(),
    /** The session that published it, which never changes; null for a report a program filed. */
    @SerialName("writer_session_id") val writerSessionId: String? = null,
    @SerialName("writer_session_title") val writerSessionTitle: String? = null,
    /** Taken out of the inbox by the reader. */
    val archived: Boolean = false,
    /** The namespace's slug; null is the owner's own. */
    val namespace: String? = null,
    /** The PAI link that opens the report in the app. */
    val url: String = "",
    /** What the reader answered in a page published before the report kit; read-only, absent for every other report. */
    val answers: JsonObject? = null,
    val decisions: ReportDecisionCount = ReportDecisionCount(),
    @SerialName("created_at") val createdAt: String = "",
    @SerialName("updated_at") val updatedAt: String = "",
    val kind: DynamicReportKind = DynamicReportKind.Session,
    val format: DynamicReportFormat = DynamicReportFormat.Content,
    /** A PAI report's type, and its family (the slug's part before the first `-`). */
    val slug: String? = null,
    val family: String? = null,
    /** The lead the list shows. */
    val summary: String? = null,
    /** Goes up when a republish changes the body; the report then reads unread again. */
    val version: Int = 1,
    val unread: Boolean = false,
    @SerialName("read_at") val readAt: String? = null,
    @SerialName("read_minutes") val readMinutes: Int = 1,
    @SerialName("open_items") val openItems: ReportOpenItems = ReportOpenItems(),
    /** The detail only: every element the agent marked, in reading order. */
    val items: List<ReportItem>? = null,
    /** The detail only: the block fingerprints of the last read when the report changed since, else null. */
    val seen: List<String>? = null,
)

/** One PAI report family of the list's facets, with its report count and unread count. */
@Serializable
data class ReportFamilyFacet(
    val family: String,
    val total: Int = 0,
    val unread: Int = 0,
)

/** The counts of the two kinds over the caller's whole list. */
@Serializable
data class ReportKindFacets(
    val session: Int = 0,
    val pai: Int = 0,
)

/** `facets` of the list: counts over the caller's whole list whatever the filters; unread counts skip archived reports. */
@Serializable
data class ReportFacets(
    val unread: Int = 0,
    val archived: Int = 0,
    val kinds: ReportKindFacets = ReportKindFacets(),
    val families: List<ReportFamilyFacet> = emptyList(),
)

/** `GET /api/dynamic-reports`: newest first, and the facets of the whole list. */
@Serializable
data class DynamicReportsResponse(
    val reports: List<DynamicReport> = emptyList(),
    val facets: ReportFacets? = null,
)

/** The answer of one report's read and write routes: `{report}`. */
@Serializable
data class DynamicReportResponse(
    val report: DynamicReport,
)
