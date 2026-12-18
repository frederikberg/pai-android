package com.frederikberg.pai.kit.settings

import com.frederikberg.pai.contract.HelpDocument
import com.frederikberg.pai.contract.HelpEntry
import com.frederikberg.pai.contract.HelpSection
import com.frederikberg.pai.kit.api.getHelp
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.stores.Capabilities
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Who dismissed the welcome guide on this phone, by the identity they signed in with. */
interface GuideMarks {
    fun seen(identity: String): Boolean

    fun markSeen(identity: String)
}

/** [GuideMarks] kept in memory: what a test and a run that keeps nothing use. */
class InMemoryGuideMarks : GuideMarks {
    private val identities = mutableSetOf<String>()

    override fun seen(identity: String): Boolean = identity in identities

    override fun markSeen(identity: String) {
        identities += identity
    }
}

/** The words of the guide and the Help page once read, and whether the guide is on screen. */
data class HelpState(
    val document: HelpDocument? = null,
    val error: String? = null,
    val guideShowing: Boolean = false,
)

/**
 * The welcome guide and Settings > Help. The guide opens by itself once per person on this phone:
 * [offerGuide] shows it unless that identity dismissed it here, and only once the words loaded with
 * at least one step, so a failed read shows nothing and remembers nothing. [dismissGuide] remembers
 * the dismissal; Help shows it again with [showGuide].
 */
class HelpStore(
    private val api: ApiClient,
    private val marks: GuideMarks,
) {
    private val _state = MutableStateFlow(HelpState())
    val state: StateFlow<HelpState> = _state.asStateFlow()
    private val loading = Mutex()

    /** Reads the words once; a failed read is tried again on the next call. */
    suspend fun load(): HelpDocument? =
        loading.withLock {
            _state.value.document ?: try {
                api.getHelp().also { read -> _state.update { it.copy(document = read, error = null) } }
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                _state.update { it.copy(error = e.userMessage) }
                null
            }
        }

    /**
     * Shows the guide to [identity] unless they dismissed it on this phone, or [deferred] says they are on their
     * way somewhere else (asked after the words loaded). A deferred guide is not remembered as seen: it is offered
     * on a later start.
     */
    suspend fun offerGuide(
        identity: String,
        deferred: () -> Boolean = { false },
    ) {
        if (marks.seen(identity)) return
        val read = load() ?: return
        if (deferred()) return
        if (read.guide.isNotEmpty()) _state.update { it.copy(guideShowing = true) }
    }

    fun showGuide() = _state.update { it.copy(guideShowing = true) }

    /** Closes the guide and remembers for [identity] that it was seen. */
    fun dismissGuide(identity: String?) {
        _state.update { it.copy(guideShowing = false) }
        identity?.let(marks::markSeen)
    }

    companion object {
        /** The entries this person has here: one about an app is kept only when the app list offers it them. */
        fun entries(
            entries: List<HelpEntry>,
            capabilities: Capabilities,
        ): List<HelpEntry> {
            val apps = AppRegistry.listed(capabilities).map { it.id }.toSet()
            return entries.filter { it.app == null || it.app in apps }
        }

        /** The Help page's sections with [entries] applied, a section left empty dropped. */
        fun sections(
            sections: List<HelpSection>,
            capabilities: Capabilities,
        ): List<HelpSection> =
            sections
                .map { it.copy(entries = entries(it.entries, capabilities)) }
                .filter { it.entries.isNotEmpty() }
    }
}
