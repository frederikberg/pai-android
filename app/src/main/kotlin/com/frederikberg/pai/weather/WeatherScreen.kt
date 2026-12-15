package com.frederikberg.pai.weather

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.WeatherIntensity
import com.frederikberg.pai.contract.WeatherReason
import com.frederikberg.pai.contract.WeatherSymbol
import com.frederikberg.pai.contract.WeatherVerdict
import com.frederikberg.pai.kit.weather.UvBand
import com.frederikberg.pai.kit.weather.WeatherDayRow
import com.frederikberg.pai.kit.weather.WeatherPresenter
import com.frederikberg.pai.kit.weather.WeatherRow
import com.frederikberg.pai.kit.weather.WeatherStripBar
import com.frederikberg.pai.kit.weather.WeatherSummary
import com.frederikberg.pai.kit.weather.WeatherTemperatureBar
import com.frederikberg.pai.kit.weather.WeatherUiState
import com.frederikberg.pai.kit.weather.WeatherUvPanel
import com.frederikberg.pai.ui.AppHeaderActions
import com.frederikberg.pai.ui.theme.PaiColors
import java.time.Instant
import java.time.ZoneId

object WeatherTags {
    const val NOW = "weather-now"
    const val LATER = "weather-later"
    const val SUMMARY = "weather-summary"
    const val STALE = "weather-stale"
    const val FOOTER = "weather-footer"
    const val SHARE = "weather-share"
    const val RETRY = "weather-retry"
    const val STRIP = "weather-strip"
    const val TEMPERATURE = "weather-temperature"
    const val UV = "weather-uv"
    const val RADAR = "weather-radar"

    fun day(date: String) = "weather-day-$date"
}

/**
 * The Weather app: two calm rows answering "rain pants now?" (next hour, radar) and "pack them?"
 * (next twelve hours), the forecast around them, and a footer saying where, how fresh the position
 * is and whose data this is. An answer a refresh could not replace stays under a line saying since
 * when. [onShare] asks for the phone's position, offered while the server has none.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeatherScreen(
    state: WeatherUiState,
    now: Instant,
    zone: ZoneId,
    onShare: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(stringResource(R.string.app_weather)) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
                actions = { AppHeaderActions() },
            )
        },
    ) { padding ->
        val weather = state.weather
        val presenter = remember(now, zone) { WeatherPresenter(now, zone) }
        Box(Modifier.fillMaxSize().padding(padding)) {
            when {
                weather != null ->
                    Column(
                        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(24.dp),
                        verticalArrangement = Arrangement.spacedBy(24.dp),
                    ) {
                        state.staleSince?.let {
                            Text(
                                presenter.staleNote(it),
                                color = PaiColors.roles.warn,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.testTag(WeatherTags.STALE),
                            )
                        }
                        val summary = presenter.summary(weather.conditions)
                        if (summary != null) {
                            Summary(summary)
                        } else {
                            presenter.forecastNote(weather.conditions)?.let {
                                Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                        RainRow(
                            stringResource(R.string.places_weather_now),
                            presenter.nowRow(weather.now),
                            WeatherTags.NOW,
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            RainRow(
                                stringResource(R.string.places_weather_later),
                                presenter.laterRow(weather.later),
                                WeatherTags.LATER,
                            )
                            presenter.strip(weather.later).takeIf { it.isNotEmpty() }?.let { Strip(it) }
                        }
                        presenter
                            .temperatureBars(
                                weather.conditions,
                            ).takeIf { it.isNotEmpty() }
                            ?.let { Temperatures(it) }
                        presenter.uv(weather.conditions)?.let { Uv(it) }
                        presenter.days(weather.conditions).takeIf { it.isNotEmpty() }?.let { Days(it) }
                        state.radarPicture?.let { Radar(it) }
                        if (weather.now.reason == WeatherReason.NoLocation) ShareCard(onShare)
                        Text(
                            presenter.footer(weather),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.testTag(WeatherTags.FOOTER),
                        )
                    }
                state.loading ->
                    Text(stringResource(R.string.places_loading), Modifier.align(Alignment.Center))
                else ->
                    Column(
                        Modifier.align(Alignment.Center).padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(stringResource(R.string.places_weather_failed), textAlign = TextAlign.Center)
                        Button(onClick = onRetry, modifier = Modifier.testTag(WeatherTags.RETRY)) {
                            Text(stringResource(R.string.places_weather_retry))
                        }
                    }
            }
        }
    }
}

@Composable
private fun ShareCard(onShare: () -> Unit) {
    Card(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(R.string.places_weather_position_title), style = MaterialTheme.typography.titleMedium)
            Text(stringResource(R.string.places_weather_position_text), style = MaterialTheme.typography.bodyMedium)
            Button(onClick = onShare, modifier = Modifier.testTag(WeatherTags.SHARE)) {
                Text(stringResource(R.string.places_weather_position_share))
            }
        }
    }
}

@Composable
private fun SectionTitle(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun RainRow(
    title: String,
    row: WeatherRow,
    tag: String,
) {
    val tint =
        when (row.verdict) {
            WeatherVerdict.Rain -> MaterialTheme.colorScheme.primary
            WeatherVerdict.Maybe -> PaiColors.roles.warn
            else -> MaterialTheme.colorScheme.onSurface
        }
    Column(Modifier.testTag(tag), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(title)
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(row.value, fontSize = 34.sp, fontWeight = FontWeight.SemiBold, color = tint)
            row.detail?.let { Text("· $it", style = MaterialTheme.typography.titleMedium) }
        }
        row.caption?.let {
            Text(it, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun skyMark(
    symbol: WeatherSymbol,
    night: Boolean,
): String =
    when (symbol) {
        WeatherSymbol.Clear -> if (night) "🌙" else "☀️"
        WeatherSymbol.Partly -> if (night) "☁️" else "⛅"
        WeatherSymbol.Fog -> "🌫️"
        WeatherSymbol.Rain -> "🌧️"
        WeatherSymbol.Sleet -> "🌨️"
        WeatherSymbol.Snow -> "❄️"
        WeatherSymbol.Thunder -> "⛈️"
        else -> "☁️"
    }

@Composable
private fun Sky(
    symbol: WeatherSymbol,
    night: Boolean,
    size: Int,
) {
    val word = WeatherPresenter(Instant.EPOCH, ZoneId.of("UTC")).skyWord(symbol, night)
    Text(skyMark(symbol, night), fontSize = size.sp, modifier = Modifier.semantics { contentDescription = word })
}

@Composable
private fun Summary(summary: WeatherSummary) {
    Row(
        Modifier.testTag(WeatherTags.SUMMARY),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Sky(summary.symbol, summary.night, 44)
        summary.temperature?.let { Text(it, fontSize = 34.sp, fontWeight = FontWeight.SemiBold) }
        Column {
            Text(summary.sky, style = MaterialTheme.typography.titleMedium)
            Text(
                summary.span,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

private val BAR_HEIGHT = 48.dp

@Composable
private fun Strip(bars: List<WeatherStripBar>) {
    Column(Modifier.testTag(WeatherTags.STRIP)) {
        Row(
            Modifier.fillMaxWidth().height(BAR_HEIGHT),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            bars.forEach { bar ->
                val alpha =
                    when (bar.intensity) {
                        WeatherIntensity.Heavy -> 1f
                        WeatherIntensity.Moderate -> 0.75f
                        WeatherIntensity.Light -> 0.5f
                        else -> 0.2f
                    }
                Box(
                    Modifier
                        .weight(1f)
                        .height(maxOf(2.dp, BAR_HEIGHT * (bar.chance.coerceIn(0, 100) / 100f)))
                        .alpha(alpha)
                        .background(PaiColors.roles.dotWorking, RoundedCornerShape(2.dp)),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            bars.forEach { bar -> HourLabel(bar.label, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun HourLabel(
    text: String?,
    modifier: Modifier,
) {
    Box(modifier) {
        if (text != null) {
            Text(
                text,
                fontSize = 11.sp,
                maxLines = 1,
                softWrap = false,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun Temperatures(bars: List<WeatherTemperatureBar>) {
    Column(Modifier.testTag(WeatherTags.TEMPERATURE), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(stringResource(R.string.places_weather_temperature))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            bars.forEach { bar ->
                Box(Modifier.weight(1f)) { bar.mark?.let { Sky(it.symbol, it.night, 14) } }
            }
        }
        Row(
            Modifier.fillMaxWidth().height(BAR_HEIGHT),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            bars.forEach { bar ->
                Box(
                    Modifier
                        .weight(1f)
                        .height(BAR_HEIGHT * bar.share.toFloat())
                        .background(
                            if (bar.freezing) PaiColors.roles.dotWorking else PaiColors.roles.paceOver,
                            RoundedCornerShape(2.dp),
                        ),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            bars.forEach { bar ->
                Box(Modifier.weight(1f)) {
                    bar.mark?.let {
                        Column {
                            Text(
                                it.hour,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            Text(
                                it.degrees,
                                fontSize = 11.sp,
                                maxLines = 1,
                                softWrap = false,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun uvColor(band: UvBand): Color =
    when (band) {
        UvBand.None -> MaterialTheme.colorScheme.outline
        UvBand.Low -> PaiColors.roles.dotDone
        UvBand.Moderate -> PaiColors.roles.paceSlightlyOver
        UvBand.High -> PaiColors.roles.paceOver
        UvBand.VeryHigh -> PaiColors.roles.dotError
        UvBand.Extreme -> PaiColors.roles.assistantMark
    }

@Composable
private fun Uv(panel: WeatherUvPanel) {
    Column(Modifier.testTag(WeatherTags.UV), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(stringResource(R.string.places_weather_uv))
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(panel.value, fontSize = 28.sp, fontWeight = FontWeight.SemiBold, color = uvColor(panel.band))
            Text(panel.caption, style = MaterialTheme.typography.bodyMedium)
        }
        Row(
            Modifier.fillMaxWidth().height(32.dp),
            horizontalArrangement = Arrangement.spacedBy(2.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            panel.bars.forEach { bar ->
                // An hour without a value is a gap, not a zero.
                Box(
                    Modifier
                        .weight(1f)
                        .height(bar.share?.let { maxOf(2.dp, 32.dp * it.toFloat()) } ?: 0.dp)
                        .background(uvColor(bar.band), RoundedCornerShape(2.dp)),
                )
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
            panel.bars.forEach { bar -> HourLabel(bar.label, Modifier.weight(1f)) }
        }
    }
}

@Composable
private fun Days(days: List<WeatherDayRow>) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(stringResource(R.string.places_weather_days))
        days.forEach { day ->
            Row(
                Modifier.fillMaxWidth().testTag(WeatherTags.day(day.id)),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(day.name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                Sky(day.symbol, false, 20)
                Text(
                    day.chance ?: "",
                    Modifier.weight(1f).padding(start = 12.dp),
                    color =
                        if (day.rainLikely) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                )
                Text(day.high, fontWeight = FontWeight.SemiBold)
                Text(" / ${day.low}", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun Radar(png: ByteArray) {
    val bitmap = remember(png) { BitmapFactory.decodeByteArray(png, 0, png.size) } ?: return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        SectionTitle(stringResource(R.string.places_weather_radar))
        Image(
            bitmap.asImageBitmap(),
            contentDescription = stringResource(R.string.places_weather_radar),
            modifier = Modifier.fillMaxWidth().testTag(WeatherTags.RADAR),
        )
    }
}
