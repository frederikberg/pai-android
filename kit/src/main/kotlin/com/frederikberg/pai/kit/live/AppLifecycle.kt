package com.frederikberg.pai.kit.live

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Whether the app is on screen, for everything that works only then or must act on coming back:
 * presence, sending what waits, flushing a draft. The activity reports it; everyone else reads [inFront].
 */
class AppLifecycle {
    private val _inFront = MutableStateFlow(false)
    val inFront: StateFlow<Boolean> = _inFront.asStateFlow()

    fun enteredForeground() {
        _inFront.value = true
    }

    fun enteredBackground() {
        _inFront.value = false
    }
}
