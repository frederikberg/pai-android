package com.frederikberg.pai.e2e

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.e2e.ApiE2ERemote
import com.frederikberg.pai.kit.e2e.E2EStore
import com.frederikberg.pai.kit.e2e.InMemoryE2EVault
import com.frederikberg.pai.kit.e2e.SealedE2EVault
import com.frederikberg.pai.kit.live.healSignals
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.platform.AndroidKeystoreKey
import kotlinx.coroutines.launch

/**
 * The person's encryption key for [connection]. The phone's copy is sealed under the AndroidKeyStore in the
 * sign-in's own files, so a chosen sign-out or a sign-in as someone else removes it with the rest; a fixture
 * run keeps it in memory.
 */
fun AppGraph.e2eStore(connection: Connection): E2EStore =
    connectionStores.get(connection, E2EStore::class) { scope ->
        val vault =
            if (fixtureMode) {
                InMemoryE2EVault()
            } else {
                SealedE2EVault(
                    filesStore(connection, "e2e"),
                    AndroidKeystoreKey::get,
                )
            }
        E2EStore(ApiE2ERemote(connection.api), vault).also { store ->
            scope.launch {
                store.restore()
                store.load()
            }
            scope.launch { connection.healSignals().collect { store.load() } }
        }
    }
