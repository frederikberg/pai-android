package com.frederikberg.pai.push

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.net.toUri
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.push.PushBackend
import com.frederikberg.pai.kit.push.PushNotice
import com.frederikberg.pai.kit.push.PushStatus
import com.frederikberg.pai.kit.session.Connection
import kotlinx.coroutines.launch
import org.unifiedpush.android.connector.UnifiedPush

private const val DISTRIBUTORS_URL = "https://unifiedpush.org/users/distributors/"

object PushTags {
    const val STATUS = "push-status"
    const val ENABLE = "push-enable"
    const val DISABLE = "push-disable"
    const val ALLOW = "push-allow"
    const val TEST = "push-test"
    const val GET_DISTRIBUTOR = "push-get-distributor"
}

/** What the section's buttons do; each is one tap. */
class PushSectionCallbacks(
    val onEnable: () -> Unit,
    val onDisable: () -> Unit,
    val onAllowSystem: () -> Unit,
    val onSendTest: () -> Unit,
    val onGetDistributor: () -> Unit,
    val onChooseDistributor: () -> Unit,
)

/**
 * This phone's notifications, as a section of the Notifications settings page: how they reach the
 * phone, whether they are on, and the one thing to do next. Asking Android for permission and choosing
 * a helper app need an activity, so those steps live here and hand back to the controller.
 */
@Composable
fun PushSettingsSection(
    graph: AppGraph,
    connection: Connection,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val control = graph.push.control
    val notifier = graph.push.notifier
    val status by control.status.collectAsState()
    val notice by control.notice.collectAsState()
    var systemAllowed by remember { mutableStateOf(notifier.isAllowed()) }
    var enableAfterPermission by remember { mutableStateOf(false) }

    LaunchedEffect(connection) { control.refresh() }
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { systemAllowed = notifier.isAllowed() }

    // Google's service needs no helper app; the helper-app path takes the saved one, else the system's default, which asks when there are several.
    fun chooseAndEnable() {
        val activity = context as? Activity
        if (activity == null || control.backend == PushBackend.Fcm) {
            scope.launch { control.enable() }
        } else {
            UnifiedPush.tryUseCurrentOrDefaultDistributor(activity) { chosen ->
                scope.launch { if (chosen) control.enable() else control.refresh() }
            }
        }
    }

    val permission =
        rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
            systemAllowed = notifier.isAllowed()
            if (enableAfterPermission && systemAllowed) chooseAndEnable()
            enableAfterPermission = false
        }

    PushSection(
        backend = control.backend,
        status = status,
        notice = notice,
        systemAllowed = systemAllowed,
        callbacks =
            PushSectionCallbacks(
                onEnable = {
                    if (notifier.needsPermissionRequest()) {
                        enableAfterPermission = true
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        chooseAndEnable()
                    }
                },
                onDisable = { scope.launch { control.disable() } },
                onAllowSystem = {
                    if (notifier.needsPermissionRequest()) {
                        permission.launch(Manifest.permission.POST_NOTIFICATIONS)
                    } else {
                        context.startActivity(
                            Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
                                .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName),
                        )
                    }
                },
                onSendTest = { scope.launch { control.sendTest() } },
                onGetDistributor = { context.startActivity(Intent(Intent.ACTION_VIEW, DISTRIBUTORS_URL.toUri())) },
                onChooseDistributor = {
                    (context as? Activity)?.let { activity ->
                        UnifiedPush.tryPickDistributor(
                            activity,
                        ) { chosen -> scope.launch { if (chosen) control.enable() } }
                    }
                },
            ),
        modifier = modifier,
    )
}

/** The section drawn from its state alone. */
@Composable
fun PushSection(
    backend: PushBackend,
    status: PushStatus,
    notice: PushNotice?,
    systemAllowed: Boolean,
    callbacks: PushSectionCallbacks,
    modifier: Modifier = Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.notifications_push_title), style = MaterialTheme.typography.titleMedium)
        val on = status is PushStatus.Registered || status == PushStatus.Registering
        // Without a helper app there is nothing to switch on yet; the hint below says what to install.
        val switchable =
            status != PushStatus.Loading && status != PushStatus.Registering && status != PushStatus.NoDistributor
        Row(
            Modifier
                .fillMaxWidth()
                .toggleable(
                    value = on,
                    enabled = switchable,
                    role = Role.Switch,
                    onValueChange = { if (it) callbacks.onEnable() else callbacks.onDisable() },
                ).testTag(if (on) PushTags.DISABLE else PushTags.ENABLE),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.notifications_push_switch), style = MaterialTheme.typography.bodyLarge)
                Text(
                    statusText(status),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.testTag(PushTags.STATUS),
                )
            }
            Switch(checked = on, onCheckedChange = null, enabled = switchable)
        }
        if (!systemAllowed && status !is PushStatus.Off && status != PushStatus.NoDistributor) {
            Text(
                stringResource(R.string.notifications_push_allow_system_hint),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = callbacks.onAllowSystem, modifier = Modifier.testTag(PushTags.ALLOW)) {
                Text(stringResource(R.string.notifications_push_allow_system))
            }
        }
        if (status == PushStatus.NoDistributor) {
            Text(
                stringResource(R.string.notifications_push_get_distributor_hint),
                style = MaterialTheme.typography.bodyMedium,
            )
            Button(onClick = callbacks.onGetDistributor, modifier = Modifier.testTag(PushTags.GET_DISTRIBUTOR)) {
                Text(stringResource(R.string.notifications_push_get_distributor))
            }
        }
        if (status is PushStatus.Registered) {
            OutlinedButton(onClick = callbacks.onSendTest, modifier = Modifier.testTag(PushTags.TEST)) {
                Text(stringResource(R.string.notifications_push_send_test))
            }
        }
        if (backend == PushBackend.UnifiedPush && (status is PushStatus.Registered || status is PushStatus.Failed)) {
            TextButton(onClick = callbacks.onChooseDistributor) {
                Text(stringResource(R.string.notifications_push_choose_distributor))
            }
        }
        notice?.let { Text(noticeText(it), style = MaterialTheme.typography.bodyMedium) }
        Text(
            stringResource(
                if (backend == PushBackend.Fcm) {
                    R.string.notifications_push_intro_google
                } else {
                    R.string.notifications_push_intro_helper
                },
            ),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun statusText(status: PushStatus): String =
    when (status) {
        PushStatus.Loading -> stringResource(R.string.notifications_push_status_loading)
        is PushStatus.LoadFailed -> stringResource(R.string.notifications_push_status_load_failed, status.message)
        PushStatus.NoDistributor -> stringResource(R.string.notifications_push_status_no_distributor)
        PushStatus.Off -> stringResource(R.string.notifications_push_status_off)
        PushStatus.Registering -> stringResource(R.string.notifications_push_status_registering)
        is PushStatus.Registered -> stringResource(R.string.notifications_push_status_registered)
        is PushStatus.Failed -> stringResource(R.string.notifications_push_status_failed, status.message)
    }

@Composable
private fun noticeText(notice: PushNotice): String =
    when (notice) {
        PushNotice.TestSent -> stringResource(R.string.notifications_push_test_sent)
        PushNotice.TestNotDelivered -> stringResource(R.string.notifications_push_test_not_delivered)
        is PushNotice.Error -> notice.message
    }
