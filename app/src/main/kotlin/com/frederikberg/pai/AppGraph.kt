package com.frederikberg.pai

import android.content.Context
import android.content.SharedPreferences
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.kit.auth.AuthMode
import com.frederikberg.pai.kit.auth.InMemoryTokenStore
import com.frederikberg.pai.kit.auth.OidcTokens
import com.frederikberg.pai.kit.auth.SealedFileTokenStore
import com.frederikberg.pai.kit.cache.DiskStore
import com.frederikberg.pai.kit.cache.FileDiskStore
import com.frederikberg.pai.kit.cache.InMemoryDiskStore
import com.frederikberg.pai.kit.composer.ComposerHub
import com.frederikberg.pai.kit.fixtures.FixtureScenario
import com.frederikberg.pai.kit.fixtures.FixtureWorld
import com.frederikberg.pai.kit.fixtures.Fixtures
import com.frederikberg.pai.kit.live.AppLifecycle
import com.frederikberg.pai.kit.nav.DeepLinkInbox
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.session.ConnectionStores
import com.frederikberg.pai.kit.session.KeptWork
import com.frederikberg.pai.kit.session.PaiEnvironment
import com.frederikberg.pai.kit.session.SessionController
import com.frederikberg.pai.kit.session.SessionState
import com.frederikberg.pai.platform.AlwaysOnline
import com.frederikberg.pai.platform.AndroidConnectivity
import com.frederikberg.pai.platform.AndroidKeystoreKey
import com.frederikberg.pai.platform.AppPreferences
import com.frederikberg.pai.platform.DeviceNames
import com.frederikberg.pai.push.PushWiring
import com.frederikberg.pai.push.createPush
import com.frederikberg.pai.ui.Notices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import timber.log.Timber
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.atomic.AtomicReference

/**
 * Constructor wiring for everything the screens share. Nothing is injected by a framework: a
 * dependency is a property here, built in [create], and passed down by hand. An area reaches its own
 * stores through extension functions in its own `<Area>Access.kt`, so it never edits this class.
 */
class AppGraph private constructor(
    /** The application's context: outlives every screen. */
    val appContext: Context,
    /** True when requests are answered from canned data instead of a server. */
    val fixtureMode: Boolean,
    /** True when the session streams are opened: against a server, or canned data that serves one. */
    val sessionStreams: Boolean,
    val json: Json,
    val httpClient: OkHttpClient,
    /** Outlives every screen: the live streams, token renewal and the browser leg of sign-in run here. */
    val appScope: CoroutineScope,
    val preferences: AppPreferences,
    val session: SessionController,
    /** Stores kept for as long as one sign-in lasts. */
    val connectionStores: ConnectionStores,
    /** Whether the app is on screen; the activity reports it. */
    val lifecycle: AppLifecycle,
    /** Places asked for from outside the navigation: a link the app was opened with, a tapped notification. */
    val deepLinks: DeepLinkInbox,
    /** Words for the person, drawn over any screen. */
    val notices: Notices,
    /** Unsent messages and drafts a server-ended sign-out left on the phone. */
    val keptWork: KeptWork,
    private val storeRoots: StoreRoots,
) {
    /** How this phone receives notifications, built once with the graph. */
    val push: PushWiring by lazy { createPush(this) }

    /**
     * Where [connection]'s server keeps what the server does not have yet: an unsent message, draft
     * text, a staged attachment. Under the app's files, which the system never empties; [area] names
     * the part of the app, one directory each.
     */
    fun filesStore(
        connection: Connection,
        area: String,
    ): DiskStore = store(connection, area, storeRoots.files)

    /**
     * Where [connection]'s server's data is copied for a cold start and for offline: the first page
     * of a list, a transcript's tail. Under the app's cache, which the system may empty; every copy is
     * replaced by the first good read.
     */
    fun cacheStore(
        connection: Connection,
        area: String,
    ): DiskStore = store(connection, area, storeRoots.cache)

    /** A preferences file of the app's own, [name] per area; a fixture run has its own files. */
    fun prefs(name: String): SharedPreferences =
        appContext.getSharedPreferences(
            if (fixtureMode) "pai_fixture_$name" else "pai_$name",
            Context.MODE_PRIVATE,
        )

    /** A fixture run keeps nothing on the device: its stores live in memory for as long as the connection. */
    private fun store(
        connection: Connection,
        area: String,
        root: File,
    ): DiskStore {
        DiskStore.requireName(area)
        return connectionStores.get(connection, "disk:${root.path}:$area") {
            if (fixtureMode) InMemoryDiskStore() else fileStore(root, connection.serverUrl, area)
        }
    }

    /** The two directories every per-server store lives under. */
    private class StoreRoots(
        val files: File,
        val cache: File,
    )

    companion object {
        /** The fixture session's server; nothing listens there, the interceptor answers first. */
        private const val FIXTURE_SERVER = "https://fixture.invalid"

        /** The documents of [area] under [root] for one server. */
        private fun fileStore(
            root: File,
            serverUrl: String,
            area: String,
        ) = FileDiskStore(File(File(root, serverDirectory(serverUrl)), area))

        private fun keptStore(
            fixtureMode: Boolean,
            root: File,
            serverUrl: String,
            area: String,
        ): DiskStore = if (fixtureMode) InMemoryDiskStore() else fileStore(root, serverUrl, area)

        private val FIXTURE_TOKENS = OidcTokens(accessToken = "fixture", issuer = FIXTURE_SERVER, clientId = "fixture")

        fun create(
            context: Context,
            fixtureMode: Boolean,
            scenario: FixtureScenario = FixtureScenario.Normal,
        ): AppGraph {
            val sampleNetwork =
                when (scenario) {
                    FixtureScenario.Offline -> NeverOnline
                    FixtureScenario.PhoneNetwork -> AndroidConnectivity(context)
                    else -> AlwaysOnline
                }
            val client =
                OkHttpClient
                    .Builder()
                    .apply {
                        if (fixtureMode) {
                            val world = FixtureWorld(scenario = scenario) { sampleNetwork.isOnline }
                            addInterceptor(Fixtures.interceptor(world))
                        }
                    }.build()
            val preferences = AppPreferences(context, fixtureMode)
            val deviceName = DeviceNames.of(context)
            val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
            val roots = StoreRoots(File(context.filesDir, "stores"), File(context.cacheDir, "stores"))
            // The session's sign-out asks the push wiring what to undo, and the push wiring is built from the graph,
            // which needs the session first.
            val built = AtomicReference<AppGraph?>(null)
            val deviceCleanup: () -> suspend (ApiClient) -> Unit = { built.get()?.push?.deviceCleanup ?: { _ -> } }
            val serverUrl = if (fixtureMode) FIXTURE_SERVER else PaiEnvironment.production.serverUrl
            val keptWork =
                KeptWork(
                    files = keptStore(fixtureMode, roots.files, serverUrl, ComposerHub.FILES_AREA),
                    ownerRecord = keptStore(fixtureMode, roots.files, serverUrl, "owner"),
                    discardAll = {
                        roots.files.deleteRecursively()
                        // The only text kept in preferences is the feedback a person typed in a session.
                        built
                            .get()
                            ?.prefs("transcript")
                            ?.edit()
                            ?.clear()
                            ?.apply()
                    },
                )
            val session =
                if (fixtureMode) {
                    SessionController(
                        scope,
                        client,
                        InMemoryTokenStore(AuthMode.Oidc(FIXTURE_TOKENS)),
                        PaiEnvironment.production.copy(serverUrl = FIXTURE_SERVER),
                        sampleNetwork,
                        deviceName,
                        deviceCleanup,
                        keptWork,
                        liveUpdates = false,
                        revokesAtProvider = false,
                    )
                } else {
                    SessionController(
                        scope,
                        client,
                        SealedFileTokenStore(File(context.filesDir, "auth.bin"), AndroidKeystoreKey::get),
                        PaiEnvironment.production,
                        AndroidConnectivity(context),
                        deviceName,
                        deviceCleanup,
                        keptWork,
                    )
                }
            session.restore()
            val graph =
                AppGraph(
                    context.applicationContext,
                    fixtureMode,
                    !fixtureMode || scenario == FixtureScenario.Working,
                    ContractJson,
                    client,
                    scope,
                    preferences,
                    session,
                    // Copies of server data never outlast a sign-out; what the person wrote and has not sent stays
                    // when the server ended the sign-in, and goes when the person chose it.
                    ConnectionStores(scope, session.state) { rejected ->
                        roots.cache.deleteRecursively()
                        if (rejected) keptWork.countWaiting() else keptWork.discard()
                    },
                    AppLifecycle(),
                    DeepLinkInbox(),
                    Notices(),
                    keptWork,
                    roots,
                )
            built.set(graph)
            // Work kept by an earlier run is told about on the sign-in screen as well.
            if (session.state.value is SessionState.SignedOut) scope.launch { keptWork.countWaiting() }
            graph.push
            Timber.i("app graph created, fixtureMode=%s", fixtureMode)
            return graph
        }
    }
}

/** One directory name per server, so two servers never share a stored document. */
internal fun serverDirectory(serverUrl: String): String =
    MessageDigest
        .getInstance("SHA-256")
        .digest(serverUrl.trim().lowercase().toByteArray())
        .take(8)
        .joinToString("") { "%02x".format(it) }
