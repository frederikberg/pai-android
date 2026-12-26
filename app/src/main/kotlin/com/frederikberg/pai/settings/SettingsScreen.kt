package com.frederikberg.pai.settings

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.MeResponse
import com.frederikberg.pai.kit.settings.SettingsPage
import com.frederikberg.pai.ui.kit.FirstScreenBar
import com.frederikberg.pai.ui.kit.IconSquare
import com.frederikberg.pai.ui.kit.PaiCard
import com.frederikberg.pai.ui.kit.PaiRow
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.ReportProblemEntry
import com.frederikberg.pai.ui.kit.RowOpens
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType

object SettingsTags {
    fun page(page: SettingsPage) = "settings-page-${page.id}"

    const val ACCOUNT = "settings-account"
}

/** The person, then help, their settings pages and the app's version. */
@Composable
fun SettingsScreen(
    pages: List<SettingsPage>,
    serverUrl: String,
    me: MeResponse?,
    isOwner: Boolean,
    versionName: String,
    themeLabel: String,
    onPage: (SettingsPage) -> Unit,
    onAccount: () -> Unit,
    onBack: () -> Unit,
) {
    PaiScaffold(topBar = { FirstScreenBar(stringResource(R.string.settings_title), onBack = onBack) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            PersonCard(serverUrl, me, isOwner, Modifier.testTag(SettingsTags.ACCOUNT), onAccount)
            // Before the pages: whoever has a problem finds the way to say so without scrolling.
            PageSection(stringResource(R.string.settings_help)) {
                PageRow(SettingsPage.Help, null) { onPage(SettingsPage.Help) }
                ReportProblemEntry(squareIcon = true)
            }
            PageSection(stringResource(R.string.settings_yours)) {
                pages.filter { it != SettingsPage.Help }.forEach { page ->
                    PageRow(page, themeLabel.takeIf { page == SettingsPage.Appearance }) { onPage(page) }
                }
            }
            Text(
                stringResource(R.string.settings_version_line, versionName),
                style = PaiType.meta,
                color = PaiColors.current.on3,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth().padding(vertical = 20.dp),
            )
        }
    }
}

/** Who is signed in to which server, with their initials in a circle. */
@Composable
fun PersonCard(
    serverUrl: String,
    me: MeResponse?,
    isOwner: Boolean,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null,
) {
    val colors = PaiColors.current
    val name = me?.personName()
    val host = serverUrl.substringAfter("://").trimEnd('/')
    PaiCard(modifier.padding(vertical = 4.dp)) {
        Row(
            Modifier
                .fillMaxWidth()
                .then(if (onClick == null) Modifier else Modifier.clickable(role = Role.Button, onClick = onClick))
                .padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Box(Modifier.size(48.dp).background(colors.accent, CircleShape), contentAlignment = Alignment.Center) {
                Text(initials(name.orEmpty()), style = PaiType.row, color = colors.onAccent)
            }
            Column(Modifier.weight(1f)) {
                if (name != null) Text(name, style = PaiType.row, color = colors.on)
                val role = stringResource(if (isOwner) R.string.settings_role_owner else R.string.settings_role_guest)
                Text(
                    if (me == null) host else stringResource(R.string.settings_person_line, role, host),
                    style = PaiType.body2,
                    color = colors.on2,
                )
            }
        }
    }
}

/**
 * The person's name, else the address they signed in with; null where the server knows them only by the sign-in
 * provider's number for them.
 */
internal fun MeResponse.personName(): String? =
    displayName?.takeIf { it.isNotBlank() } ?: identity.takeIf { '@' in it }

private fun initials(name: String): String =
    name
        .substringBefore('@')
        .split(' ', '.')
        .filter { it.isNotBlank() }
        .let { words -> listOfNotNull(words.firstOrNull(), words.drop(1).lastOrNull()) }
        .joinToString("") { it.take(1).uppercase() }

@Composable
private fun PageRow(
    page: SettingsPage,
    value: String?,
    onClick: () -> Unit,
) {
    PaiRow(
        title = stringResource(page.title),
        modifier = Modifier.testTag(SettingsTags.page(page)),
        leading = { IconSquare(page.icon, page.hue, size = 32.dp) },
        value = value,
        opens = RowOpens.Place,
        onClick = onClick,
    )
}
