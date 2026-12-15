package com.frederikberg.pai.push

import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.api.getAlarms
import com.frederikberg.pai.kit.api.getNotificationKinds
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.push.InMemoryPushOptOut
import com.frederikberg.pai.kit.push.InMemoryPushRecordStore
import com.frederikberg.pai.kit.push.NativePushController
import com.frederikberg.pai.kit.push.NoPushPlatform
import com.frederikberg.pai.kit.push.PushBackend
import com.frederikberg.pai.kit.push.PushBackendChoice
import com.frederikberg.pai.kit.push.PushControl
import com.frederikberg.pai.kit.push.PushController
import com.frederikberg.pai.kit.push.PushRegistrar
import com.frederikberg.pai.kit.push.PushRelayClient
import com.frederikberg.pai.kit.push.PushSession
import com.frederikberg.pai.kit.push.SealedFileNativePushRecordStore
import com.frederikberg.pai.kit.push.TrayActions
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.session.SessionState
import com.frederikberg.pai.platform.AndroidKeystoreKey
import com.frederikberg.pai.platform.DeviceNames
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import java.io.File

/**
 * Everything the app holds for notifications, built once with the graph by [createPush]: which way
 * pushes reach this phone ([control], the same interface for both), the backend's own controller for
 * the service that receives on it ([native] or [unifiedPush]), the tray ([notifier]), and what to undo
 * on the server at sign-out ([deviceCleanup], read while the credential still works).
 */
class PushWiring(
    val control: PushControl,
    val native: NativePushController?,
    val unifiedPush: PushController?,
    val notifier: PushNotifier,
    private val connection: () -> Connection?,
) {
    val deviceCleanup: suspend (ApiClient) -> Unit get() = control.ownSubscriptionRemoval()

    /** What a tray notification's Reply and Mark read do, with the signed-in client of the moment. */
    val trayActions: TrayActions = TrayActions({ connection()?.api })

    /** Whether an alarm still rings, read from the server; null when that cannot be told now. */
    suspend fun alarmsRinging(): Boolean? {
        val api = connection()?.api ?: return null
        return try {
            api.getAlarms().ringing.isNotEmpty()
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiError) {
            null
        }
    }
}

/**
 * Builds the push wiring of [graph]. Google's path when the build carries Firebase's configuration and
 * the phone has Google Play services, the helper-app path otherwise; a fixture run talks to neither.
 * While someone is signed in, the registration is kept current and the channels follow the server's
 * kinds; a sign-out forgets the registration and takes the account's notifications off the screen.
 */
fun createPush(graph: AppGraph): PushWiring {
    val context = graph.appContext
    val notifier = PushNotifier(context)
    val connection = { (graph.session.state.value as? SessionState.SignedIn)?.connection }
    val session = { connection()?.let { PushSession(it.api, it.serverUrl) } }
    val label = DeviceNames.of(context)
    if (graph.fixtureMode) {
        val fixture =
            PushController(
                PushRegistrar(InMemoryPushRecordStore()),
                NoPushPlatform,
                session,
                InMemoryPushOptOut(),
                label,
            )
        return PushWiring(fixture, null, fixture, notifier, connection)
    }
    val prefs = graph.prefs("push")
    val optOut = PushOptOutPreference(prefs)
    val helperApp = PushRegistrar(PushRecordPreferences(prefs))
    val backend = PushBackendChoice.decide(FcmAvailability.configured(context), FcmAvailability.playServices(context))
    val wiring =
        when (backend) {
            PushBackend.Fcm -> {
                val native =
                    NativePushController(
                        relay = PushRelayClient(graph.httpClient),
                        fcm = FirebaseFcmPlatform(),
                        records =
                            SealedFileNativePushRecordStore(
                                File(context.filesDir, "push-native.bin"),
                                AndroidKeystoreKey::get,
                            ),
                        helperApp = UnifiedPushHelperAppCleanup(context, helperApp),
                        session = session,
                        optOut = optOut,
                        notificationsAllowed = notifier::isAllowed,
                        label = label,
                    )
                RelayRenewalWorker.schedule(context)
                PushWiring(native, native, null, notifier, connection)
            }
            PushBackend.UnifiedPush -> {
                val unifiedPush = PushController(helperApp, UnifiedPushPlatform(context), session, optOut, label)
                PushWiring(unifiedPush, null, unifiedPush, notifier, connection)
            }
        }
    graph.appScope.launch {
        var signedIn = false
        graph.session.state.collect { state ->
            when (state) {
                is SessionState.SignedIn -> {
                    signedIn = true
                    syncChannels(state.connection, notifier)
                    wiring.control.refresh()
                    wiring.control.loadDevice()
                }
                is SessionState.SignedOut -> {
                    if (signedIn) {
                        wiring.control.onSignedOut()
                        notifier.cancelAll()
                    }
                    signedIn = false
                }
            }
        }
    }
    return wiring
}

private suspend fun syncChannels(
    connection: Connection,
    notifier: PushNotifier,
) {
    try {
        notifier.syncChannels(connection.api.getNotificationKinds())
    } catch (e: CancellationException) {
        throw e
    } catch (_: ApiError) {
        // The channels stay as they were; a push of a kind without one files it under its id.
    }
}
