package com.frederikberg.pai.kit.api

/**
 * What this client calls itself where the server names one of the clients it knows (the `source` of
 * an alarm and of a location report). Those routes accept only `web` and `ios`; `web` claims nothing
 * an Android phone does not do (a browser's report moves the stored position and nothing else). Where
 * the server learns `android`, this is the one value to change.
 */
internal const val CLIENT_SOURCE = "web"
