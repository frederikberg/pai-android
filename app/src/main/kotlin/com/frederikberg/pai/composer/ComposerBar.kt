package com.frederikberg.pai.composer

import android.net.Uri
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.composer.SkillMentions
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiCircleButton
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PressMenu
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.kit.focusWhenShown
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written

object ComposerTags {
    const val FIELD = "composer-field"
    const val SEND = "composer-send"
    const val STOP = "composer-stop"
    const val MENU = "composer-menu"
    const val MIC = "composer-mic"
    const val MARKS = "composer-marks"
    const val ATTACHMENTS = "composer-attachments"
    const val RESUME = "composer-resume"
    const val PLAYBACK = "composer-menu-playback"
    const val FIRST_MESSAGE = "composer-first-message"
    const val REFUSAL = "composer-refusal"
}

/** What the row above the field says about the prompt: what runs, what is mentioned, typos, words with a meaning. */
data class PromptMarksView(
    val builtinCommand: String? = null,
    val mentions: List<SkillMentions.Mention> = emptyList(),
    val keywords: List<String> = emptyList(),
    val completions: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() =
        builtinCommand == null && mentions.isEmpty() && keywords.isEmpty() && completions.isEmpty()
}

/** What the message box shows beside its text. */
data class ComposerView(
    val chips: List<AttachmentChip> = emptyList(),
    val marks: PromptMarksView = PromptMarksView(),
    val canSend: Boolean = false,
    /** A turn is running: the empty box offers Stop, and Send can be held for the choice of when. */
    val turnRuns: Boolean = false,
    /** Why the last message came back, in the server's words. */
    val refusal: String? = null,
    /** Another device's text replaced one that is still there to bring back. */
    val earlierDraft: Boolean = false,
    /** The words of the next take come after it, so the microphone's menu offers the other way. */
    val transcribesLater: Boolean = false,
    /** Null while another field records: there is one microphone. */
    val canDictate: Boolean = true,
)

/** What the message box does. */
class ComposerActions(
    val onSend: () -> Unit = {},
    val onSendNow: () -> Unit = {},
    val onStop: () -> Unit = {},
    val onPlus: () -> Unit = {},
    /** [other] asks for the way of making out the words that is not the person's usual one. */
    val onDictate: (other: Boolean) -> Unit = {},
    val onRemoveChip: (String) -> Unit = {},
    val onRetryChip: (String) -> Unit = {},
    val onOpenChip: (String) -> Unit = {},
    val onFixMention: (SkillMentions.Mention) -> Unit = {},
    val onComplete: (String) -> Unit = {},
    val onPasteImages: (List<Uri>) -> Unit = {},
    val onRestoreDraft: () -> Unit = {},
    val onDismissRefusal: () -> Unit = {},
)

/**
 * The message box as drawn: what there is to say about the message above it, the pill with plus, text and microphone,
 * and Send (or Stop) beside it. The text is [field]; whoever hosts the box keeps it in step with the draft.
 * [recording] stands in the pill's place while the person speaks.
 */
@Composable
fun ComposerBar(
    field: TextFieldState,
    view: ComposerView,
    actions: ComposerActions,
    modifier: Modifier = Modifier,
    placeholder: String = stringResource(R.string.compose_placeholder),
    recording: (@Composable () -> Unit)? = null,
    /** The box is what its screen is for: it opens with the cursor in it and the keyboard up. */
    focused: Boolean = false,
) {
    Column(
        modifier.fillMaxWidth().background(PaiColors.current.bg).padding(horizontal = 12.dp, vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (view.refusal != null) {
            Strip(
                view.refusal,
                stringResource(R.string.compose_refusal_ok),
                actions.onDismissRefusal,
                Modifier.testTag(ComposerTags.REFUSAL),
                refusal = true,
            )
        }
        if (view.earlierDraft) {
            Strip(
                stringResource(R.string.compose_earlier_draft),
                stringResource(R.string.compose_earlier_draft_restore),
                actions.onRestoreDraft,
            )
        }
        if (!view.marks.isEmpty) MarksRow(view.marks, actions.onFixMention, actions.onComplete)
        if (view.chips.isNotEmpty()) {
            Attachments(view.chips, actions.onRemoveChip, actions.onRetryChip, actions.onOpenChip)
        }
        if (recording != null) {
            recording()
        } else {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Pill(field, view, actions, placeholder, focused, Modifier.weight(1f))
                SendOrStop(view, actions)
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Pill(
    field: TextFieldState,
    view: ComposerView,
    actions: ComposerActions,
    placeholder: String,
    focused: Boolean,
    modifier: Modifier,
) {
    val colors = PaiColors.current
    val receiver =
        remember(actions.onPasteImages) {
            ReceiveContentListener { content ->
                if (!content.hasMediaType(MediaType.Image)) return@ReceiveContentListener content
                val images = mutableListOf<Uri>()
                val rest = content.consume { item -> item.uri?.also { images += it } != null }
                if (images.isNotEmpty()) actions.onPasteImages(images)
                rest
            }
        }
    Row(
        modifier
            .clip(RoundedCornerShape(26.dp))
            .background(colors.field)
            .heightIn(min = 52.dp)
            .padding(2.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        PaiIconButton(
            PaiIcons.add,
            stringResource(R.string.compose_more),
            actions.onPlus,
            Modifier.testTag(ComposerTags.MENU),
        )
        BasicTextField(
            state = field,
            textStyle = PaiType.body.written.copy(color = colors.on),
            cursorBrush = SolidColor(colors.accent),
            lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 6),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier =
                Modifier
                    .weight(1f)
                    .contentReceiver(receiver)
                    .then(if (focused) Modifier.focusWhenShown() else Modifier)
                    .semantics { contentDescription = placeholder }
                    .testTag(ComposerTags.FIELD),
            decorator = { inner ->
                Box(Modifier.heightIn(min = 48.dp).padding(vertical = 12.dp), Alignment.CenterStart) {
                    if (field.text.isEmpty()) Text(placeholder, style = PaiType.body, color = colors.on3, maxLines = 1)
                    inner()
                }
            },
        )
        val other =
            stringResource(if (view.transcribesLater) R.string.compose_mic_live else R.string.compose_mic_later)
        PressMenu({
            Item(other, if (view.transcribesLater) PaiIcons.mic else Sign.GuestShare.icon) { actions.onDictate(true) }
        }) {
            PaiIconButton(
                PaiIcons.mic,
                stringResource(R.string.sessiontools_dictation_start),
                { actions.onDictate(false) },
                Modifier.testTag(ComposerTags.MIC),
                enabled = view.canDictate,
                onLongClick = it,
            )
        }
    }
}

@Composable
private fun SendOrStop(
    view: ComposerView,
    actions: ComposerActions,
) {
    val colors = PaiColors.current
    if (view.turnRuns && !view.canSend) {
        PaiCircleButton(
            Sign.Stop.filled,
            stringResource(R.string.compose_action_stop),
            actions.onStop,
            Modifier.testTag(ComposerTags.STOP),
            fill = colors.field,
            tint = colors.on,
        )
        return
    }
    PressMenu({
        Item(stringResource(R.string.compose_action_send_now), Sign.SendNow.icon, onClick = actions.onSendNow)
        Item(stringResource(R.string.compose_action_queue), PaiIcons.schedule, onClick = actions.onSend)
    }) { open ->
        PaiCircleButton(
            Sign.Send.icon,
            stringResource(R.string.compose_send),
            actions.onSend,
            Modifier.testTag(ComposerTags.SEND),
            enabled = view.canSend,
            onLongClick = if (view.turnRuns) open else null,
        )
    }
}

/** One line above the pill with one word to act on: why a message came back, or something to bring back. */
@Composable
private fun Strip(
    text: String,
    action: String,
    onAction: () -> Unit,
    modifier: Modifier = Modifier,
    refusal: Boolean = false,
) {
    val colors = PaiColors.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(if (refusal) colors.red.container else colors.field)
            .padding(start = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text,
            style = PaiType.body2,
            color = if (refusal) colors.red.text else colors.on2,
            modifier =
                Modifier
                    .weight(1f)
                    .padding(vertical = 10.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite },
        )
        PaiButton(action, onAction, style = PaiButtonStyle.Text)
    }
}

@Composable
private fun MarksRow(
    marks: PromptMarksView,
    onFixMention: (SkillMentions.Mention) -> Unit,
    onComplete: (String) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).testTag(ComposerTags.MARKS),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        marks.completions.forEach { name -> PaiChip("/$name", onClick = { onComplete(name) }) }
        val runs = stringResource(R.string.compose_mark_runs)
        marks.builtinCommand?.let { Mark("/$it", PaiHue.Blue, runs) }
        marks.mentions.forEach { mention ->
            when (mention.kind) {
                SkillMentions.Kind.Runs -> Mark("/${mention.name}", PaiHue.Blue, runs)
                SkillMentions.Kind.Mention ->
                    Mark("/${mention.name}", null, stringResource(R.string.compose_mark_mention))
                SkillMentions.Kind.NearMiss ->
                    Mark(
                        stringResource(R.string.compose_mark_did_you_mean, mention.name),
                        PaiHue.Amber,
                        stringResource(R.string.compose_mark_fix, mention.token, mention.name),
                    ) { onFixMention(mention) }
            }
        }
        val keyword = stringResource(R.string.compose_mark_keyword)
        marks.keywords.forEach { Mark(it, PaiHue.Violet, keyword) }
    }
}

@Composable
private fun Mark(
    text: String,
    hue: PaiHue?,
    description: String,
    onClick: (() -> Unit)? = null,
) = PaiChip(
    text,
    Modifier.semantics { contentDescription = description },
    icon = if (hue == PaiHue.Blue) PaiIcons.playArrowFill else null,
    hue = hue,
    onClick = onClick,
)
