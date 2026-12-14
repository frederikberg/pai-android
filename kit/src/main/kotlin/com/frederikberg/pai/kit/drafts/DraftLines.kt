package com.frederikberg.pai.kit.drafts

import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update

/**
 * Reads and rewrites a draft from outside the composer: "Add to message" on an open item or a report
 * puts its answer into the session's draft, where the person sees and sends it, and reads the draft
 * back to tell which answers it already holds.
 */
interface DraftLines {
    /** The text of every draft this phone holds, by draft key, current as the composers hold it. */
    val texts: Flow<Map<String, String>>

    /**
     * Replaces the text under [draftKey] (a session id, or the new-session key) with [change] of what it
     * holds now. A draft the server has not been listed for yet takes the change again on top of the
     * server's text once it is, so an answer never replaces text typed on another device.
     */
    fun rewrite(
        draftKey: String,
        change: (String) -> String,
    )
}

/** Holds the texts it is given, for tests and for screens built before the composer. */
class InMemoryDraftLines : DraftLines {
    private val held = MutableStateFlow<Map<String, String>>(emptyMap())

    override val texts: Flow<Map<String, String>> = held

    /** The text of [draftKey], empty when nothing was written. */
    fun textOf(draftKey: String): String = held.value[draftKey].orEmpty()

    /** The non-blank lines of [draftKey]'s text, in order. */
    fun linesOf(draftKey: String): List<String> = textOf(draftKey).split("\n").filter { it.isNotBlank() }

    /** Puts [text] under [draftKey] as if it was typed. */
    fun type(
        draftKey: String,
        text: String,
    ) = held.update { it + (draftKey to text) }

    override fun rewrite(
        draftKey: String,
        change: (String) -> String,
    ) = held.update { it + (draftKey to change(it[draftKey].orEmpty())) }
}
