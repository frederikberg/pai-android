package com.frederikberg.pai.quickactions

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.TodosMe
import com.frederikberg.pai.kit.quickactions.LinkTile
import com.frederikberg.pai.kit.quickactions.PageTile
import com.frederikberg.pai.kit.quickactions.linkAddress
import com.frederikberg.pai.kit.settings.PausePreset
import com.frederikberg.pai.settings.label
import com.frederikberg.pai.settings.pauseLabel
import com.frederikberg.pai.ui.kit.ChipRow
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiChip
import com.frederikberg.pai.ui.kit.PaiField
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType
import java.time.Instant
import java.util.UUID

object QuickSheetTags {
    const val NAME = "quick-link-name"
    const val ADDRESS = "quick-link-address"
    const val SAVE = "quick-link-save"
    const val DELETE = "quick-link-delete"
}

/** Making a link tile, or changing [link]. */
@Composable
fun LinkSheet(
    link: LinkTile?,
    onSave: (LinkTile) -> Unit,
    onDelete: (LinkTile) -> Unit,
    onDismiss: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(link?.name.orEmpty()) }
    var address by rememberSaveable { mutableStateOf(link?.url.orEmpty()) }
    var icon by rememberSaveable { mutableStateOf(link?.icon ?: LINK_ICONS.keys.first()) }
    var hue by rememberSaveable { mutableStateOf(link?.hue ?: PaiHue.Rose.name) }
    val url = linkAddress(address)
    PaiSheet(
        onDismiss = onDismiss,
        title =
            stringResource(if (link == null) R.string.quickactions_add_link else R.string.quickactions_edit_link),
        footer = { sheet ->
            PaiButton(
                stringResource(R.string.quickactions_save),
                {
                    sheet.close {
                        onSave(LinkTile(link?.id ?: UUID.randomUUID().toString(), name.trim(), url!!, icon, hue))
                    }
                },
                Modifier.fillMaxWidth().testTag(QuickSheetTags.SAVE),
                enabled = name.isNotBlank() && url != null,
            )
        },
    ) { sheet ->
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            PaiField(
                value = name,
                onValueChange = { name = it },
                placeholder = stringResource(R.string.quickactions_link_name_hint),
                label = stringResource(R.string.quickactions_link_name),
                modifier = Modifier.testTag(QuickSheetTags.NAME),
            )
            PaiField(
                value = address,
                onValueChange = { address = it },
                placeholder = stringResource(R.string.quickactions_link_address_hint),
                modifier = Modifier.testTag(QuickSheetTags.ADDRESS),
                label = stringResource(R.string.quickactions_link_address),
                error =
                    stringResource(R.string.quickactions_link_address_bad)
                        .takeIf { address.isNotBlank() && url == null },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri),
            )
        }
        SectionLabel(stringResource(R.string.quickactions_link_icon))
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.Center) {
            LINK_ICONS.forEach { (key, drawable) ->
                Choice(
                    selected = key == icon,
                    description = key.replace('_', ' '),
                    onClick = { icon = key },
                ) {
                    PaiIcon(drawable, null, tint = PaiColors.current.on)
                }
            }
        }
        SectionLabel(stringResource(R.string.quickactions_link_colour))
        FlowRow(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.Center) {
            LINK_HUES.forEach { (colour, words) ->
                Choice(
                    selected = colour.name == hue,
                    description = stringResource(words),
                    onClick = { hue = colour.name },
                ) {
                    Box(Modifier.size(28.dp).background(PaiColors.current.hue(colour).solid, CircleShape))
                }
            }
        }
        if (link != null) {
            PaiButton(
                stringResource(R.string.quickactions_delete),
                { sheet.close { onDelete(link) } },
                Modifier.padding(16.dp).testTag(QuickSheetTags.DELETE),
                PaiButtonStyle.Danger,
            )
        }
    }
}

/** A 48 dp round choice, ringed while it is the one. */
@Composable
private fun Choice(
    selected: Boolean,
    description: String,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    Box(
        contentAlignment = Alignment.Center,
        modifier =
            Modifier
                .padding(2.dp)
                .size(48.dp)
                .clip(CircleShape)
                .border(2.dp, if (selected) PaiColors.current.accent else PaiColors.current.card, CircleShape)
                .clickable(role = Role.RadioButton, onClick = onClick)
                .semantics {
                    contentDescription = description
                    this.selected = selected
                },
    ) { content() }
}

/** The person's Todos views and lists, one of which becomes a tile. [me] is null while they are read. */
@Composable
fun PageSheet(
    me: TodosMe?,
    failed: Boolean,
    onPick: (PageTile) -> Unit,
    onDismiss: () -> Unit,
) {
    PaiSheet(onDismiss = onDismiss, title = stringResource(R.string.quickactions_add_page)) { sheet ->
        when {
            failed ->
                Text(
                    stringResource(R.string.quickactions_page_failed),
                    style = PaiType.body,
                    color = PaiColors.current.on2,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            me == null -> LoadingText()
            else -> {
                val views = me.views.map { PageTile("v/${it.id}", it.name) }
                val lists = me.lists.filter { !it.archived }.map { PageTile("l/${it.id}", it.name) }
                val groups = listOf(R.string.quickactions_views to views, R.string.quickactions_lists to lists)
                groups.forEach { (title, pages) ->
                    if (pages.isNotEmpty()) {
                        SectionLabel(stringResource(title))
                        PaiGroup(Modifier.padding(horizontal = 16.dp)) {
                            pages.forEach { page ->
                                PaiRow(title = page.name, onClick = { sheet.close { onPick(page) } })
                            }
                        }
                    }
                }
            }
        }
    }
}

/** Keeping this phone quiet for a while. [pausedUntil] is set while it is. */
@Composable
fun PauseSheet(
    pausedUntil: Instant?,
    onPause: (PausePreset) -> Unit,
    onResume: () -> Unit,
    onDismiss: () -> Unit,
) {
    PaiSheet(
        onDismiss = onDismiss,
        title = stringResource(R.string.quickactions_pause_title),
        subtitle = stringResource(R.string.quickactions_does_phone),
    ) { sheet ->
        if (pausedUntil != null) {
            PaiRow(
                title =
                    stringResource(
                        R.string.settings_device_paused_until,
                        PaiTime.inSentence(LocalContext.current, pausedUntil),
                    ),
                trailing = {
                    PaiButton(
                        stringResource(R.string.settings_device_resume),
                        { sheet.close(onResume) },
                        style = PaiButtonStyle.Tonal,
                    )
                },
            )
        }
        SectionLabel(stringResource(R.string.settings_device_pause))
        ChipRow {
            PausePreset.entries.forEach { preset ->
                PaiChip(pauseLabel(preset), onClick = { sheet.close { onPause(preset) } })
            }
        }
        Text(
            stringResource(R.string.settings_pause_this_phone_intro),
            style = PaiType.meta,
            color = PaiColors.current.on2,
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
        )
    }
}
