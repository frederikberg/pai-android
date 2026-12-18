package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.ImageText
import com.frederikberg.pai.contract.ImageTextState

/** A file a message carries, referenced by its path on the session's machine until it is fetched. */
data class AttachmentRef(
    val path: String,
    val filename: String,
    /** Drawn as a picture where the phone can decode it; any other file is a chip. */
    val isImage: Boolean,
    /** What became of the picture when it was to go to the model as text: the text it was given, or that it went as a picture. */
    val reading: ImageText? = null,
)

/**
 * The attachment paths a message carries in its own text: the server appends the attached files after
 * a blank line, optionally behind a label. What makes a token an attachment is where it points (one
 * file inside one session directory under `.claude/attachments/`), never what it is called.
 */
object AttachmentPaths {
    private val ATTACHMENT_PATH = Regex("\\.claude/attachments/[^/\\s]+/[^/\\s]+$")
    private const val LABEL = "Attachments referenced in this message:"
    private val PICTURE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif")

    data class Parsed(
        val text: String,
        val paths: List<String>,
        /** By path: the text read from each picture a message sent as text, or the note that it went as a picture. */
        val imageTexts: Map<String, ImageText> = emptyMap(),
    )

    /** `attachments.IMAGE_TEXT_INTRO` of the server: how the line above a picture's text opens. */
    private const val IMAGE_TEXT_INTRO = "Text read by OCR from the attached image "
    private val IMAGE_TEXT =
        Regex(
            "(?:^|\n)" + IMAGE_TEXT_INTRO +
                "[^\n]*\n<image-text path=\"([^\"\n]*)\">\n([\\s\\S]*?)\n</image-text>(?=\n|$)",
        )
    private val IMAGE_NOTE =
        Regex("(?:^|\n)<image-note path=\"([^\"\n]*)\" state=\"(empty|failed)\">[^\n]*</image-note>(?=\n|$)")

    fun extract(content: String): Parsed {
        val trimmed = content.trim()
        val lastBreak = trimmed.lastIndexOf("\n\n")
        var candidate = if (lastBreak < 0) trimmed else trimmed.substring(lastBreak + 2).trim()
        if (candidate.startsWith("$LABEL\n")) candidate = candidate.removePrefix(LABEL)
        val tokens = candidate.split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty() || !tokens.all { ATTACHMENT_PATH.containsMatchIn(it) }) return Parsed(trimmed, emptyList())
        val typed = if (lastBreak < 0) "" else trimmed.substring(0, lastBreak).trim()
        return takeImageTexts(typed, tokens)
    }

    /**
     * [typed] without the blocks and notes that name one of [paths], and what each said. A block naming any other file is
     * the text it is: only the server writes one for a file the message attaches. A literal `</image-text` inside a
     * picture's text is written `<\/image-text` by the server and read back here.
     */
    private fun takeImageTexts(
        typed: String,
        paths: List<String>,
    ): Parsed {
        if (!typed.contains("<image-")) return Parsed(typed, paths)
        val attached = paths.toSet()
        val found = LinkedHashMap<String, ImageText>()
        var rest =
            IMAGE_TEXT.replace(typed) { match ->
                val (path, body) = match.destructured
                if (path !in attached) return@replace match.value
                found[path] = ImageText(ImageTextState.Ready, body.replace("<\\/image-text", "</image-text"))
                ""
            }
        rest =
            IMAGE_NOTE.replace(rest) { match ->
                val (path, state) = match.destructured
                if (path !in attached) return@replace match.value
                found[path] = ImageText(ImageTextState(state), "")
                ""
            }
        return Parsed(rest.trim(), paths, found)
    }

    fun filename(path: String): String = path.substringAfterLast('/')

    /** The types the phone draws in place; HEIC is left to its chip because older Android versions cannot decode it. */
    fun isPicture(path: String): Boolean = filename(path).substringAfterLast('.', "").lowercase() in PICTURE_EXTENSIONS

    fun ref(
        path: String,
        reading: ImageText? = null,
    ) = AttachmentRef(path, filename(path), isPicture(path), reading)
}
