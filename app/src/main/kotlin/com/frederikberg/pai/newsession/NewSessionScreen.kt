package com.frederikberg.pai.newsession

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.GuestCreditShare
import com.frederikberg.pai.contract.GuestCreditState
import com.frederikberg.pai.kit.composer.GuestSpace
import com.frederikberg.pai.kit.composer.GuestSpaces
import com.frederikberg.pai.kit.composer.NewSessionPickers
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.kit.composer.percentLeft
import com.frederikberg.pai.sessions.ModelChoice
import com.frederikberg.pai.sessions.SessionModelSheet
import com.frederikberg.pai.sessions.momentOf
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiCard
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import java.time.ZoneId

object NewSessionTags {
    const val CLAUDE_BANNER = "new-session-claude-banner"
    const val FOLDER = "new-session-folder"
    const val KIND = "new-session-kind"
    const val MODEL = "new-session-model"
    const val NO_MEMORY = "new-session-no-memory"
    const val STARTING = "new-session-starting"
    const val REFUSAL = "new-session-refusal"
    const val READERS = "new-session-readers"
    const val CREDIT = "new-session-credit"

    fun space(slug: String) = "new-session-space-$slug"

    fun type(id: String) = "new-session-type-$id"
}

/** A report or a question that would move into the session the first message creates. */
data class TakeOverRow(
    val id: String,
    val title: String,
    val isReport: Boolean,
)

/** What the new-session screen shows. */
data class NewSessionState(
    /** Null while the catalogue is read. */
    val pickers: NewSessionPickers?,
    val loadError: String? = null,
    /** The folder a custom session starts in, null for the type's own. */
    val workingDir: String? = null,
    val claudeSignedOut: Boolean = false,
    /** The first message is queued and the session not created yet. */
    val starting: Boolean = false,
    /** A guest picks no folder, and an ultra-fast chat of theirs is kept in one of their namespaces. */
    val guest: Boolean = false,
    val spaces: List<GuestSpace> = emptyList(),
    /** The namespace the chat would be kept in, null where the person has to say. */
    val space: GuestSpace? = null,
    /** A guest's month of ultra-fast, while it applies to what is chosen. */
    val credit: GuestCreditShare? = null,
    val takeOver: List<TakeOverRow> = emptyList(),
    /** The server's sentence for a first message it did not take; the text is back in the field. */
    val refusal: String? = null,
)

private enum class Choosing { Kind, Model }

/**
 * Starting a session: the first message at the bottom with the keyboard up, and above it what kind of session, which
 * model, which folder, with or without memory. Every choice is kept in the new-session draft, so another device opening
 * the same screen shows them too; the no-memory switch alone stays here.
 */
@Composable
fun NewSessionScreen(
    state: NewSessionState,
    onBack: () -> Unit,
    onType: (String) -> Unit,
    onModel: (String?) -> Unit,
    onThinking: (String?) -> Unit,
    onNoMemory: (Boolean) -> Unit,
    onPickFolder: () -> Unit,
    usageBadge: @Composable () -> Unit,
    composer: @Composable (Modifier) -> Unit,
    onSpace: (String) -> Unit = {},
    onLeaveOut: (TakeOverRow) -> Unit = {},
) {
    var choosing by rememberSaveable { mutableStateOf<Choosing?>(null) }
    PaiScaffold(
        topBar = { PushedBar(stringResource(R.string.sessions_new_title), onBack) },
        bottomBar = { composer(Modifier) },
    ) { padding ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .fillMaxWidth()
                    .heightIn(min = maxHeight)
                    .padding(padding)
                    .padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp, androidx.compose.ui.Alignment.Bottom),
            ) {
                if (state.claudeSignedOut) {
                    NoticeCard(
                        stringResource(R.string.compose_claude_signed_out),
                        Modifier.testTag(NewSessionTags.CLAUDE_BANNER),
                        hue = PaiHue.Red,
                        icon = PaiIcons.warning,
                    )
                }
                state.loadError?.let { NoticeCard(it, hue = PaiHue.Red, icon = PaiIcons.warning) }
                if (state.takeOver.isNotEmpty()) TakeOver(state.takeOver, onLeaveOut)
                val pickers = state.pickers
                if (pickers == null) {
                    if (state.loadError == null) LoadingText()
                } else {
                    Choices(state, pickers, usageBadge, onSpace, onNoMemory, onPickFolder) { choosing = it }
                }
                state.credit?.let { Credit(it) }
                state.refusal?.let {
                    NoticeCard(it, Modifier.testTag(NewSessionTags.REFUSAL), icon = PaiIcons.warning)
                }
                if (state.starting) {
                    Text(
                        stringResource(R.string.sessions_new_starting),
                        style = PaiType.body2,
                        color = PaiColors.current.accentText,
                        modifier = Modifier.testTag(NewSessionTags.STARTING),
                    )
                }
            }
        }
    }
    val pickers = state.pickers ?: return
    when (choosing) {
        Choosing.Kind -> KindSheet(state, pickers, onType) { choosing = null }
        Choosing.Model -> NewModelSheet(pickers, onModel, onThinking) { choosing = null }
        null -> Unit
    }
}

@Composable
private fun Choices(
    state: NewSessionState,
    pickers: NewSessionPickers,
    usageBadge: @Composable () -> Unit,
    onSpace: (String) -> Unit,
    onNoMemory: (Boolean) -> Unit,
    onPickFolder: () -> Unit,
    onChoose: (Choosing) -> Unit,
) {
    val ultrafast = state.workingDir == null && pickers.selectedType == GuestSpaces.ULTRAFAST_TYPE
    PaiGroup {
        if (pickers.types.size > 1) {
            PaiRow(
                title = stringResource(R.string.sessions_new_kind),
                value =
                    if (state.workingDir != null) {
                        stringResource(R.string.sessions_new_folder)
                    } else {
                        pickers.types.firstOrNull { it.id == pickers.selectedType }?.name
                    },
                leading = { PaiIcon(PaiIcons.forum, null) },
                opens = RowOpens.Place,
                modifier = Modifier.testTag(NewSessionTags.KIND),
                onClick = { onChoose(Choosing.Kind) },
            )
        }
        if (state.guest && ultrafast && state.spaces.size > 1) SavedIn(state, onSpace)
        PaiRow(
            title = stringResource(R.string.sessions_new_model),
            value = modelValue(pickers),
            marks = { usageBadge() },
            leading = { PaiIcon(R.drawable.ic_neurology, null) },
            opens = RowOpens.Place,
            modifier = Modifier.testTag(NewSessionTags.MODEL),
            onClick = { onChoose(Choosing.Model) },
        )
        if (!state.guest) {
            PaiRow(
                title = stringResource(R.string.sessions_new_folder),
                value = state.workingDir?.let(::folderName) ?: stringResource(R.string.sessions_new_folder_default),
                leading = { PaiIcon(PaiIcons.folder, null) },
                opens = RowOpens.Place,
                modifier = Modifier.testTag(NewSessionTags.FOLDER),
                onClick = onPickFolder,
            )
        }
        PaiSwitchRow(
            stringResource(R.string.compose_no_memory),
            pickers.noMemory,
            onNoMemory,
            Modifier.testTag(NewSessionTags.NO_MEMORY),
            second = stringResource(R.string.sessions_new_no_memory_explained),
            leading = { PaiIcon(PaiIcons.visibilityOff, null) },
        )
    }
}

/** Which of a guest's namespaces keeps the chat, and who can read it there. */
@Composable
private fun SavedIn(
    state: NewSessionState,
    onSpace: (String) -> Unit,
) {
    Column(Modifier.padding(vertical = 10.dp)) {
        Text(
            stringResource(R.string.sessions_new_saved_in),
            style = PaiType.row,
            color = PaiColors.current.on,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp),
        )
        ChipRow {
            state.spaces.forEach { space ->
                PaiChip(
                    space.name,
                    Modifier.testTag(NewSessionTags.space(space.slug)),
                    selected = state.space?.slug == space.slug,
                    onClick = { onSpace(space.slug) },
                )
            }
        }
        val chosen = state.space
        if (chosen == null || chosen.shared) {
            Text(
                chosen?.let { stringResource(R.string.sessions_new_readers, it.name) }
                    ?: stringResource(R.string.sessions_new_choose_space),
                style = PaiType.body2,
                color = PaiColors.current.on2,
                modifier = Modifier.padding(horizontal = 16.dp).testTag(NewSessionTags.READERS),
            )
        }
    }
}

@Composable
private fun TakeOver(
    rows: List<TakeOverRow>,
    onLeaveOut: (TakeOverRow) -> Unit,
) {
    val reports = rows.count { it.isReport }
    val questions = rows.size - reports
    val reportWords = pluralStringResource(R.plurals.sessions_new_reports, reports, reports)
    val questionWords = pluralStringResource(R.plurals.sessions_new_questions, questions, questions)
    val head =
        when {
            reports > 0 && questions > 0 ->
                stringResource(R.string.sessions_new_takes_over_both, reportWords, questionWords)
            reports > 0 -> stringResource(R.string.sessions_new_takes_over_one, reportWords)
            else -> stringResource(R.string.sessions_new_takes_over_one, questionWords)
        }
    PaiCard {
        Column {
            Text(
                head,
                style = PaiType.label,
                color = PaiColors.current.on2,
                modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 14.dp),
            )
            rows.forEach { row ->
                PaiRow(
                    title = row.title,
                    leading = { PaiIcon(if (row.isReport) PaiIcons.article else PaiIcons.help, null) },
                    trailing = {
                        PaiButton(
                            stringResource(R.string.sessions_new_leave),
                            { onLeaveOut(row) },
                            style = PaiButtonStyle.Text,
                        )
                    },
                )
            }
        }
    }
}

@Composable
private fun KindSheet(
    state: NewSessionState,
    pickers: NewSessionPickers,
    onType: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    PaiSheet(onDismiss, title = stringResource(R.string.sessions_new_kind)) { sheet ->
        PaiGroup(Modifier.padding(horizontal = 16.dp)) {
            pickers.types.forEach { type ->
                PaiRow(
                    title = type.name,
                    trailing = { PaiRadio(state.workingDir == null && pickers.selectedType == type.id) },
                    modifier = Modifier.testTag(NewSessionTags.type(type.id)),
                    onClick = { sheet.close { onType(type.id) } },
                )
            }
        }
    }
}

/** The model a launch runs on, as the row names it. */
@Composable
private fun modelValue(pickers: NewSessionPickers): String {
    val default = pickers.models.firstOrNull { it.id == null }?.label ?: stringResource(R.string.compose_default)
    val chosen = pickers.models.firstOrNull { it.id != null && it.id == pickers.selectedModel }?.label
    val resolved = pickers.resolvedModel?.let { id -> pickers.models.firstOrNull { it.id == id }?.label ?: id }
    return chosen ?: resolved ?: default
}

/** "Default" has no id of its own in the draft; the sheet needs one. */
private const val NO_CHOICE = ""

@Composable
private fun NewModelSheet(
    pickers: NewSessionPickers,
    onModel: (String?) -> Unit,
    onThinking: (String?) -> Unit,
    onDismiss: () -> Unit,
) {
    val default = stringResource(R.string.compose_default)
    val named =
        pickers.resolvedThinking?.let {
            stringResource(R.string.compose_default_named, NewSessionRules.effortLabel(it))
        }
    SessionModelSheet(
        models =
            pickers.models.filterNot { it.disabled }.map {
                ModelChoice(it.id ?: NO_CHOICE, it.label, it.hint)
            },
        selectedModel = pickers.selectedModel ?: NO_CHOICE,
        thinkingLevels =
            if (pickers.effortLevels.isEmpty()) {
                emptyList()
            } else {
                listOf(ModelChoice(NO_CHOICE, named ?: default)) +
                    pickers.effortLevels.map { ModelChoice(it, NewSessionRules.effortLabel(it)) }
            },
        selectedThinking = pickers.selectedThinking ?: NO_CHOICE,
        loaded = true,
        busy = false,
        error = null,
        onModel = { id ->
            onModel(id.ifEmpty { null })
            if (pickers.models
                    .firstOrNull { it.id == id }
                    ?.effortLevels
                    .isNullOrEmpty()
            ) {
                onDismiss()
            }
        },
        onThinking = { onThinking(it.ifEmpty { null }) },
        onDismiss = onDismiss,
        title = stringResource(R.string.sessions_new_model),
        footer = null,
    )
}

/** The month's ultra-fast: a quiet line while there is plenty, a card once something is different. */
@Composable
private fun Credit(share: GuestCreditShare) {
    val words = creditSentence(share)
    val tag = Modifier.testTag(NewSessionTags.CREDIT)
    if (share.state == GuestCreditState.Ok) {
        Text(words, tag.padding(horizontal = 4.dp), style = PaiType.body2, color = PaiColors.current.on2)
    } else {
        NoticeCard(words, tag, icon = PaiIcons.hourglassTop)
    }
}

/** What is left of the month, in words and with the day it refills; never an amount of money. */
@Composable
private fun creditSentence(share: GuestCreditShare): String {
    val day =
        momentOf(share.resetsAt)?.let { PaiTime.longDay(it.atZone(ZoneId.of("UTC")).toLocalDate()) }.orEmpty()
    return when (share.state) {
        GuestCreditState.Paused -> stringResource(R.string.sessions_new_credit_paused, day)
        GuestCreditState.Economy -> stringResource(R.string.sessions_new_credit_economy, day)
        else -> stringResource(R.string.sessions_new_credit_left, share.percentLeft, day)
    }
}

/** The last segment of a folder path, as the row names it. */
private fun folderName(path: String): String = path.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }
