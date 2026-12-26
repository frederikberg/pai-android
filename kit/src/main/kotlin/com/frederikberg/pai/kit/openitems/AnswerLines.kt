package com.frederikberg.pai.kit.openitems

import com.frederikberg.pai.contract.OpenItem

/**
 * How an answer sits in the owner's message draft: one line, `D9: yes` or `S5: do it` (long form
 * `D9 (Title): yes`), at the start of a line. The server reads the same lines when the message is
 * sent, marks what they answer and writes each out in full for the agent, so this grammar is a
 * contract with the backend and the web client.
 */
object AnswerLines {
    private val itemLine = Regex("""^\s*([DS][0-9]+)(?:\s*\(.*?\))?:[ \t]*(.*)$""")
    private val lineBreaks = Regex("""\s*\n\s*""")

    /**
     * Each item label (`D7`, `S5`) a line of [draft] answers, with the answer as typed after the colon.
     * The first line for a label counts; a line with nothing after its colon answers nothing.
     */
    fun itemAnswers(draft: String): Map<String, String> {
        val found = LinkedHashMap<String, String>()
        for (line in draft.split("\n")) {
            val (label, answer) = parse(line) ?: continue
            if (label !in found && answer.isNotEmpty()) found[label] = answer
        }
        return found
    }

    /** The answer the owner's message holds for [item], read from [drafts] by draft key; null when it holds none. */
    fun lineOf(
        item: OpenItem,
        drafts: Map<String, String>,
    ): String? {
        val label = item.label ?: return null
        val text = item.owner.draftKey?.let(drafts::get) ?: return null
        return itemAnswers(text)[label]
    }

    /**
     * [draft] with the line of [label] set to [answer]: rewritten where it stands (a hand edit is
     * overwritten), appended after everything typed when there is none, taken out when [answer] is
     * null or blank. An appended line ends in a line break so what is typed next starts a line of its own.
     */
    fun setting(
        label: String,
        answer: String?,
        draft: String,
    ): String {
        val line = answer?.let { line(label, it) }
        val lines = draft.split("\n").toMutableList()
        val index = lines.indexOfFirst { parse(it)?.first == label }
        if (index >= 0) {
            if (line != null) lines[index] = line else lines.removeAt(index)
            return lines.joinToString("\n")
        }
        if (line == null) return draft
        val kept = draft.trimEnd()
        return if (kept.isEmpty()) "$line\n" else "$kept\n$line\n"
    }

    /** [draft] with the label of each line swapped as [labels] says, all at once. */
    fun renaming(
        labels: Map<String, String>,
        draft: String,
    ): String =
        draft.split("\n").joinToString("\n") { line ->
            val found = itemLine.find(line)?.groups?.get(1)
            val new = found?.let { labels[it.value] }
            if (found == null || new == null) line else line.replaceRange(found.range, new)
        }

    /** The line that answers [label] with [answer]: `D7: yes`. Null when [answer] is blank. */
    fun line(
        label: String,
        answer: String,
    ): String? = oneLine(answer).takeIf { it.isNotEmpty() }?.let { "$label: $it" }

    /**
     * Every line break, with the whitespace around it, becomes one space: an answer that kept its
     * breaks would end the line the server reads it from.
     */
    fun oneLine(answer: String): String = answer.replace(lineBreaks, " ").trim()

    /** [message] without the labels, as its writer reads it, where it is answers and nothing else. */
    fun withoutLabels(message: String): String {
        val answers = message.lines().filter { it.isNotBlank() }.map { parse(it)?.second.orEmpty() }
        return if (answers.isEmpty() || answers.any { it.isEmpty() }) message else answers.joinToString("\n")
    }

    private fun parse(line: String): Pair<String, String>? =
        itemLine.find(line)?.let { it.groupValues[1] to it.groupValues[2].trim(' ', '\t') }
}
