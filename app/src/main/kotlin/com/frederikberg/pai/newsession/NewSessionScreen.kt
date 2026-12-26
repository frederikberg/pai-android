package com.frederikberg.pai.newsession

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.GuestCredit
import com.frederikberg.pai.contract.GuestCreditShare
import com.frederikberg.pai.contract.GuestCreditState
import com.frederikberg.pai.contract.SessionType
import com.frederikberg.pai.kit.composer.GuestSpace
import com.frederikberg.pai.kit.composer.GuestSpaces
import com.frederikberg.pai.kit.composer.ModelLabels
import com.frederikberg.pai.kit.composer.ModelPicker
import com.frederikberg.pai.kit.composer.NewSessionPickers
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.kit.composer.Thing
import com.frederikberg.pai.kit.openitems.AddToMessage
import com.frederikberg.pai.kit.usage.ultrafastAllowance
import com.frederikberg.pai.sessions.ChoiceSection
import com.frederikberg.pai.sessions.ModelChoice
import com.frederikberg.pai.sessions.SessionModelSheet
import com.frederikberg.pai.sessions.modelSections
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiShapes
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.usage.usageSentence

object NewSessionTags {
    const val CLAUDE_BANNER = "new-session-claude-banner"
    const val FOLDER = "new-session-folder"
    const val KIND = "new-session-kind"
    const val MODEL = "new-session-model"
    const val NO_MEMORY = "new-session-no-memory"
    const val READERS = "new-session-readers"
    const val CREDIT = "new-session-credit"
    const val STRIP = "new-session-strip"
    const val OPTIONS = "new-session-options"
    const val ULTRAFAST = "new-session-ultrafast"
    const val START_NOTE = "new-session-start-note"

    fun space(slug: String) = "new-session-space-$slug"

    fun type(id: String) = "new-session-type-$id"
}

/** What the new-session screen shows. */
data class NewSessionState(
    /** Null while the catalogue is read. */
    val pickers: NewSessionPickers?,
    val loadError: String? = null,
    /** The folder a custom session starts in, null for the type's own. */
    val workingDir: String? = null,
    val claudeSignedOut: Boolean = false,
    /** The first message is on its way: it stands above the message box, and what it was sent with is settled. */
    val starting: Boolean = false,
    /** An ultra-fast chat of a guest is kept in one of their namespaces. */
    val guest: Boolean = false,
    val spaces: List<GuestSpace> = emptyList(),
    /** The namespace an ultra-fast chat would be kept in, null where the person has to say. */
    val space: GuestSpace? = null,
    /** A guest's month of ultra-fast, while it applies to what is chosen. */
    val credit: GuestCreditShare? = null,
    val goesAlong: List<GoesAlongRow> = emptyList(),
    /** What Add to message would do for the picks among what goes along. */
    val addPicks: AddToMessage = AddToMessage.Disabled,
) {
    val isUltrafast: Boolean get() = workingDir == null && pickers?.selectedType == GuestSpaces.ULTRAFAST_TYPE

    /** A guest is asked who can read the chat and how fast it answers; everybody else picks among kinds of session. */
    val simple: Boolean get() = guest && spaces.isNotEmpty() && GuestSpaces.areAll(pickers?.types.orEmpty())

    /** The namespace the chat would be kept in, whichever way it is started. */
    val keptIn: GuestSpace?
        get() = if (isUltrafast) space else spaces.firstOrNull { GuestSpaces.typeOf(it.slug) == pickers?.selectedType }
}

private enum class Choosing { Kind, Model }

/** The most of the room above the message box that what goes along takes, and the least it needs for a row. */
private const val BLOCK_SHARE = 0.6f
private val BLOCK_LEAST = 144.dp
private val STRIP_FULL_FROM = 360.dp

/**
 * Starting a session is writing the first message. Above the message box stands only what has to be known before it is
 * sent: who can read the chat, what comes along, and in a line what differs from the usual. The choices behind that line
 * (how fast, which model, which folder, with or without memory) unfold under it. They are kept in the new-session draft,
 * so another device opening the same screen shows them too; the no-memory switch alone stays here.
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
    onTakeOff: (List<Thing>) -> Unit = {},
    onOpenThing: (Thing) -> Unit = {},
    onAddPicks: () -> Unit = {},
) {
    var choosing by rememberSaveable { mutableStateOf<Choosing?>(null) }
    var options by rememberSaveable { mutableStateOf(false) }
    val keyboard = LocalSoftwareKeyboardController.current
    PaiScaffold(
        topBar = { PushedBar(stringResource(R.string.sessions_new_title), onBack) },
        bottomBar = { composer(Modifier) },
    ) { padding ->
        if (state.starting) return@PaiScaffold
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val room = maxOf(maxHeight * BLOCK_SHARE, BLOCK_LEAST)
            // With the keyboard up on a small phone, or large text, the strip must leave the choices their room.
            val short = maxHeight < STRIP_FULL_FROM * LocalDensity.current.fontScale
            Column(Modifier.fillMaxSize().padding(padding)) {
                BoxWithConstraints(Modifier.weight(1f)) {
                    AboveMessageBox(
                        least = maxHeight,
                        invitation = { Invitation() },
                        modifier =
                            Modifier
                                // From its end: what stands right above the message box is seen first where not all of it fits.
                                .verticalScroll(rememberScrollState(Int.MAX_VALUE))
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            if (state.claudeSignedOut) {
                                NoticeCard(
                                    stringResource(R.string.compose_claude_signed_out),
                                    Modifier.testTag(NewSessionTags.CLAUDE_BANNER),
                                    hue = PaiHue.Red,
                                    icon = Sign.Warning.icon,
                                )
                            }
                            state.loadError?.let { NoticeCard(it, hue = PaiHue.Red, icon = Sign.Warning.icon) }
                            val pickers = state.pickers
                            if (pickers == null) {
                                if (state.loadError == null) LoadingText()
                            } else {
                                PaiGroup {
                                    Readers(state, onSpace, onType)
                                    PaiRow(
                                        title = stringResource(R.string.sessions_new_options),
                                        second = differences(state, pickers),
                                        leading = { PaiIcon(PaiIcons.moreHoriz, null) },
                                        opens = RowOpens.Here(options),
                                        modifier = Modifier.testTag(NewSessionTags.OPTIONS),
                                        onClick = {
                                            options = !options
                                            // The choices need the room the keyboard holds.
                                            if (options) keyboard?.hide()
                                        },
                                    )
                                    if (options) {
                                        Choices(state, pickers, usageBadge, onSpace, onType, onNoMemory, onPickFolder) {
                                            choosing = it
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                // Outside the scroll, like what goes along: in sight whenever it is there, keyboard or not.
                if (state.isUltrafast) {
                    UltrafastStrip(state.credit, short, Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                        options = true
                        keyboard?.hide()
                    }
                }
                if (state.goesAlong.isNotEmpty()) {
                    Box(Modifier.padding(start = 16.dp, end = 16.dp, top = 8.dp)) {
                        GoesAlongBlock(state.goesAlong, state.addPicks, room, onOpenThing, onTakeOff, onAddPicks)
                    }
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

/**
 * The [invitation] at the top and what has to be known at the bottom of a height of at least [least]. Where the two
 * do not fit, the invitation is left out whole: cut in half by what stands under it, it reads as a fault.
 */
@Composable
private fun AboveMessageBox(
    least: Dp,
    invitation: @Composable () -> Unit,
    modifier: Modifier = Modifier,
    block: @Composable () -> Unit,
) {
    Layout(listOf(invitation, block), modifier) { (top, bottom), constraints ->
        val free = constraints.copy(minHeight = 0, maxHeight = Constraints.Infinity)
        val known = bottom.map { it.measure(free) }
        val asks = top.map { it.measure(free) }
        val taken = known.sumOf { it.height }
        val asked = asks.sumOf { it.height }
        val fits = taken + asked <= least.roundToPx()
        val height = maxOf(taken, least.roundToPx())
        layout(constraints.maxWidth, height) {
            if (fits) asks.forEach { it.place(0, 0) }
            var y = height - taken
            known.forEach {
                it.place(0, y)
                y += it.height
            }
        }
    }
}

/** What the empty screen says: that anything can be asked. */
@Composable
private fun Invitation() {
    Column(
        Modifier.fillMaxWidth().padding(vertical = 24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PaiIcon(PaiIcons.autoAwesome, null, tint = PaiColors.current.assistant, size = 32.dp)
        Text(
            stringResource(R.string.sessions_new_invitation),
            style = PaiType.title,
            color = PaiColors.current.on,
            textAlign = TextAlign.Center,
        )
    }
}

/**
 * That the message will start an ultra-fast chat, above the message box: what that is, and for a guest the month.
 * A tap opens the choices.
 */
@Composable
private fun UltrafastStrip(
    credit: GuestCreditShare?,
    /** Little room: the name and the month only. */
    short: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    val colors = PaiColors.current
    Row(
        modifier
            .fillMaxWidth()
            .clip(PaiShapes.card)
            .background(colors.green.container)
            .clickable(role = Role.Button, onClick = onClick)
            .padding(horizontal = 16.dp, vertical = if (short) 8.dp else 10.dp)
            .testTag(NewSessionTags.STRIP),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PaiIcon(Sign.Ultrafast.icon, null, tint = colors.green.text, size = 20.dp)
        Column {
            Text(
                stringResource(R.string.sessions_kind_ultrafast_chat),
                style = PaiType.body2.copy(fontWeight = FontWeight.SemiBold),
                color = colors.green.text,
            )
            if (!short) {
                Text(stringResource(R.string.sessions_kind_ultrafast_about), style = PaiType.body2, color = colors.on)
            }
            credit?.let {
                Text(
                    creditSentence(it),
                    style = PaiType.meta,
                    color = if (it.state == GuestCreditState.Ok) colors.on2 else PaiColors.roles.paceText(it.level),
                    modifier = Modifier.testTag(NewSessionTags.CREDIT),
                )
            }
        }
    }
}

/** What is chosen beside the usual, so that nothing about the next chat is a surprise; else what the choices are about. */
@Composable
private fun differences(
    state: NewSessionState,
    pickers: NewSessionPickers,
): String {
    val kind = pickers.types.firstOrNull { it.id == pickers.selectedType }?.name
    val words =
        listOfNotNull(
            state.workingDir?.let(::folderName),
            kind?.takeIf { state.workingDir == null && pickers.types.size > 1 && (state.isUltrafast || !state.simple) },
            pickers.models.firstOrNull { it.id != null && it.id == pickers.selectedModel }?.label,
            stringResource(R.string.compose_no_memory).takeIf { pickers.noMemory },
        )
    return if (words.isEmpty()) stringResource(R.string.sessions_new_options_about) else words.joinToString(" · ")
}

@Composable
private fun Choices(
    state: NewSessionState,
    pickers: NewSessionPickers,
    usageBadge: @Composable () -> Unit,
    onSpace: (String) -> Unit,
    onType: (String) -> Unit,
    onNoMemory: (Boolean) -> Unit,
    onPickFolder: () -> Unit,
    onChoose: (Choosing) -> Unit,
) {
    Column {
        val ultrafast = pickers.types.firstOrNull { it.id == GuestSpaces.ULTRAFAST_TYPE }
        if (state.simple && ultrafast != null) {
            PaiSwitchRow(
                ultrafast.name,
                state.isUltrafast,
                { on ->
                    // The chat stays with the people it was for: only how fast it answers changes.
                    val slug = (state.keptIn ?: state.spaces.first()).slug
                    if (on) {
                        state.keptIn?.let { onSpace(it.slug) }
                        onType(ultrafast.id)
                    } else {
                        onType(GuestSpaces.typeOf(slug))
                    }
                },
                Modifier.testTag(NewSessionTags.ULTRAFAST),
                second = stringResource(R.string.sessions_new_ultrafast_explained),
                leading = { KindIcon(ultrafast) },
            )
        } else if (pickers.types.size > 1) {
            PaiRow(
                title = stringResource(R.string.sessions_new_kind),
                value =
                    if (state.workingDir != null) {
                        stringResource(R.string.sessions_new_folder)
                    } else {
                        pickers.types.firstOrNull { it.id == pickers.selectedType }?.name
                    },
                leading = {
                    val chosen = pickers.types.firstOrNull { it.id == pickers.selectedType }
                    if (state.workingDir != null) {
                        PaiIcon(Sign.Folder.icon, null)
                    } else {
                        chosen?.let { KindIcon(it) }
                    }
                },
                opens = RowOpens.Place,
                modifier = Modifier.testTag(NewSessionTags.KIND),
                onClick = { onChoose(Choosing.Kind) },
            )
        }
        PaiRow(
            title = stringResource(R.string.sessions_new_model),
            // Under the name, since what is left of a budget is a sentence and needs the row's width.
            second = modelValue(pickers),
            marks = { usageBadge() },
            leading = { PaiIcon(Sign.Model.icon, null) },
            opens = RowOpens.Place,
            modifier = Modifier.testTag(NewSessionTags.MODEL),
            onClick = { onChoose(Choosing.Model) },
        )
        PaiRow(
            title = stringResource(R.string.sessions_new_folder),
            value = state.workingDir?.let(::folderName) ?: stringResource(R.string.sessions_new_folder_default),
            leading = { PaiIcon(Sign.Folder.icon, null) },
            opens = RowOpens.Place,
            modifier = Modifier.testTag(NewSessionTags.FOLDER),
            onClick = onPickFolder,
        )
        PaiSwitchRow(
            stringResource(R.string.compose_no_memory),
            pickers.noMemory,
            onNoMemory,
            Modifier.testTag(NewSessionTags.NO_MEMORY),
            second = stringResource(R.string.sessions_new_no_memory_explained),
            leading = { PaiIcon(Sign.NoMemory.icon, null) },
        )
    }
    pickers.startNote?.let {
        Text(
            it,
            style = PaiType.body2,
            color = PaiColors.current.on2,
            modifier =
                Modifier
                    .padding(
                        start = 16.dp,
                        top = 8.dp,
                        end = 16.dp,
                        bottom = 14.dp,
                    ).testTag(NewSessionTags.START_NOTE),
        )
    }
}

/**
 * Who can read the chat, wherever that is a question: a choice among a guest's namespaces, or a word that their only one
 * is shared. A guest whose chats nobody else reads sees nothing of it.
 */
@Composable
private fun Readers(
    state: NewSessionState,
    onSpace: (String) -> Unit,
    onType: (String) -> Unit,
) {
    val kept = state.keptIn
    if (!state.simple || (state.spaces.size < 2 && kept?.shared != true && state.workingDir == null)) return
    Column(Modifier.padding(vertical = 10.dp)) {
        Text(
            when {
                state.workingDir != null -> stringResource(R.string.sessions_new_readers_folder)
                kept == null -> stringResource(R.string.sessions_new_choose_space)
                kept.shared -> stringResource(R.string.sessions_new_readers, kept.name)
                else -> stringResource(R.string.sessions_new_readers_only_you)
            },
            style = PaiType.row,
            color = PaiColors.current.on,
            modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 4.dp).testTag(NewSessionTags.READERS),
        )
        ChipRow {
            state.spaces.forEach { space ->
                PaiChip(
                    space.name,
                    Modifier.testTag(NewSessionTags.space(space.slug)),
                    icon = if (space.shared) PaiIcons.group else PaiIcons.lock,
                    selected = state.workingDir == null && kept?.slug == space.slug,
                    onClick = {
                        if (state.isUltrafast) {
                            onSpace(
                                space.slug,
                            )
                        } else {
                            onType(GuestSpaces.typeOf(space.slug))
                        }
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
                    leading = { KindIcon(type) },
                    trailing = { PaiRadio(state.workingDir == null && pickers.selectedType == type.id) },
                    modifier = Modifier.testTag(NewSessionTags.type(type.id)),
                    onClick = { sheet.close { onType(type.id) } },
                )
            }
        }
    }
}

/** A kind of session by its sign, in the sign's colour; a kind without one by the server's own emoji. */
@Composable
private fun KindIcon(type: SessionType) {
    val sign = Sign.ofSessionType(type.id, type.sign)
    if (sign != null) PaiIcon(sign.icon, null, tint = sign.tint) else Text(type.icon, style = PaiType.row)
}

/** The model a launch runs on, as the row names it. */
@Composable
private fun modelValue(pickers: NewSessionPickers): String {
    val default = pickers.models.firstOrNull { it.id == null }?.label ?: stringResource(R.string.compose_default)
    val chosen = pickers.models.firstOrNull { it.id != null && it.id == pickers.selectedModel }?.chosenLabel
    val resolved = pickers.resolvedModel?.let { id -> pickers.models.firstOrNull { it.id == id }?.chosenLabel ?: id }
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
    val shown = pickers.models.filterNot { it.disabled }
    val rest = shown.filter { it.id != null }
    val labels = rest.associate { it.id to it.label }
    val choices =
        if (rest.any { it.info == null }) {
            // An ultra-fast session's models differ by who answers them, not by engine.
            ModelPicker.byPayer(rest, { it.payer }, pickers.apiGroups).map { (group, items) ->
                ChoiceSection(
                    items.map { ModelChoice(it.id.orEmpty(), it.label, it.hint, about = it.previewNote) },
                    heading = group?.label,
                )
            }
        } else {
            modelSections(rest.mapNotNull { it.info }, pickers.groups, pickers.offer) {
                labels[it.id] ?: ModelLabels.pickerLabel(it)
            }
        }
    SessionModelSheet(
        sections =
            listOf(ChoiceSection(shown.filter { it.id == null }.map { ModelChoice(NO_CHOICE, it.label) })) + choices,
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

/** The month of ultra-fast in the sentence every place says it in; a spent one is followed by what stays. */
@Composable
private fun creditSentence(share: GuestCreditShare): String {
    val context = LocalContext.current
    val allowance = ultrafastAllowance(GuestCredit(enabled = true, share = share)) ?: return ""
    val words = usageSentence(context, allowance)
    return if (allowance.credit == GuestCreditState.Paused) {
        stringResource(R.string.sessions_new_credit_paused, words)
    } else {
        words
    }
}

/** The last segment of a folder path, as the row names it. */
private fun folderName(path: String): String = path.trimEnd('/').substringAfterLast('/').ifEmpty { "/" }
