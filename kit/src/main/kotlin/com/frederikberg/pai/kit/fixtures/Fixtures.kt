package com.frederikberg.pai.kit.fixtures

/**
 * Canned answers for [FixtureInterceptor]: who is signed in, the ids every area's fixtures share, and
 * the sum of the areas' own fixtures. Each area keeps its answers in its own `<Area>Fixtures` object.
 * Keys carry the `/api` prefix the request factory adds, because the interceptor sees the request as
 * it goes out. All names and text are invented.
 */
object Fixtures {
    const val SESSION_HOME = "00000000-0000-4000-8000-0000000000a1"
    const val SESSION_RESEARCH = "00000000-0000-4000-8000-0000000000a2"

    /** A subagent started from [SESSION_HOME]. */
    const val SESSION_SUBAGENT = "00000000-0000-4000-8000-0000000000a3"
    const val SESSION_CLOSED = "00000000-0000-4000-8000-0000000000a4"

    /** A session waiting on a question it asked (`state` `blocked`). */
    const val SESSION_BLOCKED = "00000000-0000-4000-8000-0000000000a5"

    const val NOTIFICATION_UNREAD = "00000000-0000-4000-8000-0000000000b1"
    const val NOTIFICATION_READ = "00000000-0000-4000-8000-0000000000b2"
    const val OPEN_ITEM = "00000000-0000-4000-8000-0000000000c1"
    const val REPORT = "00000000-0000-4000-8000-0000000000d1"

    private val core: Map<String, String> =
        mapOf(
            "GET /api/me" to
                """{"identity":"waltraud@example.com","role":"guest","user_id":"00000000-0000-4000-8000-0000000e0001",
                   "display_name":"Waltraud Pfennigsdorf","allowed_session_ids":[],
                   "namespaces":[{"slug":"waltraud","display_name":"Waltraud"}]}""",
        )

    val routes: Map<String, String> by lazy {
        core +
            SessionsFixtures.routes +
            TranscriptFixtures.routes +
            ComposeFixtures.routes +
            NotificationsFixtures.routes +
            SettingsFixtures.routes +
            OpenItemsFixtures.routes +
            SessionToolsFixtures.routes +
            PlacesFixtures.routes +
            ReportsFixtures.routes +
            TodosFixtures.routes
    }

    /** Answers by path template ([FixtureInterceptor]), for routes that name an id. */
    val patterns: Map<String, String> by lazy {
        SessionsFixtures.patterns +
            TranscriptFixtures.patterns +
            ComposeFixtures.patterns +
            NotificationsFixtures.patterns +
            SettingsFixtures.patterns +
            OpenItemsFixtures.patterns +
            SessionToolsFixtures.patterns +
            PlacesFixtures.patterns +
            ReportsFixtures.patterns +
            TodosFixtures.patterns
    }

    /** The sample server of one app run: [world] remembers writes, the canned routes answer the rest. */
    fun interceptor(
        world: FixtureWorld = FixtureWorld(),
    ): FixtureInterceptor = FixtureInterceptor(routes, patterns, world)
}
