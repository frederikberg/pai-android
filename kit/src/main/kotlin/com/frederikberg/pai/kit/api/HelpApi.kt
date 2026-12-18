package com.frederikberg.pai.kit.api

import com.frederikberg.pai.contract.HelpDocument
import com.frederikberg.pai.kit.net.ApiClient

/** The welcome guide and the Help page, worded by the server for the person signed in on this app. */
suspend fun ApiClient.getHelp(): HelpDocument =
    send(
        HelpDocument.serializer(),
        "/help",
        query =
            listOf(
                "client" to "android",
            ),
    )
