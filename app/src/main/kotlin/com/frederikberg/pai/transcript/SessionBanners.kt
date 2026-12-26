package com.frederikberg.pai.transcript

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.transcript.BlockerBanner
import com.frederikberg.pai.kit.transcript.SessionHeader
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType
import java.time.Instant

object SessionBannerTags {
    const val CARD = "session-banner"
    const val MORE = "session-banner-more"
    const val DELIVERY = "session-delivery-failure"
    const val MOVED = "session-moved"
    const val TERMINAL = "session-banner-open-terminal"

    fun option(key: String) = "session-blocker-option-$key"
}

/** A conversation that lives on another machine now; [at] is when it went there. */
data class Moved(
    val at: Instant?,
)

/** What keeps a session from going on, with what the person can do about it. */
class BannerActions(
    val onAnswer: (String) -> Unit,
    val onRestart: () -> Unit,
    val onOpenMoved: () -> Unit,
    /** Null for a session with no terminal to open. */
    val onOpenTerminal: (() -> Unit)?,
)

private class Banner(
    val hue: PaiHue,
    val text: String,
    val title: String? = null,
    val tag: String = SessionBannerTags.CARD,
    /** The text is the question itself, not a remark about the session. */
    val asks: Boolean = false,
    val controls: (@Composable () -> Unit)? = null,
)

/**
 * What has to be said about the session, as one card under the bar: the first thing in full, and the
 * others behind a word that counts them. Every button of a question is off while one answer is on its
 * way: an answer types into the session, and a second one would land on whatever comes next.
 */
@Composable
fun SessionBanners(
    header: SessionHeader,
    moved: Moved?,
    answeringKey: String?,
    restarting: Boolean,
    actions: BannerActions,
    modifier: Modifier = Modifier,
) {
    val banners =
        listOfNotNull(
            header.deliveryFailure?.let { reason ->
                Banner(
                    PaiHue.Red,
                    reason,
                    stringResource(R.string.transcript_not_delivered),
                    SessionBannerTags.DELIVERY,
                ) {
                    OpenTerminal(actions.onOpenTerminal)
                }
            },
            BlockerBanner
                .of(
                    header.state,
                    header.blocker,
                )?.let { blockerBanner(it, answeringKey, restarting, actions) },
            moved?.let {
                val text =
                    it.at?.let { at ->
                        stringResource(R.string.transcript_moved_at, PaiTime.inSentence(LocalContext.current, at))
                    } ?: stringResource(R.string.transcript_moved)
                Banner(PaiHue.Amber, text, tag = SessionBannerTags.MOVED) {
                    PaiButton(
                        stringResource(R.string.transcript_moved_open),
                        actions.onOpenMoved,
                        style = PaiButtonStyle.Soft,
                    )
                }
            },
        )
    if (banners.isEmpty()) return
    var all by rememberSaveable(banners.size) { mutableStateOf(false) }
    val colors = PaiColors.current.hue(banners.first().hue)
    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
            .clip(PaiShapes.card)
            .background(colors.container)
            .padding(16.dp)
            .semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        (if (all) banners else banners.take(1)).forEach { BannerView(it) }
        if (banners.size > 1 && !all) {
            val more = banners.size - 1
            PaiButton(
                pluralStringResource(R.plurals.transcript_more_notices, more, more),
                { all = true },
                Modifier.testTag(SessionBannerTags.MORE),
                PaiButtonStyle.Text,
            )
        }
    }
}

@Composable
private fun BannerView(banner: Banner) {
    val colors = PaiColors.current.hue(banner.hue)
    Column(Modifier.fillMaxWidth().testTag(banner.tag), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column {
            banner.title?.let { Text(it, style = PaiType.label, color = colors.text) }
            Text(
                banner.text,
                style = if (banner.asks) PaiType.row else PaiType.body2,
                color = if (banner.asks) PaiColors.current.on else colors.text,
            )
        }
        banner.controls?.invoke()
    }
}

@Composable
private fun blockerBanner(
    banner: BlockerBanner,
    answeringKey: String?,
    restarting: Boolean,
    actions: BannerActions,
): Banner {
    val busy = answeringKey != null || restarting
    return when (banner) {
        BlockerBanner.SignInWait -> Banner(PaiHue.Amber, stringResource(R.string.transcript_blocker_sign_in))
        is BlockerBanner.AutoConfirmed -> Banner(PaiHue.Amber, banner.text)
        is BlockerBanner.TerminalOnly ->
            Banner(
                PaiHue.Red,
                stringResource(
                    if (banner.unexpected) {
                        R.string.transcript_blocker_unexpected
                    } else {
                        R.string.transcript_blocker_attention
                    },
                ),
            ) { OpenTerminal(actions.onOpenTerminal) }
        is BlockerBanner.Unreachable ->
            Banner(PaiHue.Red, stringResource(R.string.transcript_blocker_unreachable)) {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    if (banner.paneText.isNotBlank()) {
                        Text(
                            banner.paneText,
                            style = PaiType.mono,
                            color = PaiColors.current.red.text,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    PaiButton(
                        stringResource(
                            if (restarting) {
                                R.string.transcript_blocker_restarting
                            } else {
                                R.string.transcript_blocker_restart
                            },
                        ),
                        actions.onRestart,
                        style = PaiButtonStyle.Soft,
                        enabled = !busy,
                    )
                }
            }
        is BlockerBanner.Question ->
            Banner(if (banner.error) PaiHue.Red else PaiHue.Amber, banner.text, asks = true) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (banner.options.isEmpty()) {
                        Text(
                            stringResource(R.string.transcript_blocker_terminal),
                            style = PaiType.body2,
                            color = PaiColors.current.on2,
                        )
                        OpenTerminal(actions.onOpenTerminal)
                    }
                    banner.options.forEach { option ->
                        PaiButton(
                            if (answeringKey ==
                                option.key
                            ) {
                                stringResource(R.string.transcript_blocker_sending)
                            } else {
                                option.label
                            },
                            { actions.onAnswer(option.key) },
                            Modifier.fillMaxWidth().testTag(SessionBannerTags.option(option.key)),
                            PaiButtonStyle.Soft,
                            enabled = !busy,
                        )
                    }
                }
            }
    }
}

/** The way into the terminal from a banner that says only the terminal can help; absent when the session has none. */
@Composable
private fun OpenTerminal(onOpenTerminal: (() -> Unit)?) {
    if (onOpenTerminal == null) return
    PaiButton(
        stringResource(R.string.transcript_open_terminal),
        onOpenTerminal,
        Modifier.testTag(SessionBannerTags.TERMINAL),
        PaiButtonStyle.Soft,
    )
}
