package com.frederikberg.pai.kit.openitems

import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemKind
import com.frederikberg.pai.contract.OpenItemOwner
import com.frederikberg.pai.contract.OpenItemOwnerKind
import com.frederikberg.pai.contract.OpenItemReport
import com.frederikberg.pai.contract.OpenItemState
import java.time.Instant
import java.time.format.DateTimeParseException

// What the open-items surfaces (the card, the pin, the Open items list, the reply) derive from the
// items. Pure, so every surface says the same thing.

/** The draft key the slot's lines go to: the session the New Session screen composes. */
const val SLOT_DRAFT_KEY = "new"

/** The draft Add to message writes into: the session's own, or the New Session screen's for the slot; null for nobody. */
val OpenItemOwner.draftKey: String?
    get() =
        when (kind) {
            OpenItemOwnerKind.Session -> sessionId
            OpenItemOwnerKind.New -> SLOT_DRAFT_KEY
            else -> null
        }

/** Whether a composer is there to take the lines: a session that is not closed, or the slot. */
val OpenItemOwner.hasLiveComposer: Boolean
    get() = draftKey != null && (kind == OpenItemOwnerKind.New || !isClosed)

val OpenItem.isOpen: Boolean get() = state == OpenItemState.Open

/** Whether [option] is the recommendation, ignoring case and surrounding space. */
fun OpenItem.isRecommended(option: String): Boolean {
    val wanted = recommendation.trim().lowercase()
    return wanted.isNotEmpty() && option.trim().lowercase() == wanted
}

/**
 * Whether the pick says [option], ignoring case and surrounding space: a report page sends a
 * suggestion's answer as it wrote it ("do it"), the item offers "Do it".
 */
fun OpenItem.isPicked(option: String): Boolean =
    pick?.let { it.trim().lowercase() == option.trim().lowercase() } == true

/** The pick when it is the reader's own words, null when it is none or one of the options. */
val OpenItem.ownWords: String? get() = pick?.takeIf { options.none(::isPicked) }

/** Where an item's pick stands against the lines already written into the owner's message. */
sealed interface OpenItemDraftState {
    /** No pick, or a pick no line carries. */
    data object None : OpenItemDraftState

    /** The message holds the item's line, and it says the pick. */
    data object InMessage : OpenItemDraftState

    /** The message holds a line for the item that says something else than the pick now does. */
    data class Changed(
        val line: String,
    ) : OpenItemDraftState

    companion object {
        /** [lineOf] is the line the message holds for an item, null when it holds none. */
        fun of(
            item: OpenItem,
            lineOf: (OpenItem) -> String?,
        ): OpenItemDraftState {
            val line = lineOf(item)
            return when {
                !item.isOpen || line == null -> None
                item.pick?.let(AnswerLines::oneLine) != line -> Changed(line)
                else -> InMessage
            }
        }
    }
}

/** The one button that writes picks into a composer: its phase decides its words and whether it acts. */
sealed interface AddToMessage {
    /** Nothing is picked, or no composer is live to write into. */
    data object Disabled : AddToMessage

    /** This many picked items have no line yet. */
    data class Add(
        val count: Int,
    ) : AddToMessage

    /** A pick changed after its line was written: the line is rewritten where it stands. */
    data object Update : AddToMessage

    /** Every pick is in the message as it stands. */
    data object InMessage : AddToMessage

    val isEnabled: Boolean get() = this is Add || this == Update

    companion object {
        /** The items of one scope (a report, a session's pin) whose pick Add to message would write. */
        fun picked(items: List<OpenItem>): List<OpenItem> =
            items.filter {
                it.isOpen &&
                    it.label != null &&
                    it.pick
                        ?.let(AnswerLines::oneLine)
                        .orEmpty()
                        .isNotEmpty()
            }

        fun of(
            items: List<OpenItem>,
            lineOf: (OpenItem) -> String?,
            canWrite: Boolean,
        ): AddToMessage {
            val picked = picked(items)
            if (!canWrite || picked.isEmpty()) return Disabled
            val states = picked.map { OpenItemDraftState.of(it, lineOf) }
            val missing = states.count { it == OpenItemDraftState.None }
            return when {
                missing > 0 -> Add(missing)
                states.any { it != OpenItemDraftState.InMessage } -> Update
                else -> InMessage
            }
        }

        /**
         * [draft] with every pick of [items] as its line: a line that stands is rewritten where it stands (a
         * hand edit is overwritten), a new one goes at the end, text typed between lines stays.
         */
        fun apply(
            items: List<OpenItem>,
            draft: String,
        ): String =
            picked(items).fold(draft) { text, item ->
                item.label?.let { AnswerLines.setting(it, item.pick, text) } ?: text
            }
    }
}

/** The counts the folded pin and the list show. */
data class OpenItemSummary(
    val decisions: Int,
    val suggestions: Int,
    val picked: Int,
    val blocking: Int,
) {
    val open: Int get() = decisions + suggestions

    companion object {
        fun of(items: List<OpenItem>): OpenItemSummary {
            val open = items.filter { it.isOpen }
            return OpenItemSummary(
                decisions = open.count { it.kind == OpenItemKind.Decision },
                suggestions = open.count { it.kind == OpenItemKind.Act },
                picked = open.count { it.pick != null },
                blocking = open.count { it.blocks },
            )
        }
    }
}

/** The filter row of an open pin. */
enum class OpenItemPinFilter {
    All,
    Decisions,
    Suggestions,
    Picked,
    ;

    fun matches(item: OpenItem): Boolean =
        when (this) {
            All -> true
            Decisions -> item.kind == OpenItemKind.Decision
            Suggestions -> item.kind == OpenItemKind.Act
            Picked -> item.pick != null
        }

    companion object {
        /** The filter row shows above this many items. */
        const val ROW_THRESHOLD = 10
    }
}

/** One row of an open pin: a report's sub-head or an item. */
sealed interface OpenItemPinRow {
    val key: String

    data class ReportHead(
        val report: OpenItemReport,
    ) : OpenItemPinRow {
        override val key: String get() = "report:${report.id}"
    }

    data class Item(
        val item: OpenItem,
    ) : OpenItemPinRow {
        override val key: String get() = item.id
    }

    companion object {
        /**
         * Free items first, then one sub-head per report with its items, each in the order given.
         * [keeping] is an item that stays while closed here, so its Undo stays where it was tapped.
         */
        fun rows(
            items: List<OpenItem>,
            filter: OpenItemPinFilter = OpenItemPinFilter.All,
            keeping: String? = null,
        ): List<OpenItemPinRow> {
            val shown = items.filter { (it.isOpen || it.id == keeping) && filter.matches(it) }
            val rows = shown.filter { it.report == null }.map<OpenItem, OpenItemPinRow> { Item(it) }.toMutableList()
            val byReport = LinkedHashMap<String, MutableList<OpenItem>>()
            val reports = HashMap<String, OpenItemReport>()
            for (item in shown) {
                val report = item.report ?: continue
                byReport.getOrPut(report.id) { mutableListOf() } += item
                reports[report.id] = report
            }
            for ((id, members) in byReport) {
                rows += ReportHead(reports.getValue(id))
                rows += members.map { Item(it) }
            }
            return rows
        }
    }
}

/** The open items of one owner group on the list: a report's items together, a session's free items together, the slot's together. */
data class OpenItemGroup(
    val key: String,
    val kind: Kind,
    val owner: OpenItemOwner,
    val items: List<OpenItem>,
    /** The report's date, or the session's last activity. */
    val date: Instant?,
) {
    sealed interface Kind {
        data class Report(
            val report: OpenItemReport,
        ) : Kind

        data object Session : Kind

        data object Slot : Kind
    }

    val reportId: String? get() = (kind as? Kind.Report)?.report?.id
    val blocks: Boolean get() = items.any { it.blocks }

    /** The group head's title, null for the slot (the screen names it). */
    val title: String?
        get() =
            when (kind) {
                is Kind.Report -> kind.report.title
                Kind.Session -> owner.taskName ?: owner.sessionTitle
                Kind.Slot -> null
            }
}

/** "Needs you" (decisions) and "You could" (suggestions), each a list of groups, newest first. */
data class OpenItemSections(
    val needsYou: List<OpenItemGroup>,
    val youCould: List<OpenItemGroup>,
) {
    val isEmpty: Boolean get() = needsYou.isEmpty() && youCould.isEmpty()

    companion object {
        fun of(items: List<OpenItem>): OpenItemSections {
            val open = items.filter { it.isOpen }
            return OpenItemSections(
                groups(open.filter { it.kind == OpenItemKind.Decision }),
                groups(open.filter { it.kind == OpenItemKind.Act }),
            )
        }

        private fun groups(items: List<OpenItem>): List<OpenItemGroup> =
            items
                .groupBy { item ->
                    item.report?.let { "report:${it.id}" } ?: "owner:${item.owner.sessionId ?: item.owner.kind.raw}"
                }.values
                .map { members ->
                    val first = members.first()
                    val sorted = members.sortedBy { it.number ?: Int.MAX_VALUE }
                    val report = first.report
                    when {
                        report != null ->
                            OpenItemGroup(
                                "report:${report.id}",
                                OpenItemGroup.Kind.Report(report),
                                first.owner,
                                sorted,
                                parseInstant(report.createdAt),
                            )
                        first.owner.kind == OpenItemOwnerKind.New ->
                            OpenItemGroup(
                                "slot",
                                OpenItemGroup.Kind.Slot,
                                first.owner,
                                sorted,
                                parseInstant(first.createdAt),
                            )
                        else ->
                            OpenItemGroup(
                                "session:${first.owner.sessionId.orEmpty()}",
                                OpenItemGroup.Kind.Session,
                                first.owner,
                                sorted,
                                parseInstant(first.owner.lastActivityAt ?: first.createdAt),
                            )
                    }
                }.sortedByDescending { it.date ?: Instant.MIN }

        private fun parseInstant(text: String?): Instant? =
            try {
                text?.takeIf { it.isNotEmpty() }?.let {
                    java.time.OffsetDateTime
                        .parse(it)
                        .toInstant()
                }
            } catch (_: DateTimeParseException) {
                null
            }
    }
}

/** The words of the open item card, so every surface says the same thing. */
object ItemWords {
    /** `DECISION · D7` or `SUGGESTION · S7`. */
    fun head(item: OpenItem): String {
        val kind = if (item.kind == OpenItemKind.Act) "SUGGESTION" else "DECISION"
        return item.label?.let { "$kind · $it" } ?: kind
    }

    /** One button of the answer grid. */
    sealed interface Answer {
        data class Option(
            val text: String,
        ) : Answer

        data object OwnWords : Answer

        data object Todo : Answer

        data object Dismiss : Answer

        data object Transfer : Answer
    }

    /** The answers in order: each option, Other…, Todo, Dismiss, and Transfer where the card offers it for a free item. */
    fun answers(
        item: OpenItem,
        offersTransfer: Boolean = false,
    ): List<Answer> =
        item.options.map(Answer::Option) +
            listOf(Answer.OwnWords, Answer.Todo, Answer.Dismiss) +
            listOfNotNull(Answer.Transfer.takeIf { offersTransfer && TransferCandidates.canMove(item) })

    /** The text a recommended decision option carries after it. */
    fun optionLabel(
        item: OpenItem,
        option: String,
        recommendedSuffix: String,
    ): String =
        if (item.kind == OpenItemKind.Decision &&
            item.isRecommended(option)
        ) {
            "$option $recommendedSuffix"
        } else {
            option
        }

    /** How a closed item ended, in a few words: "answered: yes", "moved to … as D3". */
    fun closedPhrase(item: OpenItem): String =
        when (item.state) {
            OpenItemState.Answered -> item.answer?.let { "answered: $it" } ?: "answered"
            OpenItemState.Dismissed -> "dismissed"
            OpenItemState.Todo -> "made a todo"
            OpenItemState.Withdrawn -> "withdrawn"
            OpenItemState.Expired -> "expired"
            OpenItemState.Moved -> {
                val target = item.movedTo?.sessionTitle ?: "another owner"
                val number = item.movedTo?.number
                if (number ==
                    null
                ) {
                    "moved to $target"
                } else {
                    "moved to $target as ${if (item.kind == OpenItemKind.Act) "S" else "D"}$number"
                }
            }
            else -> "open"
        }

    /** A closed item's line: label, title, how it ended. */
    fun closedLine(item: OpenItem): String {
        val label = item.label ?: if (item.kind == OpenItemKind.Act) "Suggestion" else "Decision"
        return "$label ${item.title} — ${closedPhrase(item)}"
    }
}

/**
 * One session's listing with each item the open list holds for it in its place (its pick, or its
 * close a moment before the next read), and the session's open items the listing does not have yet at
 * the end. An item the open list shows under another owner was moved away; the listing keeps it until
 * the next read brings its `moved` line.
 */
fun mergedSessionItems(
    listed: List<OpenItem>,
    live: List<OpenItem>,
    sessionId: String,
): List<OpenItem> {
    val ours = live.filter { it.owner.sessionId == sessionId }.associateBy { it.id }
    val seen = listed.map { it.id }.toSet()
    return listed.map { ours[it.id] ?: it } + ours.values.filter { it.id !in seen }
}
