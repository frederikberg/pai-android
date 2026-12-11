package com.frederikberg.pai.kit.terminal

/** A run of text sharing one style: the unit a view draws. */
data class TerminalRun(
    val text: String,
    val style: TerminalStyle,
)

/**
 * One row of the pane exactly as captured, trailing padding included. The pane is a fixed
 * [TerminalPaneGeometry.COLUMNS] wide that no phone fits, so the view scrolls sideways and needs
 * every column's real content.
 */
data class TerminalLine(
    val runs: List<TerminalRun>,
) {
    /** The text without styling, for tests and for finding the last row that holds anything. */
    val text: String get() = runs.joinToString("") { it.text }
}

/** A parsed capture. */
data class TerminalScreen(
    val lines: List<TerminalLine>,
) {
    /** Index of the last row with a visible character, or -1 for an empty or blank capture. */
    val lastContentLine: Int get() = lines.indexOfLast { it.text.isNotBlank() }

    companion object {
        /** Before any frame arrived. A received empty capture is one blank line, not none. */
        val Empty = TerminalScreen(emptyList())
    }
}

/** The agent's fixed pane size; there is no resize route. */
object TerminalPaneGeometry {
    const val COLUMNS = 200
    const val ROWS = 50
}

/**
 * Everything a view needs of the pane. [applying] is the only way to advance it, so the raw buffer
 * and the screen parsed from it cannot drift apart.
 */
class TerminalPaneState private constructor(
    val rawText: String,
    val screen: TerminalScreen,
    /** False while the frame is anchored to a scrolled-back offset. */
    val live: Boolean,
    /** Whether any frame arrived yet. */
    val hasFrame: Boolean,
) {
    fun applying(chunk: TerminalFrameChunk): TerminalPaneState {
        val folded = TerminalFrameFolder.fold(rawText, chunk.data)
        return TerminalPaneState(folded, TerminalAnsiParser.parse(folded), chunk.live, hasFrame = true)
    }

    companion object {
        val Initial = TerminalPaneState("", TerminalScreen.Empty, live = true, hasFrame = false)
    }
}
