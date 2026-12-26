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

/** The open items of one source on the list: a report's items together, a session's free items together, the slot's together. */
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

    /** The group head's title, null for the slot and for a session without a name (the screen words those). */
    val title: String?
        get() =
            when (kind) {
                is Kind.Report -> kind.report.title
                Kind.Session -> owner.taskName ?: owner.sessionTitle
                Kind.Slot -> null
            }

    companion object {
        /**
         * [items] grouped by where they come from: groups with a question first, then the newest. An item closed a
         * moment ago is in [items] still and keeps its place, so its Undo stays where it was tapped.
         */
        fun of(items: List<OpenItem>): List<OpenItemGroup> =
            items
                .groupBy { item ->
                    item.report?.let { "report:${it.id}" } ?: "owner:${item.owner.sessionId ?: item.owner.kind.raw}"
                }.values
                .map(::group)
                .sortedWith(
                    compareBy<OpenItemGroup> { g -> g.items.none { it.kind == OpenItemKind.Decision } }
                        .thenByDescending { it.date ?: Instant.MIN },
                )

        private fun group(members: List<OpenItem>): OpenItemGroup {
            val first = members.first()
            val sorted =
                members.sortedWith(
                    compareBy<OpenItem> { it.kind != OpenItemKind.Decision }.thenBy { it.number ?: Int.MAX_VALUE },
                )
            val report = first.report
            return when {
                report != null ->
                    OpenItemGroup(
                        "report:${report.id}",
                        Kind.Report(report),
                        first.owner,
                        sorted,
                        parseInstant(report.createdAt),
                    )
                first.owner.kind == OpenItemOwnerKind.New ->
                    OpenItemGroup("slot", Kind.Slot, first.owner, sorted, parseInstant(first.createdAt))
                else ->
                    OpenItemGroup(
                        "session:${first.owner.sessionId.orEmpty()}",
                        Kind.Session,
                        first.owner,
                        sorted,
                        parseInstant(first.owner.lastActivityAt ?: first.createdAt),
                    )
            }
        }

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
