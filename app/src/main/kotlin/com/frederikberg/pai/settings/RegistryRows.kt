package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.settings.ParsedSetting
import com.frederikberg.pai.kit.settings.SettingControl
import com.frederikberg.pai.kit.settings.SettingField
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive

object RegistryTags {
    fun row(key: String) = "registry-$key"

    fun save(key: String) = "registry-save-$key"

    fun field(key: String) = "registry-field-$key"
}

/** What a registry row asks of its page: write [value] to [key]; [optimistic] shows it before the server answers. */
fun interface RegistryWrite {
    fun write(
        key: String,
        value: JsonElement,
        optimistic: Boolean,
    )
}

/** The rows of [fields], each drawn by the control its key's kind calls for. */
@Composable
fun RegistryRows(
    fields: List<SettingField>,
    onWrite: RegistryWrite,
) {
    fields.forEach { RegistryRow(it, onWrite) }
}

/** One registry key: switches and choices save when changed; text, numbers, lists and JSON when Save is pressed. */
@Composable
fun RegistryRow(
    field: SettingField,
    onWrite: RegistryWrite,
) {
    Column(Modifier.fillMaxWidth().testTag(RegistryTags.row(field.key)), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        when (field.control) {
            SettingControl.Toggle ->
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Label(field, Modifier.weight(1f))
                    Switch(checked = field.isOn, onCheckedChange = { onWrite.write(field.key, JsonPrimitive(it), true) })
                }
            SettingControl.Choice -> {
                Label(field, Modifier)
                ChoiceChips(field, onWrite)
            }
            SettingControl.OptionalNumber -> {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Label(field, Modifier.weight(1f))
                    Switch(
                        checked = field.isNumberOn,
                        onCheckedChange = { onWrite.write(field.key, if (it) field.valueWhenTurnedOn else JsonNull, true) },
                    )
                }
                if (field.isNumberOn) TypedField(field, onWrite)
            }
            SettingControl.Number, SettingControl.Text, SettingControl.List, SettingControl.Json -> {
                Label(field, Modifier)
                TypedField(field, onWrite)
            }
        }
        field.warning?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
    }
}

@Composable
private fun Label(
    field: SettingField,
    modifier: Modifier,
) {
    Column(modifier) {
        Text(field.label, style = MaterialTheme.typography.bodyLarge)
        if (field.help.isNotBlank()) {
            Text(field.help, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChoiceChips(
    field: SettingField,
    onWrite: RegistryWrite,
) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        field.schema.choices.orEmpty().forEach { choice ->
            FilterChip(
                selected = field.choice == choice,
                onClick = { onWrite.write(field.key, JsonPrimitive(choice), true) },
                label = { Text(SettingField.choiceLabel(choice)) },
            )
        }
    }
}

/** Typed text kept across a refusal: it is reset only when the stored value changes under it. */
@Composable
private fun TypedField(
    field: SettingField,
    onWrite: RegistryWrite,
) {
    var text by rememberSaveable(field.key, field.storedText) { mutableStateOf(field.storedText) }
    val parsed = field.parse(text)
    val problem = (parsed as? ParsedSetting.Invalid)?.problem
    val multiLine = field.control == SettingControl.List || field.control == SettingControl.Json
    OutlinedTextField(
        value = text,
        onValueChange = { text = it },
        singleLine = !multiLine,
        isError = problem != null && text.isNotBlank(),
        supportingText = {
            val shown = problem?.takeIf { text.isNotBlank() }
            when {
                shown != null -> Text(stringResource(shown.text))
                field.control == SettingControl.List -> Text(stringResource(R.string.settings_list_hint))
            }
        },
        modifier = Modifier.fillMaxWidth().testTag(RegistryTags.field(field.key)),
    )
    Button(
        onClick = { (parsed as? ParsedSetting.Value)?.let { onWrite.write(field.key, it.value, false) } },
        enabled = parsed is ParsedSetting.Value && text != field.storedText,
        modifier = Modifier.testTag(RegistryTags.save(field.key)),
    ) { Text(stringResource(R.string.settings_save)) }
}
