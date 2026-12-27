package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.kit.markdown.MarkdownBlock
import com.frederikberg.pai.kit.markdown.Span

/** One line of the sheet of a run: a step, or what happened between two runs it went on across. */
sealed interface SheetEntry {
    val key: String

    data class Step(
        val step: ActivityStep,
    ) : SheetEntry {
        override val key: String get() = step.key
    }

    /** What PAI wrote between or after the steps, as plain text. */
    data class Wrote(
        override val key: String,
        val text: String,
    ) : SheetEntry

    data class Asked(
        override val key: String,
    ) : SheetEntry

    data class Stopped(
        override val key: String,
    ) : SheetEntry
}

data class SheetContent(
    val entries: List<SheetEntry>,
    /** The key of the last run taken in. */
    val lastRun: String,
    /** How long the turn took, once it is over and the server has said. */
    val tookSeconds: Double?,
    /** Nothing that comes after [lastRun] is work of the turn still being written. */
    val ended: Boolean,
) {
    val steps: List<ActivityStep> get() = entries.mapNotNull { (it as? SheetEntry.Step)?.step }

    /**
     * What a sheet that follows the work holds open by itself: the newest step, and the newest thought,
     * which would otherwise fold away as soon as it has led to a call.
     */
    fun newestOpen(): List<String> =
        listOfNotNull(steps.lastOrNull(), steps.lastOrNull { it.kind == StepKind.Thought }).map { it.key }.distinct()
}

/**
 * What the sheet opened on the run [key] shows. A sheet on the newest work of a running turn goes on
 * into the runs that follow what PAI writes in between; every other sheet holds its own run only.
 * A turn ends at what somebody else says, at a prompt a schedule wrote, when the person stops it and
 * after the run that carries the turn's length.
 */
object ActivitySheetContent {
    /** Whether a sheet opened now on [key] goes on with what comes after its run. */
    fun goesOn(
        rows: List<TranscriptRow>,
        key: String,
        running: Boolean,
    ): Boolean {
        if (!running) return false
        val own = of(rows, key, onward = false) ?: return false
        val onward = of(rows, key, onward = true) ?: return false
        return !onward.ended && own.lastRun == onward.lastRun
    }

    /**
     * Null when [rows] no longer hold the run. [until] is the key of the last run to take in, for a
     * turn that was seen to be over.
     */
    fun of(
        rows: List<TranscriptRow>,
        key: String,
        onward: Boolean,
        until: String? = null,
    ): SheetContent? {
        val start = rows.indexOfFirst { it.key == key }
        val first = rows.getOrNull(start) as? TranscriptRow.Activity ?: return null
        val entries = first.steps.mapTo(ArrayList<SheetEntry>()) { SheetEntry.Step(it) }
        var last = first
        var ended = false
        if (onward) {
            for (row in rows.subList(start + 1, rows.size)) {
                when {
                    row is TranscriptRow.Bubble -> ended = true
                    row is TranscriptRow.Card && row.facts == StepFacts.Scheduled -> ended = true
                    row is TranscriptRow.Card && row.facts == StepFacts.Interrupted -> {
                        entries += SheetEntry.Stopped(row.key)
                        ended = true
                    }
                    row is TranscriptRow.Prose -> entries += SheetEntry.Wrote(row.key, plain(row.segments))
                    row is TranscriptRow.Question -> entries += SheetEntry.Asked(row.key)
                    row is TranscriptRow.Activity -> {
                        if (last.tookSeconds != null || last.key == until) {
                            ended = true
                        } else {
                            row.steps.forEach { entries += SheetEntry.Step(it) }
                            last = row
                        }
                    }
                }
                if (ended) break
            }
        }
        return SheetContent(entries, last.key, last.tookSeconds, ended || last.tookSeconds != null)
    }

    private fun plain(segments: List<ReplySegment>): String =
        segments
            .filterIsInstance<ReplySegment.Markdown>()
            .flatMap { it.blocks }
            .flatMap(::lines)
            .joinToString(" ")

    private fun lines(block: MarkdownBlock): List<String> =
        when (block) {
            is MarkdownBlock.Paragraph -> listOf(block.spans.text())
            is MarkdownBlock.Heading -> listOf(block.spans.text())
            is MarkdownBlock.ListBlock -> block.items.flatten().flatMap(::lines)
            is MarkdownBlock.Quote -> block.blocks.flatMap(::lines)
            is MarkdownBlock.Code -> listOf(block.text)
            is MarkdownBlock.Table, MarkdownBlock.Rule -> emptyList()
        }

    private fun List<Span>.text() = joinToString("") { it.text }
}
