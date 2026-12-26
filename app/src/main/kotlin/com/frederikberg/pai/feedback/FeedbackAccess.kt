package com.frederikberg.pai.feedback

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Whether a report the person wrote is still on this phone: the dot on "Report a problem". */
fun AppGraph.reportWaiting(
    @Suppress("UNUSED_PARAMETER") connection: Connection,
): StateFlow<Boolean> = connectionStores.get(connection, "feedback.waiting") { MutableStateFlow(false) }
