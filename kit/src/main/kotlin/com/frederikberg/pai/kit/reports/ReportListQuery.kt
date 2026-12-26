package com.frederikberg.pai.kit.reports

import com.frederikberg.pai.contract.DynamicReport
import com.frederikberg.pai.contract.DynamicReportKind
import com.frederikberg.pai.contract.OpenItemOwnerKind

/** The three views of the list: not archived, unread among those, archived. */
enum class ReportListView(
    val wire: String,
) {
    Inbox("inbox"),
    Unread("unread"),
    Archive("archive"),
    ;

    companion object {
        fun of(wire: String?): ReportListView = entries.firstOrNull { it.wire == wire } ?: Inbox
    }
}

/**
 * What narrows the list: the view, the types (kinds `session` and `pai`, and PAI report families; a
 * report of any of them is shown, none shows every type) and the search text.
 */
data class ReportListQuery(
    val view: ReportListView = ReportListView.Inbox,
    val types: List<String> = emptyList(),
    val text: String = "",
) {
    /** Names which list this is: a viewport kept for one key starts at the top for another. */
    val identity: String get() = "${view.wire}|${types.joinToString(",")}|${text.trim()}"

    /** Nothing but the view narrows the list, which is when the server can mark every unread report in one call. */
    val isUnfiltered: Boolean get() = types.isEmpty() && text.isBlank()

    fun toggled(type: String): ReportListQuery = copy(types = if (type in types) types - type else types + type)
}

/** What the list keeps across launches on this device: the view and the types, never the search text. */
interface ReportListSettings {
    var view: ReportListView
    var types: List<String>
}

class InMemoryReportListSettings(
    override var view: ReportListView = ReportListView.Inbox,
    override var types: List<String> = emptyList(),
) : ReportListSettings

/** What one type of the filter is called: the two kinds by name, a family as itself. */
fun reportTypeName(type: String): String =
    when (type) {
        "session" -> "Session reports"
        "pai" -> "PAI reports"
        else -> familyName(type)
    }

/** A family's short form as a name: "wochen-rueckblick" reads "Wochen rueckblick". */
private fun familyName(family: String): String = family.replace('-', ' ').replaceFirstChar(Char::uppercase)

/** What one row of the list says besides its date. */
data class ReportRow(
    val id: String,
    /** A PAI report's family (its type when it has none), or "Session". */
    val chip: String,
    /** The session a Session report came from. */
    val source: String?,
    val title: String,
    /** The first line of the lead. */
    val lead: String?,
    /** Reading time and what waits inside: "4 min · 2 decisions · 1 suggestion". */
    val facts: String,
    val unread: Boolean,
    val archived: Boolean,
    val createdAt: String,
    /** Who owns the report now: where Transfer starts from. */
    val ownerKind: OpenItemOwnerKind,
    val ownerSessionId: String?,
) {
    companion object {
        fun of(report: DynamicReport): ReportRow {
            val isPai = report.kind == DynamicReportKind.Pai
            val waiting =
                listOfNotNull(
                    plural(report.openItems.decisions, "decision"),
                    plural(report.openItems.acts, "suggestion"),
                )
            return ReportRow(
                id = report.id,
                chip = if (isPai) (report.family ?: report.slug)?.let(::familyName) ?: "PAI" else "Session",
                source = if (isPai) null else report.sessionTitle ?: report.writerSessionTitle,
                title = report.title,
                lead =
                    report.summary
                        ?.lineSequence()
                        ?.firstOrNull { it.isNotBlank() }
                        ?.trim(),
                facts = (listOf("${report.readMinutes}\u00A0min") + waiting).joinToString(" · "),
                unread = report.unread,
                archived = report.archived,
                createdAt = report.createdAt,
                ownerKind = report.owner.kind,
                ownerSessionId = report.owner.sessionId,
            )
        }

        private fun plural(
            count: Int,
            word: String,
        ): String? =
            when {
                count <= 0 -> null
                count == 1 -> "1 $word"
                else -> "$count ${word}s"
            }
    }
}
