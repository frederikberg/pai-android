package com.frederikberg.pai.transcript

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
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
import com.frederikberg.pai.kit.transcript.DeliveryProblem
import com.frederikberg.pai.kit.transcript.SessionHeader
import com.frederikberg.pai.openitems.Answer
import com.frederikberg.pai.openitems.AskCard
import com.frederikberg.pai.openitems.AskHead
import com.frederikberg.pai.openitems.AskTitle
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
    const val HIDDEN = "session-hidden"
    const val UNHIDE = "session-unhide"

    const val QUESTION = "session-blocker-question"
    const val SEND = "session-blocker-send"
    const val PUT_BACK = "session-delivery-put-back"
    const val REPORT = "session-banner-report"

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
    /** Null for a session with no terminal to open, and for a person who has none. */
    val onOpenTerminal: (() -> Unit)?,
    /** Puts the words of the message that did not arrive back into the message box. */
    val onPutBack: (String) -> Unit = {},
    val onReport: () -> Unit = {},
    /** Puts a hidden session back in the list. */
    val onUnhide: () -> Unit = {},
)

private class Banner(
    val hue: PaiHue,
    val text: String,
    val title: String? = null,
    val tag: String = SessionBannerTags.CARD,
    val controls: (@Composable () -> Unit)? = null,
)

/** The share of the window the cards may take before they scroll in themselves. */
private const val MOST_OF_THE_WINDOW = 0.6f

/**
 * What has to be said about the session, under the bar: first, on a card of its own, what the session asks before it
 * can go on, and under it what is wrong as one card (the first thing in full, the others behind a word that counts
 * them).
 */
@Composable
fun SessionBanners(
    header: SessionHeader,
    delivery: DeliveryProblem?,
    moved: Moved?,
    answeringKey: String?,
    restarting: Boolean,
    actions: BannerActions,
    modifier: Modifier = Modifier,
) {
    val blocker = BlockerBanner.of(header.state, header.blocker)
    val banners =
        listOfNotNull(
            delivery?.let { deliveryBanner(it, actions) },
            blocker?.let { blockerBanner(it, restarting, answeringKey != null || restarting, actions) },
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
            if (header.hidden) {
                Banner(PaiHue.Grey, stringResource(R.string.sessions_hidden_banner), tag = SessionBannerTags.HIDDEN) {
                    PaiButton(
                        stringResource(R.string.sessions_unhide),
                        actions.onUnhide,
                        Modifier.testTag(SessionBannerTags.UNHIDE),
                        style = PaiButtonStyle.Soft,
                    )
                }
            } else {
                null
            },
        )
    val question = blocker as? BlockerBanner.Question
    if (banners.isEmpty() && question == null) return
    val window =
        with(LocalDensity.current) {
            LocalWindowInfo.current.containerSize.height
                .toDp()
        }
    Column(
        modifier
            .fillMaxWidth()
            .heightIn(max = window * MOST_OF_THE_WINDOW)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 16.dp, vertical = 6.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        question?.let { BlockerQuestion(it, answeringKey, restarting, actions) }
        if (banners.isNotEmpty()) Remarks(banners)
    }
}

@Composable
private fun Remarks(banners: List<Banner>) {
    var all by rememberSaveable(banners.size) { mutableStateOf(false) }
    val colors = PaiColors.current.hue(banners.first().hue)
    Column(
        Modifier
            .fillMaxWidth()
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
            Text(banner.text, style = PaiType.body2, color = colors.text)
        }
        banner.controls?.invoke()
    }
}

/** What became of the message, what to do about it, and the server's own reason for whoever asks. */
@Composable
private fun deliveryBanner(
    problem: DeliveryProblem,
    actions: BannerActions,
): Banner {
    val text =
        stringResource(
            when {
                problem.retries -> R.string.transcript_not_delivered_retries
                problem.text != null -> R.string.transcript_not_delivered_back
                else -> R.string.transcript_not_delivered_elsewhere
            },
        )
    return Banner(
        if (problem.retries) PaiHue.Amber else PaiHue.Red,
        text,
        stringResource(R.string.transcript_not_delivered),
        SessionBannerTags.DELIVERY,
    ) {
        var why by rememberSaveable { mutableStateOf(false) }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                problem.text?.let { words ->
                    PaiButton(
                        stringResource(R.string.transcript_put_back),
                        { actions.onPutBack(words) },
                        Modifier.testTag(SessionBannerTags.PUT_BACK),
                        PaiButtonStyle.Soft,
                    )
                }
                OpenTerminal(actions.onOpenTerminal)
                PaiButton(stringResource(R.string.transcript_why), { why = !why }, style = PaiButtonStyle.Text)
            }
            if (why) Text(problem.reason, style = PaiType.body2, color = PaiColors.current.on2)
        }
    }
}

/** What is wrong with the session itself; null while it only asks something, which has a card of its own. */
@Composable
private fun blockerBanner(
    banner: BlockerBanner,
    restarting: Boolean,
    busy: Boolean,
    actions: BannerActions,
): Banner? =
    when (banner) {
        BlockerBanner.SignInWait -> Banner(PaiHue.Amber, stringResource(R.string.transcript_blocker_sign_in))
        is BlockerBanner.AutoConfirmed -> Banner(PaiHue.Amber, banner.text)
        is BlockerBanner.TerminalOnly ->
            Banner(
                PaiHue.Red,
                stringResource(
                    when {
                        actions.onOpenTerminal == null -> R.string.transcript_blocker_stuck
                        banner.unexpected -> R.string.transcript_blocker_unexpected
                        else -> R.string.transcript_blocker_attention
                    },
                ),
            ) { TerminalOrReport(actions) }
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
        is BlockerBanner.Question -> null
    }

/**
 * What the session asks before it goes on, on the card every question of PAI has: a tap marks an answer, the button
 * sends it. Everything is off while one answer is on its way: it types into the session, and a second one would land on
 * whatever comes next.
 */
@Composable
private fun BlockerQuestion(
    question: BlockerBanner.Question,
    answeringKey: String?,
    restarting: Boolean,
    actions: BannerActions,
) {
    var picked by rememberSaveable(question.text) { mutableStateOf<String?>(null) }
    val busy = answeringKey != null || restarting
    AskCard(Modifier.testTag(SessionBannerTags.QUESTION).semantics { liveRegion = LiveRegionMode.Polite }) {
        AskHead(stringResource(R.string.openitems_question), waits = true)
        AskTitle(question.text)
        if (question.options.isEmpty()) {
            Text(
                stringResource(
                    if (actions.onOpenTerminal == null) {
                        R.string.transcript_blocker_stuck
                    } else {
                        R.string.transcript_blocker_terminal
                    },
                ),
                style = PaiType.body2,
                color = PaiColors.current.on2,
            )
            TerminalOrReport(actions)
        }
        question.options.forEach { option ->
            Answer(
                text = option.label,
                selected = option.key == (answeringKey ?: picked),
                recommended = false,
                enabled = !busy,
                modifier = Modifier.testTag(SessionBannerTags.option(option.key)),
            ) { picked = option.key }
        }
        val chosen = answeringKey ?: picked
        if (chosen != null && question.options.isNotEmpty()) {
            PaiButton(
                stringResource(
                    if (answeringKey != null) R.string.transcript_blocker_sending else R.string.openitems_send_answer,
                ),
                { actions.onAnswer(chosen) },
                Modifier.fillMaxWidth().testTag(SessionBannerTags.SEND),
                enabled = !busy,
            )
        }
    }
}

/** What helps where the app cannot ask: the terminal for whoever has one, a report for everybody else. */
@Composable
private fun TerminalOrReport(actions: BannerActions) {
    if (actions.onOpenTerminal != null) {
        OpenTerminal(actions.onOpenTerminal)
    } else {
        PaiButton(
            stringResource(R.string.transcript_blocker_report),
            actions.onReport,
            Modifier.testTag(SessionBannerTags.REPORT),
            PaiButtonStyle.Soft,
        )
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
