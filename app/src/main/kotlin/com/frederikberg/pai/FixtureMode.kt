package com.frederikberg.pai

import android.content.Intent
import com.frederikberg.pai.kit.fixtures.FixtureScenario
import com.frederikberg.pai.kit.live.Connectivity

/**
 * Launch flag that starts the app on canned data: `adb shell am start -n
 * com.frederikberg.pai/.MainActivity --ez fixture_mode true`. Honoured in debug builds
 * only, so no other app can swap a release build's server for canned data. `--es fixture_state <name>`
 * picks the state the sample data starts in ([FixtureScenario]).
 */
object FixtureMode {
    const val EXTRA = "fixture_mode"
    const val STATE_EXTRA = "fixture_state"

    fun requested(
        intent: Intent?,
        debuggable: Boolean = BuildConfig.DEBUG,
    ): Boolean = debuggable && intent?.getBooleanExtra(EXTRA, false) == true

    fun scenario(intent: Intent?): FixtureScenario = FixtureScenario.of(intent?.getStringExtra(STATE_EXTRA))
}

/** The device's network path in the offline fixture state. */
object NeverOnline : Connectivity {
    override val isOnline: Boolean = false

    override fun observe(listener: (online: Boolean) -> Unit) = Unit
}
