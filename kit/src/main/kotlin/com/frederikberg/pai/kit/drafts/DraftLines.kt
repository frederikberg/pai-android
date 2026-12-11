package com.frederikberg.pai.kit.drafts

/**
 * Adds lines to a draft from outside the composer: "Add to message" on an open item or a report puts
 * its answer into the session's draft, where the person sees and sends it.
 */
interface DraftLines {
    /** Appends [lines] to the draft under [draftKey] (a session id, or the new-session key). */
    fun addLines(
        draftKey: String,
        lines: List<String>,
    )
}

/** Records what was added, for tests and for screens built before the composer. */
class InMemoryDraftLines : DraftLines {
    private val added = LinkedHashMap<String, MutableList<String>>()

    /** Every line added under [draftKey], in order. */
    fun linesOf(draftKey: String): List<String> = synchronized(added) { added[draftKey].orEmpty().toList() }

    override fun addLines(
        draftKey: String,
        lines: List<String>,
    ) {
        synchronized(added) { added.getOrPut(draftKey) { mutableListOf() } += lines }
    }
}
