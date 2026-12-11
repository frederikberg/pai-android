package com.frederikberg.pai.kit.openitems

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

    private fun parse(line: String): Pair<String, String>? =
        itemLine.find(line)?.let { it.groupValues[1] to it.groupValues[2].trim(' ', '\t') }
}
