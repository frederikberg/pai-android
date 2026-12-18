package com.frederikberg.pai.kit.drafts

import com.frederikberg.pai.contract.DraftAttachment
import com.frederikberg.pai.contract.DraftAttachmentState
import com.frederikberg.pai.contract.ImageTextState
import com.frederikberg.pai.contract.ReadAs
import com.frederikberg.pai.contract.TextState

/** What a composer chip says about a picture that goes to the model as the text read from it. */
enum class ReadingMark {
    /** The text is read and goes instead of the picture. */
    Text,

    /** The reading is under way. */
    Reading,

    /** The picture shows no text, so it goes as a picture. */
    NoText,

    /** No reading came back, so the picture goes as a picture. */
    NotRead,
    ;

    /** The picture goes as a picture after all, which the chip says in a line of its own. */
    val goesAsPicture: Boolean get() = this == NoText || this == NotRead
}

/** The rules the composer and the transcript share for pictures sent as text. */
object PictureReading {
    private val READABLE = setOf("jpg", "jpeg", "png", "gif", "webp")

    /** The pictures OCR reads; decided from the name alone, like every other file kind here. */
    fun isReadable(filename: String): Boolean = filename.substringAfterLast('.', "").lowercase() in READABLE

    /** The mark for a draft attachment, or null for one that goes as the file it is. */
    fun markOf(row: DraftAttachment?): ReadingMark? {
        if (row == null || row.readAs != ReadAs.Text.raw) return null
        return when (row.textState) {
            TextState.Ready.raw -> ReadingMark.Text
            TextState.Empty.raw -> ReadingMark.NoText
            TextState.Failed.raw -> ReadingMark.NotRead
            else -> ReadingMark.Reading
        }
    }

    /** Whether the file's switch can be pressed: a landed row of a picture OCR reads. */
    fun canSwitch(row: DraftAttachment?): Boolean =
        row != null &&
            (row.state == DraftAttachmentState.Stored || row.state == DraftAttachmentState.Unclaimed) &&
            isReadable(row.filename)

    /** What a sent picture says about itself, null when it was never to go as text. */
    fun sentAs(state: ImageTextState): ReadingMark =
        when (state) {
            ImageTextState.Ready -> ReadingMark.Text
            ImageTextState.Empty -> ReadingMark.NoText
            else -> ReadingMark.NotRead
        }
}
