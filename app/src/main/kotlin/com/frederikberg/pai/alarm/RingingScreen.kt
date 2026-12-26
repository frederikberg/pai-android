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
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.alarm.AlarmStore
import com.frederikberg.pai.kit.alarm.AlarmTime
import com.frederikberg.pai.ui.kit.IconSquare
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiTheme
import com.frederikberg.pai.ui.theme.PaiType
import java.time.ZoneId

private const val LINE = 1.15f

object RingingTags {
    const val NAME = "ringing-name"
    const val TIME = "ringing-time"
    const val STOP = "ringing-stop"
    const val SNOOZE = "ringing-snooze"
    const val ACTING = "ringing-acting"
}

/** What the person pressed on a ringing alarm and is still on its way. */
enum class RingAct { Stop, Snooze }

/**
 * A ringing alarm: its name, the time it was set for ([fireAt] once the app has read it), a large Stop button and,
 * where the alarm can be armed again ([onSnooze]), Snooze. Read half asleep: the two buttons stand at the bottom
 * under the thumb whatever the text size, and a press says in words what is happening ([acting]). Nothing pulses:
 * the sound and vibration say that it rings.
 */
@Composable
fun RingingScreen(
    name: String?,
    fireAt: String?,
    zone: ZoneId,
    acting: RingAct?,
    onStop: () -> Unit,
    onSnooze: (() -> Unit)? = null,
) {
    // Dark whatever the phone is set to: an alarm mostly rings in a dark room.
    PaiTheme(darkTheme = true) { Ringing(name, fireAt, zone, acting, onStop, onSnooze) }
}

@Composable
private fun Ringing(
    name: String?,
    fireAt: String?,
    zone: ZoneId,
    acting: RingAct?,
    onStop: () -> Unit,
    onSnooze: (() -> Unit)?,
) {
    val context = LocalContext.current
    Column(
        Modifier
            .fillMaxSize()
            .background(PaiColors.current.bg)
            .safeDrawingPadding()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .verticalScroll(rememberScrollState()),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(16.dp, Alignment.CenterVertically),
        ) {
            IconSquare(Sign.Alarm.filled, PaiHue.Amber, size = 96.dp)
            Text(
                name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.places_alarm_default_name),
                style = PaiType.display,
                color = PaiColors.current.on,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag(RingingTags.NAME),
            )
            fireAt?.let {
                // Large by itself: it does not grow with the phone's text size, which would break it in two.
                val huge = with(LocalDensity.current) { 72.dp.toSp() }
                Text(
                    PaiTime.clock(context, AlarmTime.parse(it), zone),
                    style =
                        PaiType.display.copy(fontSize = huge, lineHeight = huge * LINE, fontFeatureSettings = "tnum"),
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    softWrap = false,
                    color = PaiColors.current.on,
                    modifier = Modifier.testTag(RingingTags.TIME),
                )
            }
            acting?.let {
                Text(
                    stringResource(
                        if (it == RingAct.Stop) R.string.places_alarm_stopping else R.string.places_alarm_snoozing,
                    ),
                    style = PaiType.title,
                    color = PaiColors.current.amber.text,
                    modifier = Modifier.testTag(RingingTags.ACTING).semantics { liveRegion = LiveRegionMode.Polite },
                )
            }
        }
        PaiButton(
            stringResource(R.string.places_alarm_stop),
            onStop,
            Modifier
                .fillMaxWidth()
                .heightIn(min = 96.dp)
                .testTag(RingingTags.STOP),
            enabled = acting == null,
            textStyle = PaiType.display,
        )
        if (onSnooze != null) {
            PaiButton(
                stringResource(R.string.places_alarm_snooze, AlarmStore.SNOOZE_MINUTES),
                onSnooze,
                Modifier.fillMaxWidth().heightIn(min = 72.dp).testTag(RingingTags.SNOOZE),
                PaiButtonStyle.Tonal,
                enabled = acting == null,
                textStyle = PaiType.headline,
            )
        }
    }
}
