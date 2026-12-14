package com.frederikberg.pai.kit.api

import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.openitems.TransferTarget

/** Open items and decisions, and a session's subagents. */
object OpenItemsRoutes : RouteArea {
    override val calls: Map<String, suspend ApiClient.() -> Unit> =
        mapOf(
            "getOpenItems" to { getOpenItems() },
            "getSessionOpenItems" to { getSessionOpenItems(SAMPLE_SESSION_ID) },
            "pickOpenItem" to { pickOpenItem("i1", "yes") },
            "dismissOpenItem" to { dismissOpenItem("i1") },
            "todoOpenItem" to { todoOpenItem("i1") },
            "reopenOpenItem" to { reopenOpenItem("i1") },
            "transferOpenItem" to { transferOpenItem("i1", TransferTarget.NewSession) },
            "getSubagentControls" to { getSubagentControls(SAMPLE_SESSION_ID) },
            "sendSubagentNudge" to { sendSubagentNudge(SAMPLE_SESSION_ID, "hello") },
            "interruptSubagent" to { interruptSubagent(SAMPLE_SESSION_ID) },
        )
}
