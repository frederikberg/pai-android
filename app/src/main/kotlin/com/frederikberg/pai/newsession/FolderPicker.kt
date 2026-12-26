package com.frederikberg.pai.newsession

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.composer.FolderBrowser
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiSheet
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType

object FolderPickerTags {
    const val CHOOSE = "folder-picker-choose"
    const val UP = "folder-picker-up"
}

/**
 * Choosing the folder a session starts in: the favourites first, then the folders inside the one
 * shown. Opening a folder lists it; "Use this folder" takes the one shown.
 */
@Composable
fun FolderPicker(
    browser: FolderBrowser,
    onOpen: (String) -> Unit,
    onChoose: (String) -> Unit,
    onFavorite: (String, Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val here = browser.listing?.path
    PaiSheet(
        onDismiss,
        title = stringResource(R.string.sessions_new_folder),
        subtitle = here,
        footer = { sheet ->
            PaiButton(
                stringResource(R.string.compose_folder_use),
                { here?.let { path -> sheet.close { onChoose(path) } } },
                Modifier.fillMaxWidth().testTag(FolderPickerTags.CHOOSE),
                enabled = here != null && !browser.loading,
            )
        },
    ) {
        browser.error?.let {
            Text(it, style = PaiType.body2, color = PaiColors.current.red.text, modifier = Modifier.padding(20.dp))
        }
        if (browser.favorites.isNotEmpty()) {
            PaiGroup(Modifier.padding(horizontal = 16.dp)) {
                browser.favorites.forEach { path ->
                    Folder(path, path, favorite = true, { onOpen(path) }, { onFavorite(path, false) })
                }
            }
            SectionLabel(stringResource(R.string.sessions_new_folder))
        }
        PaiGroup(Modifier.padding(horizontal = 16.dp)) {
            browser.parent?.let { parent ->
                PaiRow(
                    title = stringResource(R.string.compose_folder_up),
                    leading = { PaiIcon(PaiIcons.arrowUpward, null) },
                    modifier = Modifier.testTag(FolderPickerTags.UP),
                    onClick = { onOpen(parent) },
                )
            }
            browser.listing?.directories.orEmpty().forEach { name ->
                val path = (here?.trimEnd('/') ?: "") + "/" + name
                Folder(
                    name,
                    path,
                    favorite = path in browser.favorites,
                    { onOpen(path) },
                    { onFavorite(path, path !in browser.favorites) },
                )
            }
        }
    }
}

@Composable
private fun Folder(
    label: String,
    path: String,
    favorite: Boolean,
    onOpen: () -> Unit,
    onFavorite: () -> Unit,
) = PaiRow(
    title = label,
    leading = { PaiIcon(Sign.Folder.icon, null) },
    trailing = {
        PaiIconButton(
            if (favorite) PaiIcons.starFill else PaiIcons.star,
            stringResource(
                if (favorite) R.string.compose_folder_unfavorite else R.string.compose_folder_favorite,
                path,
            ),
            onFavorite,
            tint = if (favorite) PaiColors.current.accentText else PaiColors.current.on3,
        )
    },
    onClick = onOpen,
)
