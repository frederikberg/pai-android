package com.frederikberg.pai.settings

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** The person's `app_order` setting, which the start screen draws its apps in; empty is the default order. */
fun AppGraph.appOrder(connection: Connection): StateFlow<List<String>> =
    connectionStores.get(connection, "settings.appOrder") { MutableStateFlow(emptyList<String>()) }
