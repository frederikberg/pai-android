package com.frederikberg.pai.settings

import android.media.AudioDeviceInfo
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.SettingSchema
import com.frederikberg.pai.contract.VoiceSttMode
import com.frederikberg.pai.kit.settings.SettingsState
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRadio
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiSwitchRow
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.kit.SectionLabel
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.util.Locale

object MicrophoneTags {
    const val MICROPHONE = "microphone-device"
    const val SILENCE = "microphone-silence"
    const val LANGUAGE = "microphone-language"
    const val FILLERS = "microphone-fillers"
    const val WORD = "microphone-word"
    const val ADD_WORD = "microphone-add-word"

    fun mode(mode: String) = "microphone-mode-$mode"

    fun pause(seconds: Int?) = "microphone-pause-${seconds ?: "off"}"

    fun removeWord(word: String) = "microphone-remove-$word"
}

private const val MODE = "recording_mode"
private const val LANGUAGE = "stt_language"
private const val FILLERS = "stt_no_verbatim"
private const val PAUSE = "stt_batch_pause_s"
private const val WORDS = "stt_keyterms"

/** The languages offered beside "detected"; a code set elsewhere is shown and kept too. */
private val LANGUAGES = listOf("de", "en", "fr", "es", "it", "nl", "pl", "pt", "ru", "tr", "uk", "ar")

private val PAUSES = listOf(2, 3, 5, 10)

/**
 * How this phone listens (its own), and how what is dictated is written down (the person's, on every device). Only what
 * the server's registry names is drawn.
 */
@Composable
fun MicrophonePage(
    state: SettingsState,
    inputs: List<PhoneInput>,
    chosen: String?,
    ignoreSilence: Boolean,
    onInput: (String?) -> Unit,
    onIgnoreSilence: (Boolean) -> Unit,
    onWrite: (String, JsonElement) -> Unit,
) {
    var picking by rememberSaveable { mutableStateOf(false) }
    var pickingLanguage by rememberSaveable { mutableStateOf(false) }
    PageSection(stringResource(R.string.settings_this_phone), stringResource(R.string.settings_microphone_intro)) {
        PaiRow(
            title = stringResource(R.string.settings_microphone_device),
            modifier = Modifier.testTag(MicrophoneTags.MICROPHONE),
            second =
                inputs.firstOrNull { it.key == chosen }?.let { inputName(it) }
                    ?: stringResource(R.string.settings_microphone_default),
            opens = RowOpens.Place,
            onClick = { picking = true },
        )
        PaiSwitchRow(
            stringResource(R.string.settings_microphone_silence),
            ignoreSilence,
            onIgnoreSilence,
            Modifier.testTag(MicrophoneTags.SILENCE),
            second = stringResource(R.string.settings_microphone_silence_help),
        )
    }
    val mode = state.schema[MODE]
    val selectedMode = state.text(MODE)
    if (mode != null) {
        SectionLabel(stringResource(R.string.settings_microphone_mode), inset = 4.dp)
        PageIntro(mode.help)
        ChipRow {
            mode.choices.orEmpty().forEach { choice ->
                PaiChip(
                    when (choice) {
                        VoiceSttMode.Live.raw -> stringResource(R.string.settings_microphone_live)
                        VoiceSttMode.Batch.raw -> stringResource(R.string.settings_microphone_batch)
                        else -> choice
                    },
                    Modifier.testTag(MicrophoneTags.mode(choice)),
                    selected = selectedMode == choice,
                    onClick = { onWrite(MODE, JsonPrimitive(choice)) },
                )
            }
        }
    }
    val pause = state.schema[PAUSE]
    if (pause != null && selectedMode == VoiceSttMode.Batch.raw) {
        Pauses(pause, (state.value(PAUSE) as? JsonPrimitive)?.intOrNull) {
            onWrite(PAUSE, it?.let(::JsonPrimitive) ?: JsonNull)
        }
    }
    val language = state.text(LANGUAGE)
    val words = state.schema[WORDS]
    if (LANGUAGE in state.schema || FILLERS in state.schema) {
        PageSection(stringResource(R.string.settings_microphone_text), stringResource(R.string.settings_everywhere)) {
            state.schema[LANGUAGE]?.let {
                PaiRow(
                    title = it.label,
                    modifier = Modifier.testTag(MicrophoneTags.LANGUAGE),
                    value = languageName(language),
                    opens = RowOpens.Place,
                    onClick = { pickingLanguage = true },
                )
            }
            state.schema[FILLERS]?.let {
                PaiSwitchRow(
                    it.label,
                    state.isOn(FILLERS),
                    { on -> onWrite(FILLERS, JsonPrimitive(on)) },
                    Modifier.testTag(MicrophoneTags.FILLERS),
                    second = it.help,
                )
            }
        }
    }
    if (words != null) Words(words, state.list(WORDS)) { onWrite(WORDS, JsonArray(it.map(::JsonPrimitive))) }

    if (picking) {
        Choices(
            title = stringResource(R.string.settings_microphone_device),
            options =
                listOf<Pair<String?, String>>(null to stringResource(R.string.settings_microphone_default)) +
                    inputs.map { it.key to inputName(it) },
            selected = chosen,
            onDismiss = { picking = false },
            onPick = onInput,
        )
    }
    if (pickingLanguage) {
        Choices(
            title = state.schema[LANGUAGE]?.label.orEmpty(),
            options =
                (listOf<String?>(null) + (LANGUAGES + listOfNotNull(language)).distinct())
                    .map { it to languageName(it) },
            selected = language,
            onDismiss = { pickingLanguage = false },
            onPick = { onWrite(LANGUAGE, it?.let(::JsonPrimitive) ?: JsonNull) },
        )
    }
}

private fun SettingsState.value(key: String): JsonElement? = person[key] ?: schema[key]?.default

private fun SettingsState.text(key: String): String? = (value(key) as? JsonPrimitive)?.contentOrNull

private fun SettingsState.list(key: String): List<String> =
    (value(key) as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.orEmpty()

@Composable
private fun languageName(code: String?): String =
    if (code == null) {
        stringResource(R.string.settings_microphone_detect)
    } else {
        Locale.forLanguageTag(code).getDisplayLanguage(LocalConfiguration.current.locales[0]).ifBlank { code }
    }

@Composable
private fun inputName(input: PhoneInput): String =
    when (input.type) {
        AudioDeviceInfo.TYPE_BUILTIN_MIC -> stringResource(R.string.settings_microphone_builtin)
        AudioDeviceInfo.TYPE_BLUETOOTH_SCO -> stringResource(R.string.settings_microphone_bluetooth, input.name)
        AudioDeviceInfo.TYPE_WIRED_HEADSET -> stringResource(R.string.settings_microphone_headset)
        else -> stringResource(R.string.settings_microphone_usb, input.name)
    }

@Composable
private fun Choices(
    title: String,
    options: List<Pair<String?, String>>,
    selected: String?,
    onDismiss: () -> Unit,
    onPick: (String?) -> Unit,
) {
    PaiSheet(onDismiss = onDismiss, title = title) { sheet ->
        PageSection(null, modifier = Modifier.padding(horizontal = 16.dp)) {
            options.forEach { (key, label) ->
                PaiRow(
                    title = label,
                    trailing = { PaiRadio(key == selected) },
                    onClick = { sheet.close { onPick(key) } },
                )
            }
        }
    }
}

@Composable
private fun Pauses(
    schema: SettingSchema,
    selected: Int?,
    onPick: (Int?) -> Unit,
) {
    val offered =
        (PAUSES + listOfNotNull(selected))
            .filter { it >= (schema.min ?: 0.0) && it <= (schema.max ?: Double.MAX_VALUE) }
            .distinct()
            .sorted()
    SectionLabel(stringResource(R.string.settings_microphone_pause), inset = 4.dp)
    PageIntro(schema.help)
    ChipRow {
        (listOf<Int?>(null) + offered).forEach { seconds ->
            PaiChip(
                if (seconds == null) {
                    stringResource(R.string.settings_microphone_pause_off)
                } else {
                    stringResource(R.string.settings_seconds, seconds)
                },
                Modifier.testTag(MicrophoneTags.pause(seconds)),
                selected = seconds == selected,
                onClick = { onPick(seconds) },
            )
        }
    }
}

@Composable
private fun Words(
    schema: SettingSchema,
    words: List<String>,
    onWords: (List<String>) -> Unit,
) {
    val typed = remember { TextFieldState() }
    // A word the server refuses comes back into the field, so it is corrected rather than typed again.
    var sent by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(words) {
        val word = sent ?: return@LaunchedEffect
        if (word !in words && typed.text.isEmpty()) typed.setTextAndPlaceCursorAtEnd(word)
    }

    fun add() {
        val word = typed.text.toString().trim()
        if (word.isEmpty()) return
        if (word !in words) onWords(words + word)
        sent = word
        typed.clearText()
    }

    SectionLabel(stringResource(R.string.settings_microphone_words), inset = 4.dp)
    PageIntro(listOfNotNull(schema.help, schema.warning).joinToString(" "))
    Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(bottom = 8.dp)) {
        if (words.isNotEmpty()) {
            PageSection(null) {
                words.forEach { word ->
                    PaiRow(
                        title = word,
                        trailing = {
                            PaiIconButton(
                                PaiIcons.close,
                                stringResource(R.string.settings_microphone_remove, word),
                                {
                                    sent = null
                                    onWords(words - word)
                                },
                                Modifier.testTag(MicrophoneTags.removeWord(word)),
                            )
                        },
                    )
                }
            }
        }
        PaiField(
            state = typed,
            placeholder = stringResource(R.string.settings_microphone_add_hint),
            modifier = Modifier.testTag(MicrophoneTags.WORD),
            onKeyboardAction = { add() },
        )
        PaiButton(
            stringResource(R.string.settings_microphone_add),
            ::add,
            Modifier.testTag(MicrophoneTags.ADD_WORD),
            style = PaiButtonStyle.Tonal,
            icon = PaiIcons.add,
            enabled = typed.text.isNotBlank(),
        )
    }
}
