package com.frederikberg.pai.kit.openitems

/** An open item a reply embeds, by where it sits in the reply. */
sealed interface ItemMarker {
    /** A decision, by its number in the session. */
    data class Decision(
        val number: Int,
    ) : ItemMarker

    /** A suggestion, by its number in the session. */
    data class Suggestion(
        val number: Int,
    ) : ItemMarker

    /** A block written into the reply itself, by its position among the reply's blocks. */
    data class Block(
        val position: Int,
        val text: String,
    ) : ItemMarker
}

/** A reply cut where it embeds open items: markdown between them, and the items themselves. */
sealed interface ReplyPart {
    data class Text(
        val markdown: String,
    ) : ReplyPart

    data class Item(
        val marker: ItemMarker,
    ) : ReplyPart
}

/** Finds the open items a reply embeds, so the transcript can draw each in its place. */
object DecisionMarkers {
    /** [text] cut at the open items it embeds. This body reads no markers: the whole text is one part. */
    fun split(text: String): List<ReplyPart> = listOf(ReplyPart.Text(text))
}
