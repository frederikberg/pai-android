package com.frederikberg.pai.kit.nav

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate

/**
 * The one door through which anything outside the navigation asks to show a place: the activity
 * posts the link it was opened with, a tapped notification posts its target, and the signed-in
 * navigation takes it. A link waits here while nothing can act on it (signed out, still starting).
 *
 * Holds one link, not a queue: two posts before the app is ready mean the second one is wanted.
 */
class DeepLinkInbox {
    private val _pending = MutableStateFlow<DeepLink?>(null)
    val pending: StateFlow<DeepLink?> = _pending.asStateFlow()

    /** True once any link was posted in this process: the person came here for a place, not for the start screen. */
    @Volatile
    var linked = false
        private set

    fun post(link: DeepLink) {
        linked = true
        _pending.value = link
    }

    /** Takes the waiting link and clears it, so a recreated screen never acts on it twice. */
    fun consume(): DeepLink? = _pending.getAndUpdate { null }
}
