package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.SessionEngine
import com.frederikberg.pai.contract.SessionModelInfo

/**
 * What a model entry can do, read from the fields the server puts on it rather than from its engine
 * name. A server that sends none of them is answered as it was when only Claude and Hermes existed:
 * every route of another engine is refused compaction, forking and no-memory, and runs in the home and
 * custom types alone. An engine this build does not know counts as another engine, never as Claude.
 */
object ModelCapabilities {
    private val LEGACY_OTHER_ENGINE_TYPES = setOf("home", "custom")

    fun isOtherEngine(info: SessionModelInfo): Boolean = info.engine != SessionEngine.Claude

    /** The server sends the four flags together or not at all. */
    private fun states(info: SessionModelInfo): Boolean =
        info.needsClaude != null || info.canCompact != null || info.canFork != null || info.noMemoryOk != null

    /** A no-memory session may run on it: an engine with a history of its own is out of reach of the delete. */
    fun allowsNoMemory(info: SessionModelInfo): Boolean = info.noMemoryOk ?: !isOtherEngine(info)

    /** Whether the entry runs only on the VM and in the session types it names. */
    fun restrictsSessionTypes(info: SessionModelInfo): Boolean =
        if (states(info)) info.sessionTypes != null else isOtherEngine(info)

    /** Whether a session of [type] may run on it; a null type is the agent's default and is offered everything the server names. */
    fun fits(
        info: SessionModelInfo,
        type: String?,
    ): Boolean {
        if (states(info)) {
            val types = info.sessionTypes ?: return true
            return type == null || type in types
        }
        return !isOtherEngine(info) || type in LEGACY_OTHER_ENGINE_TYPES
    }
}
