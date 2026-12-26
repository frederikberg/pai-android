package com.frederikberg.pai.weather

import android.graphics.BitmapFactory
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.WeatherIntensity
import com.frederikberg.pai.contract.WeatherSymbol
import com.frederikberg.pai.contract.WeatherVerdict
import com.frederikberg.pai.kit.weather.UvBand
import com.frederikberg.pai.kit.weather.WeatherDayRow
import com.frederikberg.pai.kit.weather.WeatherHourColumn
import com.frederikberg.pai.kit.weather.WeatherPresenter
import com.frederikberg.pai.kit.weather.WeatherRow
import com.frederikberg.pai.kit.weather.WeatherStripBar
import com.frederikberg.pai.kit.weather.WeatherSummary
import com.frederikberg.pai.kit.weather.WeatherUiState
import com.frederikberg.pai.kit.weather.WeatherUvPanel
import com.frederikberg.pai.ui.AppHeaderActions
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.FirstScreenBar
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.MoreButton
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiCard
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRefresh
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.isLargeText
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType
import java.time.Instant
import java.time.LocalDate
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
 * The Weather app: now, the two rain answers ("rain pants now?" and "pack them?"), the next hours, the UV index, the
 * next days and the radar, under the place they are for. An answer a refresh could not replace stays under a line
 * saying since when. [onShare] asks for the phone's position, offered while the server has none.
 */
@Composable
fun WeatherScreen(
    state: WeatherUiState,
    now: Instant,
    zone: ZoneId,
    onShare: () -> Unit,
    onRetry: () -> Unit,
    onBack: () -> Unit,
    refreshing: Boolean = false,
    onRefresh: () -> Unit = {},
) {
    val weather = state.weather
    val context = LocalContext.current
    val presenter = remember(now, zone) { WeatherPresenter(now, zone, PaiTime.clockWords(context, zone)) }
    PaiScaffold(
        topBar = {
            FirstScreenBar(
                stringResource(R.string.app_weather),
                onBack = onBack,
                subtitle = weather?.location?.place?.takeIf { it.isNotEmpty() },
            ) { AppHeaderActions(after = { MoreButton { ReportProblem() } }) }
        },
    ) { padding ->
        PaiRefresh(refreshing, onRefresh) {
            Column(
                Modifier
                    .fillMaxSize()
                    .verticalScroll(rememberScrollState())
                    .padding(padding)
                    .padding(horizontal = 16.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                when {
                    weather == null && state.loading -> LoadingText()
                    weather == null ->
                        EmptyState(
                            Sign.Weather.icon,
                            stringResource(R.string.places_weather_failed_title),
                            stringResource(R.string.places_weather_failed),
                            Modifier.testTag(WeatherTags.RETRY),
                            hue = PaiHue.Sky,
                            action = NoticeAction(stringResource(R.string.places_weather_retry), onRetry),
                        )
                    weather.location == null ->
                        EmptyState(
                            PaiIcons.nearMe,
                            stringResource(R.string.places_weather_no_place),
                            stringResource(R.string.places_weather_position_text),
                            Modifier.testTag(WeatherTags.SHARE),
                            hue = PaiHue.Sky,
                            action = NoticeAction(stringResource(R.string.places_weather_position_share), onShare),
                        )
                    else -> {
                        state.staleSince?.let {
                            NoticeCard(presenter.staleNote(it), Modifier.testTag(WeatherTags.STALE))
                        }
                        val summary = presenter.summary(weather.conditions)
                        if (summary != null) {
                            Now(summary)
                        } else {
                            presenter.forecastNote(weather.conditions)?.let { NoticeCard(it) }
                        }
                        Rain(
                            presenter.nowRow(weather.now),
                            presenter.laterRow(weather.later),
                            presenter.strip(weather.later),
                        )
                        presenter.hours(weather.conditions).takeIf { it.isNotEmpty() }?.let { Hours(it) }
                        presenter.uv(weather.conditions)?.let { Uv(it) }
                        presenter.days(weather.conditions).takeIf { it.isNotEmpty() }?.let {
                            Days(it, now.atZone(zone).toLocalDate())
                        }
                        state.radarPicture?.let { Radar(it) }
                        Text(
                            presenter.footer(weather),
                            style = PaiType.meta,
                            color = PaiColors.current.on3,
                            modifier = Modifier.padding(horizontal = 4.dp).testTag(WeatherTags.FOOTER),
                        )
                    }
                }
            }
        }
    }
}

private fun skyIcon(
    symbol: WeatherSymbol,
    night: Boolean,
): Int =
    when (symbol) {
        WeatherSymbol.Clear -> if (night) R.drawable.ic_clear_night else R.drawable.ic_sunny_fill
        WeatherSymbol.Partly ->
            if (night) R.drawable.ic_partly_cloudy_night else R.drawable.ic_partly_cloudy_day_fill
        WeatherSymbol.Fog -> R.drawable.ic_foggy
        WeatherSymbol.Rain -> R.drawable.ic_rainy_fill
        WeatherSymbol.Sleet, WeatherSymbol.Snow -> R.drawable.ic_weather_snowy
        WeatherSymbol.Thunder -> R.drawable.ic_thunderstorm
        else -> R.drawable.ic_cloud_fill
    }

@Composable
private fun Sky(
    symbol: WeatherSymbol,
    night: Boolean,
    size: androidx.compose.ui.unit.Dp,
    modifier: Modifier = Modifier,
) {
    val word = WeatherPresenter.skyWord(symbol, night)
    PaiIcon(skyIcon(symbol, night), word, modifier, tint = PaiColors.current.sky.text, size = size)
}

@Composable
private fun Now(summary: WeatherSummary) {
    PaiCard(Modifier.testTag(WeatherTags.SUMMARY)) {
        Row(
            Modifier.padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Sky(summary.symbol, summary.night, 56.dp)
            Column(Modifier.weight(1f)) {
                summary.temperature?.let { Text(it, style = PaiType.display, color = PaiColors.current.on) }
                Text(summary.sky, style = PaiType.row, color = PaiColors.current.on)
                Text(summary.span, style = PaiType.body2, color = PaiColors.current.on2)
            }
        }
    }
}

@Composable
private fun Rain(
    now: WeatherRow,
    later: WeatherRow,
    strip: List<WeatherStripBar>,
) {
    PaiCard {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            RainRow(stringResource(R.string.places_weather_now), now, WeatherTags.NOW)
            RainRow(stringResource(R.string.places_weather_later), later, WeatherTags.LATER)
            if (strip.isNotEmpty()) Strip(strip)
        }
    }
}

@Composable
private fun RainRow(
    title: String,
    row: WeatherRow,
    tag: String,
) {
    val tint =
        when (row.verdict) {
            WeatherVerdict.Rain -> PaiColors.current.accentText
            WeatherVerdict.Maybe -> PaiColors.current.amber.text
            else -> PaiColors.current.on
        }
    Column(Modifier.testTag(tag), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, style = PaiType.label, color = PaiColors.current.on2)
        Text(listOfNotNull(row.value, row.detail).joinToString(" · "), style = PaiType.headline, color = tint)
        row.caption?.let { Text(it, style = PaiType.body2, color = PaiColors.current.on2) }
    }
}

private val BAR_HEIGHT = 40.dp

@Composable
private fun Strip(bars: List<WeatherStripBar>) {
    Column(Modifier.testTag(WeatherTags.STRIP)) {
        Row(
            Modifier.fillMaxWidth().height(BAR_HEIGHT),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Bottom,
        ) {
            bars.forEach { bar ->
                val strength =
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
                        .alpha(strength)
                        .background(PaiColors.current.accent, RoundedCornerShape(3.dp)),
                )
            }
        }
        HourLabels(bars.map { it.label })
    }
}

@Composable
private fun HourLabels(labels: List<String?>) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
        labels.forEach { label ->
            Box(Modifier.weight(1f)) {
                if (label != null) {
                    Text(
                        label,
                        Modifier.wrapContentWidth(Alignment.Start, unbounded = true),
                        style = PaiType.meta,
                        color = PaiColors.current.on3,
                        maxLines = 1,
                        softWrap = false,
                    )
                }
            }
        }
    }
}

/** The next hours side by side, more of them a swipe away. */
@Composable
private fun Hours(hours: List<WeatherHourColumn>) {
    SectionLabel(stringResource(R.string.places_weather_hours), inset = 4.dp)
    PaiCard(Modifier.testTag(WeatherTags.TEMPERATURE)) {
        Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 8.dp, vertical = 16.dp)) {
            hours.forEach { mark ->
                Column(
                    Modifier.widthIn(min = 56.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(mark.hour, style = PaiType.meta, color = PaiColors.current.on2)
                    Sky(mark.symbol, mark.night, 28.dp)
                    Text(mark.degrees, style = PaiType.row, color = PaiColors.current.on)
                }
            }
        }
    }
}

@Composable
private fun uvColor(band: UvBand): Color =
    when (band) {
        UvBand.None -> PaiColors.current.outline
        UvBand.Low -> PaiColors.current.green.solid
        UvBand.Moderate -> PaiColors.current.amber.solid
        UvBand.High -> PaiColors.current.amber.text
        UvBand.VeryHigh -> PaiColors.current.red.solid
        UvBand.Extreme -> PaiColors.current.violet.solid
    }

@Composable
private fun Uv(panel: WeatherUvPanel) {
    SectionLabel(stringResource(R.string.places_weather_uv), inset = 4.dp)
    PaiCard(Modifier.testTag(WeatherTags.UV)) {
        Column(Modifier.padding(20.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(R.string.places_weather_uv_now, panel.value, panel.caption),
                style = PaiType.body,
                color = PaiColors.current.on,
            )
            Row(
                Modifier.fillMaxWidth().height(32.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                panel.bars.forEach { bar ->
                    // An hour without a value is a gap, not a zero.
                    Box(
                        Modifier
                            .weight(1f)
                            .height(bar.share?.let { maxOf(2.dp, 32.dp * it.toFloat()) } ?: 0.dp)
                            .background(uvColor(bar.band), RoundedCornerShape(3.dp)),
                    )
                }
            }
            HourLabels(panel.bars.map { it.label })
        }
    }
}

@Composable
private fun Days(
    days: List<WeatherDayRow>,
    today: LocalDate,
) {
    val coldest = days.minOf { it.low.degrees() }
    val warmest = days.maxOf { it.high.degrees() }
    SectionLabel(stringResource(R.string.places_weather_days), inset = 4.dp)
    PaiGroup {
        days.forEach { day -> Day(day, today, coldest, warmest) }
    }
}

private fun String.degrees(): Int = removeSuffix("°").toInt()

@Composable
private fun Day(
    day: WeatherDayRow,
    today: LocalDate,
    coldest: Int,
    warmest: Int,
) {
    val context = LocalContext.current
    val name = PaiTime.day(context, LocalDate.parse(day.id), today)
    val spoken =
        stringResource(
            R.string.places_weather_day,
            name,
            WeatherPresenter.skyWord(day.symbol, false),
            day.low,
            day.high,
        )
    val rainy = day.chance?.takeIf { day.rainLikely }
    val words = rainy?.let { stringResource(R.string.places_weather_day_rain, spoken, it) } ?: spoken
    Row(
        Modifier
            .fillMaxWidth()
            .testTag(WeatherTags.day(day.id))
            .clearAndSetSemantics { contentDescription = words }
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(name, Modifier.weight(1f), style = PaiType.row, color = PaiColors.current.on)
        Sky(day.symbol, false, 24.dp)
        Text(
            rainy.orEmpty(),
            Modifier.widthIn(min = 40.dp),
            style = PaiType.meta,
            color = PaiColors.current.accentText,
        )
        Text(day.low, style = PaiType.body2, color = PaiColors.current.on2)
        // At large text the bar gives its room to the day's name.
        if (!isLargeText()) Span(day.low.degrees(), day.high.degrees(), coldest, warmest)
        Text(day.high, style = PaiType.body2.copy(fontWeight = FontWeight.SemiBold), color = PaiColors.current.on)
    }
}

/** Where a day's temperatures lie between the coldest and the warmest of all the days. */
@Composable
private fun Span(
    low: Int,
    high: Int,
    coldest: Int,
    warmest: Int,
) {
    val range = (warmest - coldest).coerceAtLeast(1).toFloat()
    BoxWithConstraints(
        Modifier
            .width(
                72.dp,
            ).height(6.dp)
            .background(PaiColors.current.field, CircleShape),
    ) {
        Box(
            Modifier
                .offset(x = maxWidth * ((low - coldest) / range))
                .width((maxWidth * ((high - low) / range)).coerceAtLeast(6.dp))
                .fillMaxHeight()
                .background(PaiColors.current.sky.solid, CircleShape),
        )
    }
}

@Composable
private fun Radar(png: ByteArray) {
    val bitmap: ImageBitmap =
        remember(png) { BitmapFactory.decodeByteArray(png, 0, png.size)?.asImageBitmap() } ?: return
    var open by rememberSaveable { mutableStateOf(false) }
    val words = stringResource(R.string.places_weather_radar)
    SectionLabel(words, inset = 4.dp)
    Image(
        bitmap,
        contentDescription = words,
        contentScale = ContentScale.FillWidth,
        modifier =
            Modifier
                .fillMaxWidth()
                .clip(PaiShapes.card)
                .clickable(role = Role.Button) { open = true }
                .testTag(WeatherTags.RADAR),
    )
    if (open) {
        val close = stringResource(R.string.places_weather_radar_close)
        Dialog(onDismissRequest = { open = false }, DialogProperties(usePlatformDefaultWidth = false)) {
            Image(
                bitmap,
                contentDescription = close,
                contentScale = ContentScale.Fit,
                modifier = Modifier.fillMaxSize().clickable(role = Role.Button) { open = false },
            )
        }
    }
}
