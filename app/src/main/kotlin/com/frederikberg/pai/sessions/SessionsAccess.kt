package com.frederikberg.pai.sessions

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.sessions.InMemorySessionDirectory
import com.frederikberg.pai.kit.sessions.SessionDirectory

/** The session rows of [connection], read by every screen that shows a session. Holds nothing until the session list fills it. */
fun AppGraph.sessionDirectory(connection: Connection): SessionDirectory =
    connectionStores.get(connection, SessionDirectory::class) { InMemorySessionDirectory() }
