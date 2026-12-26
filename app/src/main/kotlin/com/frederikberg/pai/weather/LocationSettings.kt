package com.frederikberg.pai.weather

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.weather.LocationDevice
import com.frederikberg.pai.kit.weather.LocationDeviceState
import com.frederikberg.pai.kit.weather.WeatherPresenter
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.OffsetDateTime
import java.time.ZoneId

object LocationTags {
    const val NONE = "location-none"
    const val ALLOW = "location-allow"
    const val STORED = "location-stored"

    fun device(id: String) = "location-device-$id"
}

/**
 * The Location page: which of the person's devices tells PAI where they are, and the latest position
 * kept for the weather. [permitted] is whether this phone may read its approximate position; while this phone is
 * the picked one and it may not, [onAllow] asks.
 */
@Composable
fun LocationSettingsScreen(
    state: LocationDeviceState,
    now: Instant,
    zone: ZoneId,
    permitted: Boolean,
    onPick: (LocationDevice?) -> Unit,
    onAllow: () -> Unit,
    onBack: () -> Unit,
) {
    PaiScaffold(topBar = { PushedBar(stringResource(R.string.places_location_title), onBack) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.places_location_text), style = PaiType.body, color = PaiColors.current.on2)
            if (state.loaded) {
                PaiGroup(Modifier.selectableGroup()) {
                    DeviceRow(
                        label = stringResource(R.string.places_location_none),
                        detail = null,
                        selected = state.pickedId == null,
                        tag = LocationTags.NONE,
                        onClick = { onPick(null) },
                    )
                    state.devices.forEach { device ->
                        val label =
                            if (device.thisPhone) {
                                stringResource(R.string.places_location_this_phone, device.label)
                            } else {
                                device.label
                            }
                        DeviceRow(
                            label = label,
                            detail =
                                stringResource(
                                    R.string.places_location_last_used,
                                    presenter(now, zone).age(instant(device.lastSeenAt)),
                                ),
                            selected = state.pickedId == device.id,
                            tag = LocationTags.device(device.id),
                            onClick = { onPick(device) },
                        )
                    }
                }
                if (state.thisPhoneReports && !permitted) {
                    NoticeCard(
                        stringResource(R.string.places_location_permission_off),
                        Modifier.testTag(LocationTags.ALLOW),
                        action = NoticeAction(stringResource(R.string.places_location_allow), onAllow),
                    )
                }
                Text(
                    stored(state, now, zone),
                    style = PaiType.body2,
                    color = PaiColors.current.on2,
                    modifier = Modifier.fillMaxWidth().testTag(LocationTags.STORED),
                )
            } else {
                LoadingText()
            }
        }
    }
}

@Composable
private fun stored(
    state: LocationDeviceState,
    now: Instant,
    zone: ZoneId,
): String {
    val location = state.stored ?: return stringResource(R.string.places_location_stored_none)
    val where = location.place?.takeIf { it.isNotEmpty() } ?: stringResource(R.string.places_location_stored_unnamed)
    return stringResource(
        R.string.places_location_stored,
        where,
        presenter(now, zone).age(instant(location.recordedAt)),
    )
}

@Composable
private fun DeviceRow(
    label: String,
    detail: String?,
    selected: Boolean,
    tag: String,
    onClick: () -> Unit,
) {
    PaiRow(
        title = label,
        second = detail,
        leading = { PaiRadio(selected) },
        modifier =
            Modifier
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .testTag(tag),
    )
}

@Composable
private fun presenter(
    now: Instant,
    zone: ZoneId,
) = WeatherPresenter(now, zone, PaiTime.clockWords(LocalContext.current, zone))

private fun instant(text: String): Instant = OffsetDateTime.parse(text).toInstant()

/** The Location page wired to the connection's stores. */
@Composable
fun LocationSettingsRoute(
    graph: AppGraph,
    connection: Connection,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val devices = remember(graph, connection) { graph.locationDevices(connection) }
    val state by devices.state.collectAsState()
    val scope = rememberCoroutineScope()
    var permitted by remember { mutableStateOf(AndroidPositionProvider.isPermitted(context)) }
    val request =
        rememberLauncherForActivityResult(
            ActivityResultContracts.RequestPermission(),
        ) { granted -> permitted = granted }
    LaunchedEffect(devices) { devices.load() }
    LaunchedEffect(state.error) {
        state.error?.let {
            graph.notices.show(it)
            devices.errorShown()
        }
    }
    LocationSettingsScreen(
        state = state,
        now = Instant.now(),
        zone = ZoneId.systemDefault(),
        permitted = permitted,
        onPick = { device ->
            scope.launch {
                val done = devices.pick(device?.id)
                if (done &&
                    device?.thisPhone == true &&
                    !permitted
                ) {
                    request.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION)
                }
            }
        },
        onAllow = { request.launch(android.Manifest.permission.ACCESS_COARSE_LOCATION) },
        onBack = onBack,
    )
}
