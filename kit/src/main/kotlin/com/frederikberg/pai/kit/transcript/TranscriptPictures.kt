package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.ImageText

/** One picture where the transcript draws it: a path in the rows of one message ([messageId] null for a send not yet in the transcript). */
data class TranscriptPicture(
    val messageId: Long?,
    val path: String,
)

/**
 * The pictures the transcript's rows draw, in the order a reader meets them: what the file viewer pages through. A path shown by
 * several messages is a picture in each, so the viewer opens on the one tapped and its neighbours are the pictures beside it.
 */
object TranscriptPictures {
    fun of(rows: List<TranscriptRow>): List<TranscriptPicture> {
        val pictures = LinkedHashSet<TranscriptPicture>()
        for (row in rows) {
            val paths =
                when (row) {
                    is TranscriptRow.Bubble -> row.attachments.filter { it.isImage }.map { it.path }
                    is TranscriptRow.Prose -> row.segments.filterIsInstance<ReplySegment.Picture>().map { it.path }
                    else -> emptyList()
                }
            val messageId = TranscriptRow.messageIdOf(row.key)
            paths.forEach { pictures += TranscriptPicture(messageId, it) }
        }
        return pictures.toList()
    }

    /** What became of the picture [path] drawn by the rows of message [messageId] when it was to go as text; null when it was not. */
    fun readingOf(
        rows: List<TranscriptRow>,
        messageId: Long?,
        path: String,
    ): ImageText? =
        rows
            .asSequence()
            .filterIsInstance<TranscriptRow.Bubble>()
            .filter { TranscriptRow.messageIdOf(it.key) == messageId }
            .flatMap { it.attachments.asSequence() }
            .firstOrNull { it.path == path }
            ?.reading

    /**
     * Per path, the id of the latest message showing it: the version of the file every picture of that path is cached under. A
     * file an agent rebuilt and offered again under the same path is a new message, so every picture of the path fetches the new
     * bytes once instead of drawing the copy already decoded — the machine keeps only the current file, so the earlier message's
     * picture shows it too.
     */
    fun versions(pictures: List<TranscriptPicture>): Map<String, Long> {
        val versions = HashMap<String, Long>()
        for (picture in pictures) {
            val id = picture.messageId ?: continue
            if (id > (versions[picture.path] ?: Long.MIN_VALUE)) versions[picture.path] = id
        }
        return versions
    }

    /** Where the viewer opens for [path] tapped in message [messageId]: that picture, else the path's first picture, else -1. */
    fun indexOf(
        pictures: List<TranscriptPicture>,
        messageId: Long?,
        path: String,
    ): Int =
        pictures.indexOf(TranscriptPicture(messageId, path)).takeIf { it >= 0 }
            ?: pictures.indexOfFirst { it.path == path }
}
