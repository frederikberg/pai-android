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
    val archive = R.drawable.ic_archive
    val arrowBack = R.drawable.ic_arrow_back
    val arrowDownward = R.drawable.ic_arrow_downward
    val arrowDropDown = R.drawable.ic_arrow_drop_down
    val arrowUpward = R.drawable.ic_arrow_upward
    val attachFile = R.drawable.ic_attach_file
    val autoAwesome = R.drawable.ic_auto_awesome
    val autoAwesomeFill = R.drawable.ic_auto_awesome_fill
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
    val close = R.drawable.ic_close
    val cloud = R.drawable.ic_cloud
    val contentCopy = R.drawable.ic_content_copy
    val contentPaste = R.drawable.ic_content_paste
    val delete = R.drawable.ic_delete
    val devices = R.drawable.ic_devices
    val dragHandle = R.drawable.ic_drag_handle
    val edit = R.drawable.ic_edit
    val draft = R.drawable.ic_draft
    val editNote = R.drawable.ic_edit_note
    val event = R.drawable.ic_event
    val expandLess = R.drawable.ic_expand_less
    val expandMore = R.drawable.ic_expand_more
    val flag = R.drawable.ic_flag
    val formatListBulleted = R.drawable.ic_format_list_bulleted
    val forum = R.drawable.ic_forum
    val forumFill = R.drawable.ic_forum_fill
    val forward10 = R.drawable.ic_forward_10
    val group = R.drawable.ic_group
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
    val language = R.drawable.ic_language
    val link = R.drawable.ic_link
    val lock = R.drawable.ic_lock
    val lockFill = R.drawable.ic_lock_fill
    val lockOpen = R.drawable.ic_lock_open
    val logout = R.drawable.ic_logout
    val mail = R.drawable.ic_mail
    val memory = R.drawable.ic_memory
    val mic = R.drawable.ic_mic
    val moreHoriz = R.drawable.ic_more_horiz
    val moreVert = R.drawable.ic_more_vert
    val moveItem = R.drawable.ic_move_item
    val nearMe = R.drawable.ic_near_me
    val notifications = R.drawable.ic_notifications
    val notificationsOff = R.drawable.ic_notifications_off
    val openInFull = R.drawable.ic_open_in_full
    val openInNew = R.drawable.ic_open_in_new
    val palette = R.drawable.ic_palette
    val paletteFill = R.drawable.ic_palette_fill
    val pauseFill = R.drawable.ic_pause_fill
    val person = R.drawable.ic_person
    val photoCamera = R.drawable.ic_photo_camera
    val photoLibrary = R.drawable.ic_photo_library
    val pictureAsPdf = R.drawable.ic_picture_as_pdf
    val playArrow = R.drawable.ic_play_arrow
    val playArrowFill = R.drawable.ic_play_arrow_fill
    val psychology = R.drawable.ic_psychology
    val playlistRemove = R.drawable.ic_playlist_remove
    val radioButtonUnchecked = R.drawable.ic_radio_button_unchecked
    val refresh = R.drawable.ic_refresh
    val repeat = R.drawable.ic_repeat
    val replay10 = R.drawable.ic_replay_10
    val rule = R.drawable.ic_rule
    val schedule = R.drawable.ic_schedule
    val search = R.drawable.ic_search
    val selectAll = R.drawable.ic_select_all
    val sell = R.drawable.ic_sell
    val skipNext = R.drawable.ic_skip_next
    val skipPrevious = R.drawable.ic_skip_previous
    val smartphone = R.drawable.ic_smartphone
    val snooze = R.drawable.ic_snooze
    val speed = R.drawable.ic_speed
    val star = R.drawable.ic_star
    val starFill = R.drawable.ic_star_fill
    val stopFill = R.drawable.ic_stop_fill
    val subdirectoryArrowRight = R.drawable.ic_subdirectory_arrow_right
    val sunnyFill = R.drawable.ic_sunny_fill
    val swapHoriz = R.drawable.ic_swap_horiz
    val taskAlt = R.drawable.ic_task_alt
    val timer = R.drawable.ic_timer
    val travelExplore = R.drawable.ic_travel_explore
    val tune = R.drawable.ic_tune
    val undo = R.drawable.ic_undo
    val unfoldMore = R.drawable.ic_unfold_more
    val visibility = R.drawable.ic_visibility
    val visibilityOff = R.drawable.ic_visibility_off
    val volumeUp = R.drawable.ic_volume_up
    val warning = R.drawable.ic_warning
    val wbSunny = R.drawable.ic_wb_sunny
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
