package com.frederikberg.pai.quickactions

import android.content.SharedPreferences
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.api.getSessionTypes
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.quickactions.KeptText
import com.frederikberg.pai.kit.quickactions.QuickActionsStore
import com.frederikberg.pai.kit.quickactions.SessionOffer
import com.frederikberg.pai.kit.session.Connection
import kotlinx.coroutines.launch

private const val PREFS = "quickactions"

/** The arrangement of this phone's tiles. */
fun AppGraph.quickActionsStore(connection: Connection): QuickActionsStore =
    connectionStores.get(connection, "quickactions.tiles") {
        QuickActionsStore(prefs(PREFS).text("arrangement"))
    }

/** The session types the server offers this person, read again each time the account stream reconnects. */
fun AppGraph.sessionOffer(connection: Connection): SessionOffer =
    connectionStores.get(connection, "quickactions.offer") { scope ->
        SessionOffer({ connection.api.getSessionTypes() }, prefs(PREFS).text("offered")).also { offer ->
            scope.launch { connection.healSignals().collect { offer.refresh() } }
        }
    }

private fun SharedPreferences.text(key: String): KeptText =
    object : KeptText {
        override fun read() = getString(key, null)

        override fun write(text: String) = edit().putString(key, text).apply()
    }
