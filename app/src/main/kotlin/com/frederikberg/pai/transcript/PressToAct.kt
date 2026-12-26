package com.frederikberg.pai.transcript

import android.content.Intent
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventTimeoutCancellationException
import androidx.compose.ui.input.pointer.PointerInputScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.onLongClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiMenu
import com.frederikberg.pai.ui.kit.PaiMenuScope
import com.frederikberg.pai.ui.markdown.LinkMap
import com.frederikberg.pai.ui.markdown.LocalLinkMap
import com.frederikberg.pai.ui.markdown.rememberCopy
import kotlin.math.roundToInt

object PressTags {
    const val COPY = "press-copy"
    const val SELECT = "press-select"
    const val LISTEN = "press-listen"
    const val FORK = "press-fork"
    const val COPY_LINK = "press-copy-link"
    const val SHARE_LINK = "press-share-link"
}

/**
 * Something to read that a long press offers to act on: the menu opens at the finger with [items], or with
 * what a link can do when the finger is on one. Everything inside keeps its own taps.
 */
@Composable
fun PressToAct(
    items: @Composable PaiMenuScope.() -> Unit,
    onLink: (String) -> Unit,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    var at by remember { mutableStateOf<Offset?>(null) }
    var link by remember { mutableStateOf<String?>(null) }
    var place by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val links = remember { LinkMap() }
    val haptic = LocalHapticFeedback.current
    val label = stringResource(R.string.transcript_actions)
    val open by rememberUpdatedState { position: Offset ->
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        link = place?.takeIf { it.isAttached }?.let { links.at(it.positionInRoot() + position) }
        at = position
    }
    Box(
        modifier
            .onGloballyPositioned { place = it }
            .semantics {
                onLongClick(label) {
                    open(Offset.Zero)
                    true
                }
            }.pointerInput(Unit) { longPresses { open(it) } },
    ) {
        CompositionLocalProvider(LocalLinkMap provides links, content = content)
        at?.let { finger ->
            Box(Modifier.offset { IntOffset(finger.x.roundToInt(), finger.y.roundToInt()) }.size(1.dp)) {
                PaiMenu(true, { at = null }) {
                    val target = link
                    if (target != null) LinkItems(target, onLink) else items()
                }
            }
        }
    }
}

@Composable
private fun PaiMenuScope.LinkItems(
    link: String,
    onOpen: (String) -> Unit,
) {
    val copy = rememberCopy()
    val context = LocalContext.current
    Item(stringResource(R.string.transcript_link_open), PaiIcons.openInNew) { onOpen(link) }
    Item(
        stringResource(R.string.transcript_link_copy),
        PaiIcons.link,
        Modifier.testTag(PressTags.COPY_LINK),
    ) { copy(link) }
    Item(stringResource(R.string.transcript_file_share), PaiIcons.iosShare, Modifier.testTag(PressTags.SHARE_LINK)) {
        val send = Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, link)
        context.startActivity(Intent.createChooser(send, null))
    }
}

/**
 * A finger that rests, wherever it rests: on text, on a link or on a picture with a tap of its own. Once
 * the press counts as long the rest of the gesture is taken from what lies below, so lifting the finger
 * opens nothing.
 */
private suspend fun PointerInputScope.longPresses(onPress: (Offset) -> Unit) =
    awaitEachGesture {
        val down = awaitFirstDown(requireUnconsumed = false)
        val rested =
            try {
                withTimeout(viewConfiguration.longPressTimeoutMillis) {
                    while (true) {
                        val event = awaitPointerEvent(PointerEventPass.Final)
                        val change = event.changes.firstOrNull { it.id == down.id }
                        val still =
                            event.changes.size == 1 &&
                                change != null &&
                                change.pressed &&
                                (change.position - down.position).getDistance() <= viewConfiguration.touchSlop
                        if (!still) break
                    }
                }
                false
            } catch (_: PointerEventTimeoutCancellationException) {
                true
            }
        if (!rested) return@awaitEachGesture
        onPress(down.position)
        do {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            event.changes.forEach { it.consume() }
        } while (event.changes.any { it.pressed })
    }
