package com.frederikberg.pai.composer

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.content.MediaType
import androidx.compose.foundation.content.ReceiveContentListener
import androidx.compose.foundation.content.consume
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.foundation.content.hasMediaType
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.AssistChip
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.InputChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.dictation.ComposerDictation
import com.frederikberg.pai.kit.composer.SkillMentions
import com.frederikberg.pai.kit.drafts.ReadingMark
import com.frederikberg.pai.ui.theme.PaiColors

object ComposerTags {
    const val FIELD = "composer-field"
    const val SEND = "composer-send"
    const val MENU = "composer-menu"
    const val MARKS = "composer-marks"
    const val ATTACHMENTS = "composer-attachments"
    const val RESUME = "composer-resume"
    const val PLAYBACK = "composer-menu-playback"
}

/** One file chip above the field. */
data class AttachmentChip(
    val id: String,
    val name: String,
    val state: ChipState,
    /** How a picture going to the model as text stands; null for a file that goes as the file it is. */
    val reading: ReadingMark? = null,
    /** A tap opens the switch for how the picture is sent: its row is on the server and OCR reads it. */
    val canSwitch: Boolean = false,
)

enum class ChipState {
    /** On its way to the draft. */
    Uploading,

    /** On the draft, or another device put it there. */
    Ready,

    /** The upload failed; the bytes still travel with the message, and Retry puts it on the draft. */
    Failed,
}

/** What the plus menu offers; session actions only where a session exists. */
enum class ComposerAction {
    Photo,
    File,
    Camera,
    Stop,
    UndoSend,
    SendNow,
    MoveToBackground,
}

/** What the row above the field says about the prompt: what runs, what is mentioned, typos, Claude Code keywords. */
data class PromptMarksView(
    val builtinCommand: String? = null,
    val mentions: List<SkillMentions.Mention> = emptyList(),
    val keywords: List<String> = emptyList(),
    val completions: List<String> = emptyList(),
) {
    val isEmpty: Boolean get() =
        builtinCommand == null && mentions.isEmpty() && keywords.isEmpty() && completions.isEmpty()
}

/**
 * The composer as drawn: the marks row, the attachment chips, the field and its two buttons. The
 * field's text is [field]; whoever hosts the bar keeps it in step with the draft.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ComposerBar(
    field: TextFieldState,
    chips: List<AttachmentChip>,
    marks: PromptMarksView,
    actions: List<ComposerAction>,
    canSend: Boolean,
    onSend: () -> Unit,
    onAction: (ComposerAction) -> Unit,
    onRemoveChip: (String) -> Unit,
    onRetryChip: (String) -> Unit,
    onFixMention: (SkillMentions.Mention) -> Unit,
    onComplete: (String) -> Unit,
    onPasteImages: (List<android.net.Uri>) -> Unit,
    modifier: Modifier = Modifier,
    /** A chip of a picture whose switch can be pressed was tapped. */
    onOpenChip: (String) -> Unit = {},
    placeholder: String = stringResource(R.string.compose_placeholder),
    dictation: ComposerDictation? = null,
    /** Whether the session's replies are read aloud; null where the menu does not offer the switch (no session to switch it for). */
    playbackOn: Boolean? = null,
    onTogglePlayback: () -> Unit = {},
) {
    Surface(modifier = modifier.fillMaxWidth(), tonalElevation = 3.dp) {
        Column(Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            if (!marks.isEmpty) MarksRow(marks, onFixMention, onComplete)
            if (chips.isNotEmpty()) ChipsRow(chips, onRemoveChip, onRetryChip, onOpenChip)
            dictation?.status?.invoke()
            Row(verticalAlignment = Alignment.Bottom) {
                var menuOpen by remember { mutableStateOf(false) }
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.testTag(ComposerTags.MENU)) {
                    Icon(Icons.Filled.Add, contentDescription = stringResource(R.string.compose_more))
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        actions.forEachIndexed { index, action ->
                            if (index > 0 && action == ComposerAction.Stop) HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text(stringResource(action.label())) },
                                onClick = {
                                    menuOpen = false
                                    onAction(action)
                                },
                            )
                        }
                        if (playbackOn != null) {
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        stringResource(
                                            if (playbackOn) {
                                                R.string.sessiontools_playback_turn_off_long
                                            } else {
                                                R.string.sessiontools_playback_turn_on
                                            },
                                        ),
                                    )
                                },
                                onClick = {
                                    menuOpen = false
                                    onTogglePlayback()
                                },
                                modifier = Modifier.testTag(ComposerTags.PLAYBACK),
                            )
                        }
                    }
                }
                val receiver =
                    remember(onPasteImages) {
                        ReceiveContentListener { content ->
                            if (!content.hasMediaType(MediaType.Image)) return@ReceiveContentListener content
                            val images = mutableListOf<android.net.Uri>()
                            val rest = content.consume { item -> item.uri?.also { images += it } != null }
                            if (images.isNotEmpty()) onPasteImages(images)
                            rest
                        }
                    }
                OutlinedTextField(
                    state = field,
                    modifier =
                        Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .contentReceiver(receiver)
                            .testTag(ComposerTags.FIELD),
                    placeholder = { Text(placeholder) },
                    lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 8),
                    shape = RoundedCornerShape(20.dp),
                )
                dictation?.microphone?.invoke()
                val replacesSend = dictation?.replacesSend
                if (replacesSend != null) {
                    replacesSend()
                } else {
                    IconButton(onClick = onSend, enabled = canSend, modifier = Modifier.testTag(ComposerTags.SEND)) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = stringResource(R.string.compose_send))
                    }
                }
            }
        }
    }
}

private fun ComposerAction.label(): Int =
    when (this) {
        ComposerAction.Photo -> R.string.compose_action_photo
        ComposerAction.File -> R.string.compose_action_file
        ComposerAction.Camera -> R.string.compose_action_camera
        ComposerAction.Stop -> R.string.compose_action_stop
        ComposerAction.UndoSend -> R.string.compose_action_undo_send
        ComposerAction.SendNow -> R.string.compose_action_send_now
        ComposerAction.MoveToBackground -> R.string.compose_action_background
    }

@Composable
private fun MarksRow(
    marks: PromptMarksView,
    onFixMention: (SkillMentions.Mention) -> Unit,
    onComplete: (String) -> Unit,
) {
    val roles = PaiColors.roles
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(bottom = 4.dp)
            .testTag(ComposerTags.MARKS),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        marks.completions.forEach { name ->
            AssistChip(onClick = { onComplete(name) }, label = { Text("/$name") })
        }
        val runs = stringResource(R.string.compose_mark_runs)
        marks.builtinCommand?.let { Mark("▶ /$it", MaterialTheme.colorScheme.primary, runs) }
        marks.mentions.forEach { mention ->
            when (mention.kind) {
                SkillMentions.Kind.Runs -> Mark("▶ /${mention.name}", MaterialTheme.colorScheme.primary, runs)
                SkillMentions.Kind.Mention ->
                    Mark(
                        "/${mention.name}",
                        MaterialTheme.colorScheme.onSurfaceVariant,
                        stringResource(R.string.compose_mark_mention),
                    )
                SkillMentions.Kind.NearMiss ->
                    Mark(
                        stringResource(R.string.compose_mark_did_you_mean, mention.name),
                        roles.warn,
                        stringResource(R.string.compose_mark_fix, mention.token, mention.name),
                        onClick = { onFixMention(mention) },
                    )
            }
        }
        val keyword = stringResource(R.string.compose_mark_keyword)
        marks.keywords.forEach { Mark("✨ $it", KEYWORD, keyword) }
    }
}

/** Claude Code's own words, violet so they are never read as a skill. */
private val KEYWORD = Color(0xFF8B5CF6)

@Composable
private fun Mark(
    text: String,
    color: Color,
    description: String,
    onClick: (() -> Unit)? = null,
) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        color = color,
        maxLines = 1,
        modifier =
            Modifier
                .background(color.copy(alpha = 0.14f), RoundedCornerShape(50))
                .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
                .padding(horizontal = 8.dp, vertical = 3.dp)
                .semantics { contentDescription = description },
    )
}

@Composable
private fun ChipsRow(
    chips: List<AttachmentChip>,
    onRemove: (String) -> Unit,
    onRetry: (String) -> Unit,
    onOpen: (String) -> Unit,
) {
    Row(
        Modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(bottom = 4.dp)
            .testTag(ComposerTags.ATTACHMENTS),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        chips.forEach { chip ->
            val label =
                when (chip.state) {
                    ChipState.Uploading -> stringResource(R.string.compose_chip_uploading, chip.name)
                    ChipState.Ready ->
                        when (chip.reading) {
                            null -> chip.name
                            ReadingMark.Text -> stringResource(R.string.compose_chip_text, chip.name)
                            ReadingMark.Reading -> stringResource(R.string.compose_chip_reading, chip.name)
                            ReadingMark.NoText -> stringResource(R.string.compose_chip_no_text, chip.name)
                            ReadingMark.NotRead -> stringResource(R.string.compose_chip_not_read, chip.name)
                        }
                    ChipState.Failed -> stringResource(R.string.compose_chip_failed, chip.name)
                }
            Column(Modifier.widthIn(max = 220.dp)) {
                InputChip(
                    selected = false,
                    onClick = {
                        if (chip.state == ChipState.Failed) {
                            onRetry(chip.id)
                        } else if (chip.canSwitch) {
                            onOpen(chip.id)
                        }
                    },
                    label = { Text(label, maxLines = 1) },
                    leadingIcon =
                        if (chip.state == ChipState.Failed) {
                            { Icon(Icons.Filled.Refresh, contentDescription = stringResource(R.string.compose_retry)) }
                        } else {
                            null
                        },
                    trailingIcon = {
                        IconButton(onClick = { onRemove(chip.id) }) {
                            Icon(
                                Icons.Filled.Close,
                                contentDescription = stringResource(R.string.compose_remove_attachment, chip.name),
                            )
                        }
                    },
                )
                if (chip.reading?.goesAsPicture == true) {
                    Text(
                        stringResource(
                            if (chip.reading == ReadingMark.NoText) {
                                R.string.compose_chip_no_text_problem
                            } else {
                                R.string.compose_chip_not_read_problem
                            },
                        ),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }
        }
    }
}
