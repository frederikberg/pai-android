package com.frederikberg.pai.todos.settings

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.todos.openOn
import com.frederikberg.pai.kit.todos.setPrefs
import com.frederikberg.pai.nav.AppNavigator
import com.frederikberg.pai.nav.Route
import com.frederikberg.pai.todos.TodoWords
import com.frederikberg.pai.todos.TodosTags
import com.frederikberg.pai.todos.todosStore
import com.frederikberg.pai.ui.kit.IconSquare
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.StateDot
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import java.time.ZoneId

/**
 * The settings of the Todos app, on [page] when one is named: `general`, `reminders`, `lists`, `lists/<id>`,
 * `lists/<id>/share`, `tags`, `tags/<id>`, `views`, `views/<id>`, `views/new[/<name>/<query>]`, `help`.
 */
@Composable
fun TodosSettingsScreen(
    graph: AppGraph,
    connection: Connection,
    page: String?,
    nav: AppNavigator,
) {
    val parts = page.orEmpty().split('/')
    val id = parts.getOrNull(1)
    when (parts.first()) {
        "general" -> GeneralPage(rememberArranging(graph, connection), nav)
        "reminders" -> RemindersPage(rememberArranging(graph, connection), nav)
        "lists" ->
            when {
                id == null -> ListsPage(rememberArranging(graph, connection), nav)
                parts.getOrNull(2) == "share" ->
                    SharePage(rememberArranging(graph, connection, saysRefusals = false), id, nav)
                else -> ListPage(rememberArranging(graph, connection), id, nav)
            }
        "tags" ->
            if (id == null) {
                TagsPage(rememberArranging(graph, connection), nav)
            } else {
                TagPage(rememberArranging(graph, connection), id, nav)
            }
        "views" ->
            when (id) {
                null -> ViewsPage(rememberArranging(graph, connection), nav)
                else ->
                    ViewPage(
                        rememberArranging(graph, connection, saysRefusals = false),
                        id.takeUnless { it == "new" },
                        parts.getOrNull(2)?.let(android.net.Uri::decode),
                        parts.getOrNull(3)?.let(android.net.Uri::decode),
                        nav,
                    )
            }
        "help" -> HelpPage(nav)
        else -> SettingsHome(graph, connection, nav)
    }
}

@Composable
private fun SettingsHome(
    graph: AppGraph,
    connection: Connection,
    nav: AppNavigator,
) {
    val state by remember(graph, connection) { graph.todosStore(connection) }.state.collectAsState()
    SettingsHomeContent(
        attention = state.me?.calendarAttention == true,
        onBack = nav::back,
        onPage = { nav.open(Route.TodosSettings(it)) },
        onCalendar = { nav.open(Route.TodosCalendar) },
    )
}

@Composable
internal fun SettingsHomeContent(
    attention: Boolean,
    onBack: () -> Unit,
    onPage: (String) -> Unit,
    onCalendar: () -> Unit,
) = ArrangePage(stringResource(R.string.todos_settings_title), onBack) {
    @Composable
    fun row(
        page: String,
        title: Int,
        hint: Int,
        icon: Int,
        hue: PaiHue,
    ) = PaiRow(
        stringResource(title),
        Modifier.testTag(TodosTags.settings(page)),
        leading = { IconSquare(icon, hue, size = SQUARE) },
        second = stringResource(hint),
        opens = RowOpens.Place,
        onClick = { onPage(page) },
    )
    PaiGroup {
        row("general", R.string.todos_general, R.string.todos_general_hint, PaiIcons.tune, PaiHue.Grey)
        row(
            "reminders",
            R.string.todos_reminders,
            R.string.todos_reminders_hint,
            Sign.Reminder.icon,
            PaiHue.Rose,
        )
        row("lists", R.string.todos_lists, R.string.todos_lists_hint, Sign.Todos.icon, PaiHue.Blue)
        row("tags", R.string.todos_tags, R.string.todos_tags_hint, PaiIcons.sell, PaiHue.Violet)
        row("views", R.string.todos_views, R.string.todos_views_hint, PaiIcons.starFill, PaiHue.Amber)
        PaiRow(
            stringResource(R.string.todos_cal_title),
            Modifier.testTag(TodosTags.CALENDAR),
            leading = { IconSquare(PaiIcons.calendarMonth, PaiHue.Teal, size = SQUARE) },
            second =
                stringResource(if (attention) R.string.todos_cal_entry_attention else R.string.todos_cal_entry_hint),
            secondLines = 3,
            trailing = { if (attention) StateDot(PaiColors.current.red.solid) },
            opens = RowOpens.Place,
            onClick = onCalendar,
        )
        row("help", R.string.todos_help, R.string.todos_help_hint, Sign.Help.filled, PaiHue.Green)
    }
}

private val SQUARE =
    androidx.compose.ui.unit
        .Dp(32f)

private enum class Asking { Home, List, Start, Zone, Lead }

@Composable
internal fun GeneralPage(
    at: Arranging,
    nav: AppNavigator,
) {
    val me = at.me
    val prefs = me?.prefs
    var asking by rememberSaveable { mutableStateOf<Asking?>(null) }
    val own = stringResource(R.string.todos_own_list)
    val views = me?.views.orEmpty().sortedBy { it.rank }
    val home = views.firstOrNull { it.pinned } ?: views.firstOrNull()
    val lists = me?.lists.orEmpty().filter { it.canChange && !it.archived }
    val context = LocalContext.current

    @Composable
    fun row(
        title: Int,
        value: String,
        what: Asking,
    ) = PaiRow(
        stringResource(title),
        Modifier.testTag(TodosTags.settings(what.name)),
        value = value,
        opens = RowOpens.Place,
        onClick = { asking = what },
    )
    ArrangePage(stringResource(R.string.todos_general), nav::back, ready = prefs != null, retry = at.retry) {
        prefs ?: return@ArrangePage
        PaiGroup {
            row(R.string.todos_opens_on, home?.name.orEmpty(), Asking.Home)
            row(
                R.string.todos_new_go_to,
                lists.firstOrNull { it.id == prefs.defaultListId }?.name ?: own,
                Asking.List,
            )
        }
        Explained(stringResource(R.string.todos_opens_on_text))
        PaiGroup {
            row(R.string.todos_day_starts, TodoWords.time(context, prefs.dayRollover.take(CLOCK)), Asking.Start)
            row(R.string.todos_time_zone, prefs.timezone.replace('_', ' '), Asking.Zone)
        }
        Explained(stringResource(R.string.todos_day_starts_text))
        PaiGroup { row(R.string.todos_deadlines_show, leadWords(prefs.deadlineLeadDays), Asking.Lead) }
        Explained(stringResource(R.string.todos_lead_text))
    }
    val close = { asking = null }
    when (asking.takeIf { prefs != null }) {
        Asking.Home ->
            ChoiceSheet(
                stringResource(R.string.todos_opens_on),
                views.map { it.id to it.name },
                home?.id,
                { id -> views.firstOrNull { it.id == id }?.let(at.store::openOn) },
                close,
            )
        Asking.List ->
            ChoiceSheet(
                stringResource(R.string.todos_new_go_to),
                lists.map { it.id to it.name },
                prefs?.defaultListId ?: lists.firstOrNull { it.kind == "personal" }?.id,
                { at.store.setPrefs("default_list" to (it?.let(::JsonPrimitive) ?: JsonNull)) },
                close,
            )
        Asking.Start ->
            TimeSheet(
                stringResource(R.string.todos_day_starts),
                prefs?.dayRollover.orEmpty(),
                { at.store.setPrefs("day_rollover" to JsonPrimitive(it)) },
                close,
            )
        Asking.Zone ->
            ZoneSheet(prefs?.timezone.orEmpty(), { at.store.setPrefs("timezone" to JsonPrimitive(it)) }, close)
        Asking.Lead -> {
            val now = prefs?.deadlineLeadDays ?: 0
            ChoiceSheet(
                stringResource(R.string.todos_deadlines_show),
                (LEADS + now).distinct().sorted().map { it to leadWords(it) },
                now,
                { at.store.setPrefs("deadline_lead_days" to JsonPrimitive(it)) },
                close,
            )
        }
        null -> Unit
    }
}

private val LEADS = listOf(0, 1, 2, 3, 5, 7, 14, 30)

/** `HH:mm` of a time that may come with its seconds. */
private const val CLOCK = 5

@Composable
private fun leadWords(days: Int) =
    if (days == 0) {
        stringResource(R.string.todos_lead_none)
    } else {
        pluralStringResource(R.plurals.todos_lead_days, days, days)
    }

@Composable
private fun ZoneSheet(
    zone: String,
    onPick: (String) -> Unit,
    onClose: () -> Unit,
) {
    val zones =
        remember(zone) {
            (
                listOf(zone) +
                    ZoneId
                        .getAvailableZoneIds()
                        .filter {
                            '/' in it &&
                                !it.startsWith(
                                    "Etc",
                                ) &&
                                !it.startsWith("SystemV")
                        }.sorted()
            ).distinct()
        }
    var typed by rememberSaveable { mutableStateOf("") }
    val found = zones.filter { it.replace('_', ' ').contains(typed.trim(), ignoreCase = true) }.take(ZONES)
    PaiSheet(onClose, title = stringResource(R.string.todos_time_zone)) { sheet ->
        val inside = Modifier.sheetMargin()
        PaiField(
            typed,
            { typed = it },
            stringResource(R.string.todos_time_zone_hint),
            inside,
            leadingIcon = PaiIcons.search,
        )
        PaiGroup(inside.belowField()) {
            found.forEach {
                PaiRow(
                    it.replace('_', ' '),
                    trailing = { PaiRadio(it == zone) },
                    onClick = { sheet.close { onPick(it) } },
                )
            }
        }
    }
}

/** Enough to see that typing a city narrows the list. */
private const val ZONES = 40
