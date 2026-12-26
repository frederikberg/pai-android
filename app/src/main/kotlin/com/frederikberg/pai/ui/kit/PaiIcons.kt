package com.frederikberg.pai.ui.kit

import androidx.annotation.DrawableRes
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R

/**
 * The icons of the app: Material Symbols Rounded, weight 400, named as there. The `Fill` ones are for a selected
 * navigation item and for an icon in its tinted square ([IconSquare]). `tooling/add-icon.sh <name> [fill]` adds the
 * drawable of another one; an area names it `R.drawable.ic_<name>` in its own files.
 */
object PaiIcons {
    val add = R.drawable.ic_add
    val addCircle = R.drawable.ic_add_circle
    val addTask = R.drawable.ic_add_task
    val addToHomeScreen = R.drawable.ic_add_to_home_screen
    val air = R.drawable.ic_air
    val alarm = R.drawable.ic_alarm
    val alarmFill = R.drawable.ic_alarm_fill
    val allInbox = R.drawable.ic_all_inbox
    val apps = R.drawable.ic_apps
    val archive = R.drawable.ic_archive
    val arrowBack = R.drawable.ic_arrow_back
    val arrowDownward = R.drawable.ic_arrow_downward
    val arrowDropDown = R.drawable.ic_arrow_drop_down
    val arrowUpward = R.drawable.ic_arrow_upward
    val article = R.drawable.ic_article
    val articleFill = R.drawable.ic_article_fill
    val attachFile = R.drawable.ic_attach_file
    val autoAwesome = R.drawable.ic_auto_awesome
    val autoAwesomeFill = R.drawable.ic_auto_awesome_fill
    val backspace = R.drawable.ic_backspace
    val bedtime = R.drawable.ic_bedtime
    val block = R.drawable.ic_block
    val bolt = R.drawable.ic_bolt
    val boltFill = R.drawable.ic_bolt_fill
    val build = R.drawable.ic_build
    val calendarMonth = R.drawable.ic_calendar_month
    val callMerge = R.drawable.ic_call_merge
    val check = R.drawable.ic_check
    val checkCircle = R.drawable.ic_check_circle
    val checkCircleFill = R.drawable.ic_check_circle_fill
    val checklist = R.drawable.ic_checklist
    val chevronRight = R.drawable.ic_chevron_right
    val clearNight = R.drawable.ic_clear_night
    val close = R.drawable.ic_close
    val cloud = R.drawable.ic_cloud
    val contentCopy = R.drawable.ic_content_copy
    val contentPaste = R.drawable.ic_content_paste
    val delete = R.drawable.ic_delete
    val description = R.drawable.ic_description
    val devices = R.drawable.ic_devices
    val doNotDisturbOn = R.drawable.ic_do_not_disturb_on
    val dragHandle = R.drawable.ic_drag_handle
    val edit = R.drawable.ic_edit
    val editNote = R.drawable.ic_edit_note
    val editSquare = R.drawable.ic_edit_square
    val error = R.drawable.ic_error
    val errorFill = R.drawable.ic_error_fill
    val event = R.drawable.ic_event
    val expandLess = R.drawable.ic_expand_less
    val expandMore = R.drawable.ic_expand_more
    val feedback = R.drawable.ic_feedback
    val feedbackFill = R.drawable.ic_feedback_fill
    val flag = R.drawable.ic_flag
    val foggy = R.drawable.ic_foggy
    val folder = R.drawable.ic_folder
    val formatListBulleted = R.drawable.ic_format_list_bulleted
    val forum = R.drawable.ic_forum
    val forumFill = R.drawable.ic_forum_fill
    val forward10 = R.drawable.ic_forward_10
    val graphicEq = R.drawable.ic_graphic_eq
    val group = R.drawable.ic_group
    val headphones = R.drawable.ic_headphones
    val help = R.drawable.ic_help
    val helpFill = R.drawable.ic_help_fill
    val history = R.drawable.ic_history
    val home = R.drawable.ic_home
    val homeFill = R.drawable.ic_home_fill
    val hourglassTop = R.drawable.ic_hourglass_top
    val image = R.drawable.ic_image
    val inbox = R.drawable.ic_inbox
    val info = R.drawable.ic_info
    val iosShare = R.drawable.ic_ios_share
    val keep = R.drawable.ic_keep
    val keepFill = R.drawable.ic_keep_fill
    val key = R.drawable.ic_key
    val keyboardHide = R.drawable.ic_keyboard_hide
    val language = R.drawable.ic_language
    val link = R.drawable.ic_link
    val locationOn = R.drawable.ic_location_on
    val lock = R.drawable.ic_lock
    val lockFill = R.drawable.ic_lock_fill
    val lockOpen = R.drawable.ic_lock_open
    val login = R.drawable.ic_login
    val logout = R.drawable.ic_logout
    val mail = R.drawable.ic_mail
    val markEmailRead = R.drawable.ic_mark_email_read
    val markEmailUnread = R.drawable.ic_mark_email_unread
    val mic = R.drawable.ic_mic
    val micFill = R.drawable.ic_mic_fill
    val micOff = R.drawable.ic_mic_off
    val moreHoriz = R.drawable.ic_more_horiz
    val moreVert = R.drawable.ic_more_vert
    val moveDown = R.drawable.ic_move_down
    val moveItem = R.drawable.ic_move_item
    val nearMe = R.drawable.ic_near_me
    val nearMeFill = R.drawable.ic_near_me_fill
    val neurology = R.drawable.ic_neurology
    val notifications = R.drawable.ic_notifications
    val notificationsFill = R.drawable.ic_notifications_fill
    val notificationsOff = R.drawable.ic_notifications_off
    val notificationsPaused = R.drawable.ic_notifications_paused
    val openInFull = R.drawable.ic_open_in_full
    val openInNew = R.drawable.ic_open_in_new
    val palette = R.drawable.ic_palette
    val paletteFill = R.drawable.ic_palette_fill
    val partlyCloudyDay = R.drawable.ic_partly_cloudy_day
    val partlyCloudyDayFill = R.drawable.ic_partly_cloudy_day_fill
    val partlyCloudyNight = R.drawable.ic_partly_cloudy_night
    val pause = R.drawable.ic_pause
    val pauseFill = R.drawable.ic_pause_fill
    val person = R.drawable.ic_person
    val photoCamera = R.drawable.ic_photo_camera
    val photoLibrary = R.drawable.ic_photo_library
    val pictureAsPdf = R.drawable.ic_picture_as_pdf
    val playArrow = R.drawable.ic_play_arrow
    val playArrowFill = R.drawable.ic_play_arrow_fill
    val powerSettingsNew = R.drawable.ic_power_settings_new
    val psychology = R.drawable.ic_psychology
    val qrCode = R.drawable.ic_qr_code
    val radioButtonUnchecked = R.drawable.ic_radio_button_unchecked
    val rainy = R.drawable.ic_rainy
    val rainyFill = R.drawable.ic_rainy_fill
    val refresh = R.drawable.ic_refresh
    val repeat = R.drawable.ic_repeat
    val replay = R.drawable.ic_replay
    val replay10 = R.drawable.ic_replay_10
    val rule = R.drawable.ic_rule
    val schedule = R.drawable.ic_schedule
    val search = R.drawable.ic_search
    val sell = R.drawable.ic_sell
    val send = R.drawable.ic_send
    val settings = R.drawable.ic_settings
    val skipNext = R.drawable.ic_skip_next
    val skipPrevious = R.drawable.ic_skip_previous
    val smartphone = R.drawable.ic_smartphone
    val snooze = R.drawable.ic_snooze
    val speed = R.drawable.ic_speed
    val star = R.drawable.ic_star
    val starFill = R.drawable.ic_star_fill
    val stickyNote2 = R.drawable.ic_sticky_note_2
    val stop = R.drawable.ic_stop
    val stopFill = R.drawable.ic_stop_fill
    val subdirectoryArrowRight = R.drawable.ic_subdirectory_arrow_right
    val sunny = R.drawable.ic_sunny
    val sunnyFill = R.drawable.ic_sunny_fill
    val supportAgent = R.drawable.ic_support_agent
    val swapHoriz = R.drawable.ic_swap_horiz
    val taskAlt = R.drawable.ic_task_alt
    val terminal = R.drawable.ic_terminal
    val thunderstorm = R.drawable.ic_thunderstorm
    val timer = R.drawable.ic_timer
    val today = R.drawable.ic_today
    val travelExplore = R.drawable.ic_travel_explore
    val tune = R.drawable.ic_tune
    val undo = R.drawable.ic_undo
    val unfoldMore = R.drawable.ic_unfold_more
    val visibility = R.drawable.ic_visibility
    val visibilityOff = R.drawable.ic_visibility_off
    val volumeUp = R.drawable.ic_volume_up
    val warning = R.drawable.ic_warning
    val warningFill = R.drawable.ic_warning_fill
    val waterDrop = R.drawable.ic_water_drop
    val wbSunny = R.drawable.ic_wb_sunny
    val wbSunnyFill = R.drawable.ic_wb_sunny_fill
    val weatherSnowy = R.drawable.ic_weather_snowy
    val wifiOff = R.drawable.ic_wifi_off
}

/**
 * One icon, in the colour of the text around it unless [tint] says otherwise. [description] is null only where words
 * beside it say the same.
 */
@Composable
fun PaiIcon(
    @DrawableRes icon: Int,
    description: String?,
    modifier: Modifier = Modifier,
    tint: Color = LocalContentColor.current,
    size: Dp = 24.dp,
) {
    Icon(painterResource(icon), description, modifier.size(size), tint)
}
