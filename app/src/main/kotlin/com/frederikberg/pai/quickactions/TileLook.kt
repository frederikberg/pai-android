package com.frederikberg.pai.quickactions

import android.net.Uri
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.quickactions.QuickAction
import com.frederikberg.pai.kit.quickactions.QuickItem
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiTokens

/** How an item of the tiles is drawn: its name, which says what a tap does, a few words where they add something, and its icon in its colour. */
data class TileLook(
    val title: String,
    val does: String?,
    val icon: Int,
    val hue: PaiHue,
    /** The hue's solid colour; otherwise its text colour, which reads on a card. */
    val solid: Boolean = true,
) {
    fun tint(colors: PaiTokens): Color = colors.hue(hue).let { if (solid) it.solid else it.text }
}

/** The symbols a link tile can carry, by the name the arrangement keeps. */
val LINK_ICONS: Map<String, Int> =
    linkedMapOf(
        "link" to R.drawable.ic_link_fill,
        "restaurant_menu" to R.drawable.ic_restaurant_menu_fill,
        "shopping_cart" to R.drawable.ic_shopping_cart_fill,
        "local_cafe" to R.drawable.ic_local_cafe_fill,
        "menu_book" to R.drawable.ic_menu_book_fill,
        "music_note" to R.drawable.ic_music_note_fill,
        "movie" to R.drawable.ic_movie_fill,
        "tv" to R.drawable.ic_tv_fill,
        "fitness_center" to R.drawable.ic_fitness_center_fill,
        "directions_bus" to R.drawable.ic_directions_bus_fill,
        "map" to R.drawable.ic_map_fill,
        "home" to R.drawable.ic_home_fill,
        "favorite" to R.drawable.ic_favorite_fill,
        "star" to R.drawable.ic_star_fill,
        "pets" to R.drawable.ic_pets_fill,
        "local_florist" to R.drawable.ic_local_florist_fill,
        "medication" to R.drawable.ic_medication_fill,
        "payments" to R.drawable.ic_payments_fill,
        "photo_camera" to R.drawable.ic_photo_camera_fill,
        "mail" to R.drawable.ic_mail_fill,
        "call" to R.drawable.ic_call_fill,
        "sports_esports" to R.drawable.ic_sports_esports_fill,
        "language" to R.drawable.ic_language_fill,
        "cloud" to R.drawable.ic_cloud_fill,
    )

/** The hues a link tile can have, with their names for a screen reader. */
val LINK_HUES: Map<PaiHue, Int> =
    linkedMapOf(
        PaiHue.Rose to R.string.quickactions_hue_rose,
        PaiHue.Amber to R.string.quickactions_hue_amber,
        PaiHue.Green to R.string.quickactions_hue_green,
        PaiHue.Teal to R.string.quickactions_hue_teal,
        PaiHue.Sky to R.string.quickactions_hue_sky,
        PaiHue.Blue to R.string.quickactions_hue_blue,
        PaiHue.Indigo to R.string.quickactions_hue_indigo,
        PaiHue.Violet to R.string.quickactions_hue_violet,
        PaiHue.Fuchsia to R.string.quickactions_hue_fuchsia,
    )

private data class ActionLook(
    val title: Int,
    val does: Int?,
    val icon: Int,
    val hue: PaiHue,
    val solid: Boolean = true,
)

private fun QuickAction.look(): ActionLook =
    when (this) {
        QuickAction.UltraFast ->
            ActionLook(
                R.string.quickactions_ultrafast,
                R.string.quickactions_does_ultrafast,
                R.drawable.ic_bolt_fill,
                PaiHue.Green,
            )
        QuickAction.Camera ->
            ActionLook(
                R.string.quickactions_camera,
                R.string.quickactions_does_camera,
                R.drawable.ic_photo_camera_fill,
                PaiHue.Green,
            )
        QuickAction.Session ->
            ActionLook(
                R.string.quickactions_session,
                R.string.quickactions_does_session,
                R.drawable.ic_edit_square_fill,
                PaiHue.Blue,
                false,
            )
        QuickAction.NewTodo ->
            ActionLook(
                R.string.quickactions_new_todo,
                null,
                R.drawable.ic_add_task,
                PaiHue.Green,
                false,
            )
        QuickAction.Todos ->
            ActionLook(
                R.string.app_todos,
                null,
                R.drawable.ic_checklist,
                PaiHue.Green,
                false,
            )
        QuickAction.Alarm ->
            ActionLook(R.string.app_alarm, null, R.drawable.ic_alarm_fill, PaiHue.Amber)
        QuickAction.Weather ->
            ActionLook(R.string.app_weather, null, R.drawable.ic_rainy_fill, PaiHue.Sky)
        QuickAction.SearchTodos ->
            ActionLook(
                R.string.quickactions_search_todos,
                null,
                R.drawable.ic_search,
                PaiHue.Green,
                false,
            )
        QuickAction.GoTo ->
            ActionLook(
                R.string.quickactions_goto,
                R.string.quickactions_does_goto,
                R.drawable.ic_move_item,
                PaiHue.Green,
                false,
            )
        QuickAction.Desk ->
            ActionLook(
                R.string.quickactions_desk,
                R.string.quickactions_does_desk,
                R.drawable.ic_keep_fill,
                PaiHue.Green,
                false,
            )
        QuickAction.OpenItems ->
            ActionLook(
                R.string.app_open_items,
                R.string.quickactions_does_open_items,
                R.drawable.ic_inbox,
                PaiHue.Indigo,
                false,
            )
        QuickAction.Usage ->
            ActionLook(R.string.app_usage, null, R.drawable.ic_speed, PaiHue.Teal, false)
        QuickAction.PausePush ->
            ActionLook(
                R.string.quickactions_pause,
                R.string.quickactions_does_phone,
                R.drawable.ic_notifications_paused,
                PaiHue.Rose,
                false,
            )
    }

@Composable
fun QuickItem.look(): TileLook =
    when (this) {
        is QuickItem.Action ->
            action.look().let {
                TileLook(
                    stringResource(it.title),
                    it.does?.let { does ->
                        stringResource(does)
                    },
                    it.icon,
                    it.hue,
                    it.solid,
                )
            }
        is QuickItem.Link ->
            TileLook(
                link.name,
                Uri.parse(link.url).host?.removePrefix("www."),
                LINK_ICONS[link.icon] ?: R.drawable.ic_link_fill,
                PaiHue.entries.firstOrNull { it.name == link.hue } ?: PaiHue.Blue,
            )
        is QuickItem.Page ->
            TileLook(
                page.name,
                stringResource(R.string.app_todos),
                R.drawable.ic_checklist,
                PaiHue.Green,
                solid = false,
            )
    }

/** What a tile is tinted with in the current mode. */
@Composable
fun TileLook.tint(): Color = tint(PaiColors.current)

/** The app whose line on Home a tile repeats, so that "Alarm" says when the next one rings; null for one that says nothing. */
internal val QuickItem.appWithLine: String?
    get() =
        when ((this as? QuickItem.Action)?.action) {
            QuickAction.Todos -> AppRegistry.TODOS
            QuickAction.Alarm -> AppRegistry.ALARM
            QuickAction.Weather -> AppRegistry.WEATHER
            QuickAction.Usage -> AppRegistry.USAGE
            else -> null
        }
