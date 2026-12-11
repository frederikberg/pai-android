package com.frederikberg.pai.kit.openitems

import com.frederikberg.pai.contract.OpenItem
import com.frederikberg.pai.contract.OpenItemKind

/** What one open-item place inside a reply draws, resolved from the session's items. */
sealed interface InlineItemDisplay {
    /** The marker line as the text it is: a number the session never had, or an account that sees no open items. */
    data class Marker(
        val text: String,
    ) : InlineItemDisplay

    /** The session's items are not read yet. Draws nothing and takes no room, so a marker never flashes up before its card. */
    data object Loading : InlineItemDisplay

    /** The open item card, the same one the pin and the Open items list draw. */
    data class Open(
        val item: OpenItem,
        val draftState: OpenItemDraftState,
    ) : InlineItemDisplay

    /** One line: the item's label and title and how it ended. A tap opens it as [Reopened]. */
    data class Closed(
        val item: OpenItem,
    ) : InlineItemDisplay

    /** A closed item the reader tapped open: the line, then its recommendation, context and options, read-only. */
    data class Reopened(
        val item: OpenItem,
    ) : InlineItemDisplay

    /** A decision block no card is known for yet (or none was made): its title and body as written, with no answers. */
    data class BlockText(
        val title: String,
        val body: String,
    ) : InlineItemDisplay

    companion object {
        /**
         * What [marker] draws. A decision block draws the card the server made from it, found by the
         * reply ([messageId]) and the block's place in it, else its own text; a marker line draws the
         * item of its kind and number. [listed] is the session's items in every state, null before the
         * first read; [reopened] holds the ids of the closed items the reader opened again.
         */
        fun of(
            marker: ItemMarker,
            mayDecide: Boolean,
            listed: List<OpenItem>?,
            messageId: Long?,
            lineOf: (OpenItem) -> String?,
            reopened: Set<String>,
        ): InlineItemDisplay {
            fun display(item: OpenItem): InlineItemDisplay =
                when {
                    item.isOpen -> Open(item, OpenItemDraftState.of(item, lineOf))
                    item.id in reopened -> Reopened(item)
                    else -> Closed(item)
                }

            fun numbered(
                number: Int,
                kind: OpenItemKind,
                text: String,
            ): InlineItemDisplay =
                when {
                    !mayDecide -> Marker(text)
                    listed == null -> Loading
                    else ->
                        listed.firstOrNull { it.kind == kind && it.number == number }?.let(::display)
                            ?: Marker(text)
                }

            return when (marker) {
                is ItemMarker.Decision -> numbered(marker.number, OpenItemKind.Decision, "{{D${marker.number}}}")
                is ItemMarker.Suggestion -> numbered(marker.number, OpenItemKind.Act, "{{S${marker.number}}}")
                is ItemMarker.Block -> {
                    val made =
                        if (mayDecide) {
                            listed?.firstOrNull { it.messageId == messageId && it.messagePosition == marker.position }
                        } else {
                            null
                        }
                    if (made != null) {
                        display(made)
                    } else {
                        DecisionMarkers.readBlock(marker.text).let { BlockText(it.title, it.body) }
                    }
                }
            }
        }
    }
}
