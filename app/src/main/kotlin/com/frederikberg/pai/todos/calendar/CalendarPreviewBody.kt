package com.frederikberg.pai.todos.calendar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.CalendarLeftAloneGroup
import com.frederikberg.pai.contract.CalendarPreview
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.theme.PaiType
import java.time.LocalDate

/**
 * What a pass would do, nothing written: counts first, then every kind of effect on the person's todos, then what is
 * left alone and why. Shared by the first preview and by a stopped pass's banner, where [held] leaves out what only
 * belongs to starting: the "will appear" fallback and the time zone line. A stopped pass draws its left-alone groups
 * itself ([withLeftAlone] false, then [PreviewLeftAlone]), so the buttons that settle it come before them.
 */
@Composable
internal fun PreviewBody(
    preview: CalendarPreview,
    held: Boolean,
    scope: String,
    withLeftAlone: Boolean = true,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        if (preview.creates > 0) {
            Text(pluralStringResource(R.plurals.todos_cal_pv_creates, preview.creates, preview.creates))
        } else if (!held) {
            Text(stringResource(R.string.todos_cal_pv_none))
        }
        val imports = preview.effects.count { it.kind == "import" }
        if (!held && imports > 0) {
            Text(pluralStringResource(R.plurals.todos_cal_pv_imports, imports, imports))
        }
        if (preview.updates > 0) {
            Text(pluralStringResource(R.plurals.todos_cal_pv_updates, preview.updates, preview.updates))
        }
        if (preview.removes > 0) {
            Text(pluralStringResource(R.plurals.todos_cal_pv_removes, preview.removes, preview.removes))
        }
        if (preview.paired > 0) {
            Text(pluralStringResource(R.plurals.todos_cal_pv_paired, preview.paired, preview.paired))
        }
        Effects(preview, open = !held && preview.effectsTotal <= EFFECTS_OPEN_MAX, scope)
        if (withLeftAlone) PreviewLeftAlone(preview, scope)
        if (!held) Text(stringResource(R.string.todos_cal_pv_zone, preview.timezone))
        preview.zoneWarning?.let { Banner(it, error = true) }
        if (preview.sharedWith > 0) {
            Banner(
                pluralStringResource(R.plurals.todos_cal_pv_shared, preview.sharedWith, preview.sharedWith),
                error = true,
            )
        }
        preview.otherConnection?.takeIf { it.count > 0 }?.let { other ->
            Banner(stringResource(R.string.todos_cal_pv_other, other.count, other.newest.orEmpty()), error = true)
        }
        // A hold's own headline already says it; only a preview about to start shows the server's guard text.
        preview.guard?.takeIf { !held }?.let {
            Text(stringResource(R.string.todos_cal_pv_guard_title), style = PaiType.label)
            Banner(it, error = true)
        }
    }
}

/** The events a pass leaves alone, one fold per reason. */
@Composable
internal fun PreviewLeftAlone(
    preview: CalendarPreview,
    scope: String,
    held: Boolean = false,
) {
    if (preview.leftAlone.none { it.count > 0 }) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(stringResource(R.string.todos_cal_left_heading), style = PaiType.label)
        LeftAloneGroups(preview.leftAlone, scope = "$scope-preview", busy = true, onMake = null, beforeStart = !held)
    }
}

@Composable
private fun Effects(
    preview: CalendarPreview,
    open: Boolean,
    scope: String,
) {
    if (preview.effectsTotal <= 0) return
    var show by rememberSaveable(scope, "effects") { mutableStateOf(open) }
    Text(stringResource(R.string.todos_cal_pv_happens), style = PaiType.label)
    Fold(
        stringResource(
            R.string.todos_cal_left_group,
            stringResource(R.string.todos_cal_pv_effects),
            preview.effectsTotal,
        ),
        show,
    ) {
        show = !show
    }
    if (!show) return
    preview.effects.take(EFFECTS_SHOWN).forEach {
        Column(Modifier.padding(start = 8.dp)) {
            Text("${effectKindWords(it.kind)}: ${it.title}", style = PaiType.body)
            if (it.text.isNotBlank()) Text(it.text, style = PaiType.body2)
        }
    }
    if (preview.effectsTotal > minOf(preview.effects.size, EFFECTS_SHOWN)) {
        Text(
            stringResource(R.string.todos_cal_more, preview.effectsTotal - minOf(preview.effects.size, EFFECTS_SHOWN)),
            style = PaiType.body2,
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/**
 * Events the sync leaves alone, one fold per reason, each event with its day. With [onMake], an event the server says
 * can become a todo offers "Make a todo"; the other groups are never read or changed. A group lists its first events;
 * the count is the group's own, so "and N more" never hides a number.
 */
@Composable
internal fun LeftAloneGroups(
    groups: List<CalendarLeftAloneGroup>,
    scope: String,
    busy: Boolean,
    onMake: ((String) -> Unit)?,
    beforeStart: Boolean = false,
) {
    val today = remember { LocalDate.now() }
    groups.filter { it.count > 0 }.forEach { group ->
        var open by rememberSaveable(scope, group.reason) { mutableStateOf(false) }
        Fold(stringResource(R.string.todos_cal_left_group, leftAloneWords(group.reason), group.count), open) {
            open =
                !open
        }
        if (!open) return@forEach
        leftAloneWhy(group.reason, beforeStart)?.let {
            Text(it, style = PaiType.body2, modifier = Modifier.padding(start = 8.dp))
        }
        group.items.forEach { item ->
            Row(Modifier.padding(start = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(
                        item.title.ifBlank { stringResource(R.string.todos_cal_untitled_event) },
                        style = PaiType.body,
                    )
                    item.day?.let { Text(dayWords(it, today), style = PaiType.body2) }
                }
                if (onMake != null && item.importable) {
                    PaiButton(
                        stringResource(R.string.todos_cal_make_todo),
                        { onMake(item.uid) },
                        enabled = !busy,
                        modifier = Modifier.testTag(CalendarTags.makeTodo(item.uid)),
                        style = PaiButtonStyle.Text,
                    )
                }
            }
        }
        if (group.count > group.items.size) {
            Text(
                stringResource(R.string.todos_cal_more, group.count - group.items.size),
                style = PaiType.body2,
                modifier = Modifier.padding(start = 8.dp),
            )
        }
    }
}

private const val EFFECTS_SHOWN = 20

/** A list longer than this arrives folded, so a long one never pushes the choice that brought it off the screen. */
private const val EFFECTS_OPEN_MAX = 5

/** A left-alone event's ISO [day] in words; as given where it cannot be read. */
@Composable
private fun dayWords(
    day: String,
    today: LocalDate,
): String {
    val date = runCatching { LocalDate.parse(day) }.getOrNull() ?: return day
    return PaiTime.weekdayDate(date, today)
}
