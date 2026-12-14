package com.frederikberg.pai.alarm

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.alarm.AlarmTime
import java.time.ZoneId

object RingingTags {
    const val NAME = "ringing-name"
    const val TIME = "ringing-time"
    const val STOP = "ringing-stop"
}

/** A ringing alarm: its name, the time it was set for ([fireAt] once the app has read it) and a large Stop button. */
@Composable
fun RingingScreen(
    name: String?,
    fireAt: String?,
    zone: ZoneId,
    stopping: Boolean,
    onStop: () -> Unit,
) {
    Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.errorContainer) {
        Column(
            Modifier.fillMaxSize().padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(24.dp, Alignment.CenterVertically),
        ) {
            Text("⏰", style = MaterialTheme.typography.displayLarge)
            fireAt?.let {
                Text(
                    AlarmTime.clockText(AlarmTime.parse(it), zone),
                    style = MaterialTheme.typography.displayMedium,
                    modifier = Modifier.testTag(RingingTags.TIME),
                )
            }
            Text(
                name?.takeIf { it.isNotBlank() } ?: stringResource(R.string.places_alarm_default_name),
                style = MaterialTheme.typography.headlineMedium,
                textAlign = TextAlign.Center,
                modifier = Modifier.testTag(RingingTags.NAME),
            )
            Button(
                onClick = onStop,
                enabled = !stopping,
                modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).testTag(RingingTags.STOP),
            ) {
                Text(stringResource(R.string.places_alarm_stop), style = MaterialTheme.typography.headlineSmall)
            }
        }
    }
}
