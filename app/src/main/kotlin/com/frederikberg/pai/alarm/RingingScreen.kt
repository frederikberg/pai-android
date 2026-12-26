package com.frederikberg.pai.alarm

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.alarm.AlarmStore
import com.frederikberg.pai.kit.alarm.AlarmTime
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiTheme
import com.frederikberg.pai.ui.theme.PaiType
import java.time.ZoneId

private const val LINE = 1.15f

object RingingTags {
    const val NAME = "ringing-name"
    const val TIME = "ringing-time"
    const val STOP = "ringing-stop"
    const val SNOOZE = "ringing-snooze"
}

/**
 * A ringing alarm: its name, the time it was set for ([fireAt] once the app has read it), a large Stop button and,
 * where the alarm can be armed again ([onSnooze]), Snooze. Nothing pulses: the sound and vibration say that it rings.
 */
@Composable
fun RingingScreen(
    name: String?,
    fireAt: String?,
    zone: ZoneId,
    stopping: Boolean,
    onStop: () -> Unit,
    onSnooze: (() -> Unit)? = null,
) {
    // Dark whatever the phone is set to: an alarm mostly rings in a dark room.
    PaiTheme(darkTheme = true) { Ringing(name, fireAt, zone, stopping, onStop, onSnooze) }
}

@Composable
private fun Ringing(
    name: String?,
    fireAt: String?,
    zone: ZoneId,
    stopping: Boolean,
    onStop: () -> Unit,
    onSnooze: (() -> Unit)?,
) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxSize()
            .background(PaiColors.current.bg)
            .safeDrawingPadding()
            .verticalScroll(rememberScrollState())
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
    ) {
        Text(
            name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.places_alarm_default_name),
            style = PaiType.headline,
            color = PaiColors.current.on,
            textAlign = TextAlign.Center,
            modifier = Modifier.testTag(RingingTags.NAME),
        )
        fireAt?.let {
            // Large by itself: it does not grow with the phone's text size, which would break it in two.
            val huge = with(LocalDensity.current) { 64.dp.toSp() }
            Text(
                PaiTime.clock(context, AlarmTime.parse(it), zone),
                style = PaiType.display.copy(fontSize = huge, lineHeight = huge * LINE, fontFeatureSettings = "tnum"),
                textAlign = TextAlign.Center,
                maxLines = 1,
                softWrap = false,
                color = PaiColors.current.on,
                modifier = Modifier.testTag(RingingTags.TIME),
            )
        }
        PaiButton(
            stringResource(R.string.places_alarm_stop),
            onStop,
            Modifier
                .padding(top = 32.dp)
                .fillMaxWidth()
                .heightIn(min = 64.dp)
                .testTag(RingingTags.STOP),
            enabled = !stopping,
        )
        if (onSnooze != null) {
            PaiButton(
                stringResource(R.string.places_alarm_snooze, AlarmStore.SNOOZE_MINUTES),
                onSnooze,
                Modifier.fillMaxWidth().testTag(RingingTags.SNOOZE),
                PaiButtonStyle.Tonal,
                enabled = !stopping,
            )
        }
    }
}
