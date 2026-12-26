package com.frederikberg.pai.kit.transcript

import java.time.Instant

/** What one step of the work was; the screen names it and picks its icon from this. */
enum class StepKind {
    Thought,
    WebSearch,
    WebPage,
    File,
    FileSearch,
    Change,
    Command,
    Helper,
    Skill,
    Tool,
    Checks,
    Note,
}

/** What a run of work adds up to, for the words of its line. */
enum class ActivitySummary { Thought, LookedUp, ThoughtAndLookedUp, Worked, AskedHelper, Checked }

/** One body behind a step, bounded for the sheet; [key] names the card whose full text it is. */
data class StepPart(
    val key: String,
    val body: CardBody,
    /** The lines carry `+` and `-` signs of a changed file. */
    val diff: Boolean = false,
)

/** One step of a run: a thought, or a tool call together with what came back and the files it changed. */
data class ActivityStep(
    val key: String,
    val kind: StepKind,
    /** The tool's own name, for the kinds that have no words of their own. */
    val tool: String? = null,
    val preview: String = "",
    val failed: Boolean = false,
    /** The server keeps the thought to itself. */
    val withheld: Boolean = false,
    val added: Int = 0,
    val removed: Int = 0,
    /** Files changed beyond those shown. */
    val moreFiles: Int = 0,
    val parts: List<StepPart> = emptyList(),
)

/**
 * Folds the work between two things a person reads into one [TranscriptRow.Activity]. The line exists
 * only when it has steps to show, so it always opens. Its key is the one the run was first shown
 * under: a run that grows while a turn is written, or at its start when an older page is joined, stays
 * the same row, and the list keeps the reader's place by it.
 */
object ActivityFold {
    /** [shown] is what the last fold returned. */
    fun fold(
        rows: List<TranscriptRow>,
        shown: List<TranscriptRow> = emptyList(),
    ): List<TranscriptRow> {
        val keys = HashMap<String, String>()
        shown.forEach { row -> if (row is TranscriptRow.Activity) row.cardKeys.forEach { keys[it] = row.key } }
        val out = ArrayList<TranscriptRow>(rows.size)
        val run = ArrayList<TranscriptRow.Card>()

        fun flush() {
            if (run.isEmpty()) return
            close(run, keys, out)
            run.clear()
        }
        rows.forEachIndexed { index, row ->
            when {
                row is TranscriptRow.Card && row.isWork -> run += row
                // The summary of what came before says it already.
                row is TranscriptRow.Divider && rows.getOrNull(index + 1).isCompaction -> Unit
                else -> {
                    flush()
                    out += row
                }
            }
        }
        flush()
        return withEnds(out)
    }

    private val TranscriptRow?.isCompaction: Boolean
        get() = this is TranscriptRow.Card && kind == CardKind.Compaction

    private val TranscriptRow.Card.isWork: Boolean
        get() =
            when (kind) {
                CardKind.Thinking, CardKind.ToolCall, CardKind.ToolResult, CardKind.Diff, CardKind.Hooks -> true
                CardKind.System -> facts != StepFacts.Interrupted && facts != StepFacts.Scheduled
                CardKind.AgentReport, CardKind.Notified, CardKind.Compaction -> false
            }

    /** A note is read on its own when no work stands beside it. */
    private val TranscriptRow.Card.isNote: Boolean get() = kind == CardKind.System && !isDuration

    /** A turn's length whose text says nothing the app can count is still no line of the conversation. */
    private val TranscriptRow.Card.isDuration: Boolean get() = kind == CardKind.System && label == "duration"

    private fun close(
        run: List<TranscriptRow.Card>,
        keys: Map<String, String>,
        out: MutableList<TranscriptRow>,
    ) {
        val took = run.firstNotNullOfOrNull { (it.facts as? StepFacts.Took)?.seconds }
        val work = run.any { !it.isNote && !it.isDuration && it.kind != CardKind.Hooks }
        val failedHook = run.any { it.kind == CardKind.Hooks && it.tone == Tone.Error }
        if (work || failedHook) {
            val folded = if (work) run else run.filterNot { it.isNote }
            val steps = steps(folded)
            out +=
                TranscriptRow.Activity(
                    key = folded.firstNotNullOfOrNull { keys[it.key] } ?: folded.first().key,
                    at = folded.first().at,
                    steps = steps,
                    summary = summary(steps),
                    tookSeconds = took.takeIf { work },
                    cardKeys = folded.map { it.key },
                )
        }
        if (!work) {
            out += run.filter { it.isNote }
            // The length of a turn comes after its answer and belongs to the work above it.
            if (took != null) {
                val at = out.indexOfLast { it is TranscriptRow.Bubble || it.isWorkLine }
                (out.getOrNull(at) as? TranscriptRow.Activity)?.let { out[at] = it.copy(tookSeconds = took) }
            }
        }
    }

    private val TranscriptRow.isWorkLine: Boolean
        get() = this is TranscriptRow.Activity && summary != ActivitySummary.Checked

    private fun steps(run: List<TranscriptRow.Card>): List<ActivityStep> {
        val steps = ArrayList<ActivityStep>()
        val calls = HashMap<String, Int>()
        for (card in run) {
            when (val facts = card.facts) {
                is StepFacts.Call -> {
                    calls[facts.id] = steps.size
                    steps += call(card, facts)
                }
                is StepFacts.Result -> {
                    val at = calls[facts.callId]
                    if (at != null) {
                        steps[at] = steps[at].with(card)
                    } else {
                        // Its call lies above what is loaded.
                        calls[facts.callId] = steps.size
                        steps += ActivityStep(card.key, stepOf(facts.tool), facts.name).with(card)
                    }
                }
                is StepFacts.Changed -> changed(steps, card, facts)
                is StepFacts.MoreChanged ->
                    steps.lastOrNull()?.let { steps[steps.lastIndex] = it.copy(moreFiles = facts.files) }
                is StepFacts.Took -> Unit
                else -> if (!card.isDuration) steps += plain(card)
            }
        }
        return steps
    }

    private fun plain(card: TranscriptRow.Card): ActivityStep {
        val kind =
            when {
                card.kind == CardKind.Thinking -> StepKind.Thought
                card.kind == CardKind.Hooks -> StepKind.Checks
                card.label == "skill" -> StepKind.Skill
                else -> StepKind.Note
            }
        return ActivityStep(
            card.key,
            kind,
            preview = if (kind == StepKind.Thought) "" else card.headline,
            failed = card.tone == Tone.Error,
            withheld = card.facts == StepFacts.Withheld,
            parts = listOfNotNull(card.body?.let { StepPart(card.key, it) }),
        )
    }

    private fun call(
        card: TranscriptRow.Card,
        facts: StepFacts.Call,
    ): ActivityStep {
        val preview =
            when (facts.tool) {
                ToolKind.WebPage ->
                    card.headline
                        .substringAfter("://")
                        .removePrefix("www.")
                        .trimEnd('/')
                ToolKind.File, ToolKind.Change -> card.headline.substringBefore(" · ").fileName()
                else -> card.headline
            }
        // What the one line shortens or cuts is the first thing the opened step says.
        val said = card.body ?: card.headline.takeIf { it != preview || it.length > RowBounds.PREVIEW_CHARS }?.asBody()
        return ActivityStep(
            card.key,
            stepOf(facts.tool),
            facts.name,
            preview,
            parts =
                listOfNotNull(
                    said?.let { StepPart(card.key, it, diff = facts.tool == ToolKind.Change && card.body != null) },
                ),
        )
    }

    private fun String.asBody() = CardBody.Plain(Bounded.of(this, RowBounds.CARD_LINES))

    private fun String.fileName(): String = trimEnd('/').substringAfterLast('/')

    private fun ActivityStep.with(result: TranscriptRow.Card): ActivityStep {
        val failed = result.tone == Tone.Error
        return copy(
            failed = failed,
            preview = if ((failed || preview.isEmpty()) && result.headline.isNotEmpty()) result.headline else preview,
            parts = parts + listOfNotNull(result.body?.let { StepPart(result.key, it) }),
        )
    }

    /** The recorded change of a file: the first belongs to the step that made it, and says more than what was asked for. */
    private fun changed(
        steps: MutableList<ActivityStep>,
        card: TranscriptRow.Card,
        facts: StepFacts.Changed,
    ) {
        val part = listOfNotNull(card.body?.let { StepPart(card.key, it, diff = true) })
        val last = steps.lastOrNull()
        if (last != null && last.kind == StepKind.Change && last.parts.none { it.key.contains(":diff:") }) {
            steps[steps.lastIndex] =
                last.copy(
                    preview = if (last.failed) last.preview else facts.path.fileName(),
                    added = facts.added,
                    removed = facts.removed,
                    parts = part + last.parts.filterNot { it.diff },
                )
        } else {
            steps +=
                ActivityStep(
                    card.key,
                    StepKind.Change,
                    preview = facts.path.fileName(),
                    added = facts.added,
                    removed = facts.removed,
                    parts = part,
                )
        }
    }

    private fun stepOf(tool: ToolKind): StepKind =
        when (tool) {
            ToolKind.WebSearch -> StepKind.WebSearch
            ToolKind.WebPage -> StepKind.WebPage
            ToolKind.File -> StepKind.File
            ToolKind.FileSearch -> StepKind.FileSearch
            ToolKind.Change -> StepKind.Change
            ToolKind.Command -> StepKind.Command
            ToolKind.Helper -> StepKind.Helper
            ToolKind.Skill -> StepKind.Skill
            ToolKind.Other -> StepKind.Tool
        }

    private val LOOKUPS = setOf(StepKind.WebSearch, StepKind.WebPage, StepKind.File, StepKind.FileSearch)
    private val WORK = setOf(StepKind.Change, StepKind.Command, StepKind.Skill, StepKind.Tool)

    private fun summary(steps: List<ActivityStep>): ActivitySummary {
        val kinds = steps.mapTo(HashSet()) { it.kind }
        val thought = StepKind.Thought in kinds
        return when {
            kinds.any { it in WORK } -> ActivitySummary.Worked
            StepKind.Helper in kinds -> ActivitySummary.AskedHelper
            kinds.any { it in LOOKUPS } ->
                if (thought) ActivitySummary.ThoughtAndLookedUp else ActivitySummary.LookedUp
            thought -> ActivitySummary.Thought
            else -> ActivitySummary.Checked
        }
    }

    /** Puts the end of an answer under the last reply of each turn and marks what nothing follows. */
    private fun withEnds(rows: List<TranscriptRow>): List<TranscriptRow> {
        val out = ArrayList<TranscriptRow>(rows.size + 8)
        var answer: TranscriptRow? = null

        fun endTurn() {
            val last = answer ?: return
            answer = null
            // Under a question stands what happens once it is answered.
            if (last !is TranscriptRow.Prose) return
            val id = TranscriptRow.messageIdOf(last.key) ?: return
            out.add(out.indexOfLast { it.key == last.key } + 1, TranscriptRow.AnswerEnd("m$id:end", last.at, id))
        }
        for (row in rows) {
            if (row is TranscriptRow.Bubble) endTurn()
            if (row is TranscriptRow.Prose || row is TranscriptRow.Question) answer = row
            out += row
        }
        endTurn()
        when (val last = out.lastOrNull()) {
            is TranscriptRow.Activity -> out[out.lastIndex] = last.copy(trailing = true)
            is TranscriptRow.AnswerEnd -> out[out.lastIndex] = last.copy(trailing = true)
            else -> Unit
        }
        return out
    }

    private const val PAUSE_SECONDS = 5 * 60

    /**
     * The times drawn between rows: over the first row, over the first row of a new day, and over what
     * somebody says some minutes after the last time drawn. An answer's own time stands under it, so none
     * cuts a turn apart.
     */
    fun withTimes(
        rows: List<TranscriptRow>,
        dayOf: (Instant) -> Any,
    ): List<TranscriptRow> {
        var shown: Instant? = null
        return rows.map { row ->
            val at = row.at ?: return@map row
            val before = shown
            val due =
                before == null ||
                    dayOf(before) != dayOf(at) ||
                    (row is TranscriptRow.Bubble && at.epochSecond - before.epochSecond >= PAUSE_SECONDS)
            if (!due || row is TranscriptRow.Divider || row is TranscriptRow.AnswerEnd) return@map row
            shown = at
            row.withTimeLabel(at)
        }
    }
}
