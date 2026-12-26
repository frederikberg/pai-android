package com.frederikberg.pai.push

import android.Manifest
import android.app.Activity
import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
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
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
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
    const val HOW = "push-how"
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
    val on = status is PushStatus.Registered || status == PushStatus.Registering
    // Without a helper app there is nothing to switch on yet; the hint below says what to install.
    val switchable =
        status != PushStatus.Loading && status != PushStatus.Registering && status != PushStatus.NoDistributor
    Column(modifier, verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SectionLabel(stringResource(R.string.notifications_push_title), inset = 4.dp)
        PaiGroup {
            Column(Modifier.testTag(PushTags.STATUS)) {
                PaiSwitchRow(
                    title = stringResource(R.string.notifications_push_switch),
                    checked = on,
                    onChange = { if (it) callbacks.onEnable() else callbacks.onDisable() },
                    second = statusText(status),
                    enabled = switchable,
                    modifier = Modifier.testTag(if (on) PushTags.DISABLE else PushTags.ENABLE),
                )
            }
        }
        if (!systemAllowed && status !is PushStatus.Off && status != PushStatus.NoDistributor) {
            NoticeCard(
                stringResource(R.string.notifications_push_allow_system_hint),
                hue = PaiHue.Amber,
            )
            PaiButton(
                stringResource(R.string.notifications_push_allow_system),
                callbacks.onAllowSystem,
                Modifier.testTag(PushTags.ALLOW),
            )
        }
        if (status == PushStatus.NoDistributor) {
            NoticeCard(stringResource(R.string.notifications_push_get_distributor_hint), hue = PaiHue.Amber)
            PaiButton(
                stringResource(R.string.notifications_push_get_distributor),
                callbacks.onGetDistributor,
                Modifier.testTag(PushTags.GET_DISTRIBUTOR),
            )
        }
        if (status is PushStatus.Registered) {
            PaiButton(
                stringResource(R.string.notifications_push_send_test),
                callbacks.onSendTest,
                Modifier.testTag(PushTags.TEST),
                style = PaiButtonStyle.Soft,
            )
        }
        if (backend == PushBackend.UnifiedPush && (status is PushStatus.Registered || status is PushStatus.Failed)) {
            PaiButton(
                stringResource(R.string.notifications_push_choose_distributor),
                callbacks.onChooseDistributor,
                style = PaiButtonStyle.Text,
            )
        }
        notice?.let {
            Text(noticeText(it), style = PaiType.body2, color = PaiColors.current.on, modifier = Modifier.padding(4.dp))
        }
        HowTheyArrive(backend)
    }
}

/** How notifications travel, one tap away for who wants to know. */
@Composable
private fun HowTheyArrive(backend: PushBackend) {
    var open by rememberSaveable { mutableStateOf(false) }
    PaiGroup {
        Column {
            PaiRow(
                title = stringResource(R.string.notifications_push_how),
                modifier = Modifier.testTag(PushTags.HOW),
                opens = RowOpens.Here(open),
                onClick = { open = !open },
            )
            if (open) {
                Text(
                    stringResource(
                        if (backend == PushBackend.Fcm) {
                            R.string.notifications_push_intro_google
                        } else {
                            R.string.notifications_push_intro_helper
                        },
                    ),
                    style = PaiType.body2,
                    color = PaiColors.current.on2,
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                )
            }
        }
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
