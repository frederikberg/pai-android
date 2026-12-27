package com.frederikberg.pai.kit.fixtures

import okio.Source
import java.net.UnknownHostException
import java.time.Clock
import java.time.Instant
import java.time.ZoneId

/**
 * Which state of the sample data a run starts in. The launch extra `fixture_state` names one by [wire];
 * anything else is [Normal].
 */
enum class FixtureScenario(
    val wire: String,
) {
    /** A week of someone's life. */
    Normal("normal"),

    /** Signed in, nothing there yet. */
    Empty("empty"),

    /** Every request but the sign-in's fails as without a network. */
    Offline("offline"),

    /** As without a network for as long as the phone has none, and a normal week again once it is back. */
    PhoneNetwork("phone_network"),

    /** The server answers every request but the sign-in's with an error. */
    Error("error"),

    /** An alarm is ringing and keeps ringing. */
    Ringing("ringing"),

    /** The plan's limits are spent and the guest credit is paused. */
    OverLimit("over_limit"),

    /** A turn is running in the trip conversation and its steps arrive one after another. */
    Working("working"),
    ;

    companion object {
        fun of(wire: String?): FixtureScenario = entries.firstOrNull { it.wire == wire } ?: Normal
    }
}

/**
 * The sample server of one run: it starts from [scenario] and remembers what is written to it, so a
 * new todo is in its list, a tick holds and the counts agree. All dates are relative to [clock].
 */
class FixtureWorld(
    clock: Clock = Clock.systemDefaultZone(),
    val scenario: FixtureScenario = FixtureScenario.Normal,
    /** How long [FixtureScenario.Working] takes for each entry of its turn. */
    private val stepMs: Long = STEP_MS,
    /** Asked before each answer. */
    private val online: () -> Boolean = { scenario != FixtureScenario.Offline },
) {
    internal val time = FixtureTime(clock)

    internal val empty = scenario == FixtureScenario.Empty

    internal val todos = TodosWorld(this)
    internal val sessions = SessionsWorld(this)
    internal val feed = NotificationsWorld(this)
    internal val openItems = OpenItemsWorld(this)
    internal val reports = ReportsWorld(this)
    internal val places = PlacesWorld(this)
    internal val settings = SettingsWorld(this)

    /** The live stream [call] asks for, or null where the sample data serves none. */
    internal fun stream(
        call: FixtureCall,
        cancelled: () -> Boolean,
    ): Source? {
        val trip = listOf("session", Fixtures.SESSION_HOME, "stream")
        if (scenario != FixtureScenario.Working || call.segments != trip) return null
        return WorkingTurn(time, stepMs).stream(cancelled)
    }

    /** The answer to [call], or null to leave it to the canned routes. */
    @Synchronized
    internal fun answer(call: FixtureCall): FixtureAnswer? {
        if (call.segments != listOf("me")) {
            if (!online()) throw UnknownHostException("Unable to resolve host \"fixture.invalid\"")
            if (scenario == FixtureScenario.Error) return refusal(500, "Something went wrong on the server.")
        }
        return todos.handle(call)
            ?: sessions.handle(call)
            ?: feed.handle(call)
            ?: openItems.handle(call)
            ?: reports.handle(call)
            ?: places.handle(call)
            ?: settings.handle(call)
    }

    /** The answer of a `GET` below `/api`, as text; the canned routes are read off this. */
    internal fun read(
        path: String,
        method: String = "GET",
    ): String {
        val call = FixtureCall(method, path.split('/'), emptyMap(), ByteArray(0), null)
        return checkNotNull(answer(call)) { "no fixture for $method $path" }.body.decodeToString()
    }

    internal companion object {
        private const val STEP_MS = 4_000L

        /** The instant the canned routes are read at, so they are the same on every run. */
        val PINNED: Clock = Clock.fixed(Instant.parse("2026-11-20T09:30:00Z"), ZoneId.of("Europe/Berlin"))

        val pinned: FixtureWorld by lazy { FixtureWorld(PINNED) }
    }
}
