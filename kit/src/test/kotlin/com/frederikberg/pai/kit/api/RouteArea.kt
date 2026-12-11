package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.net.ApiClient

/** A session id for calls that name one; the route table matches any. */
const val SAMPLE_SESSION_ID = "00000000-0000-4000-8000-0000000000a1"

/**
 * One area's share of the routes [RoutesTest] holds to the guest route table: every client call the
 * area adds, by name. Each area has its own object and its own file, so adding a call touches nothing
 * another area owns.
 */
interface RouteArea {
    val calls: Map<String, suspend ApiClient.() -> Unit> get() = emptyMap()
}
