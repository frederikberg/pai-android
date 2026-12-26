package com.frederikberg.pai

import android.app.Application
import com.frederikberg.pai.feedback.CrashRecorder
import com.frederikberg.pai.kit.fixtures.FixtureScenario

class PaiApp : Application() {
    private var current: AppGraph? = null
    private var fixtureScenario = FixtureScenario.Normal

    override fun onCreate() {
        super.onCreate()
        CrashRecorder.install(this)
    }

    /**
     * The graph for the requested mode, kept until a request for the other mode or another fixture state
     * replaces it. The launch flags are only known once an activity has an intent, so the graph is built on
     * demand rather than in [onCreate].
     */
    @Synchronized
    fun graphFor(
        fixtureMode: Boolean,
        scenario: FixtureScenario = FixtureScenario.Normal,
    ): AppGraph {
        current
            ?.takeIf { it.fixtureMode == fixtureMode && (!fixtureMode || scenario == fixtureScenario) }
            ?.let { return it }
        fixtureScenario = scenario
        return AppGraph.create(this, fixtureMode, scenario).also {
            current = it
            DebugHooks.graphCreated(this, it)
        }
    }

    /** The graph in use, or a live one when none exists yet (the process was recreated for a callback). */
    @Synchronized
    fun currentGraph(): AppGraph = current ?: graphFor(fixtureMode = false)
}
