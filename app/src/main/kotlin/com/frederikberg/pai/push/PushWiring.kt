package com.frederikberg.pai.push

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.push.NoPushPlatform
import com.frederikberg.pai.kit.push.PushPlatform

/**
 * Everything the app holds for notifications, built once with the graph by [createPush]: the
 * distributor ([platform]) and what to undo on the server at sign-out ([deviceCleanup], run while the
 * credential still works). Further members belong here, so the graph never changes for them.
 */
class PushWiring(
    val platform: PushPlatform,
    val deviceCleanup: suspend (ApiClient) -> Unit,
)

/** Builds the push wiring of [graph]. Delivers no notifications: no distributor, nothing to undo. */
fun createPush(graph: AppGraph): PushWiring = PushWiring(NoPushPlatform) { _ -> }
