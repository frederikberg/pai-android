package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.kit.LoadingText
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiGroup
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.kit.SectionLabel
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType

object SettingsPageTags {
    const val REFUSAL = "settings-refusal"
    const val LOADING = "settings-loading"
    const val RETRY = "settings-retry"
}

/** The frame of one settings page: title, Back, and the last refused write shown above what was being edited. */
@Composable
fun SettingsPageFrame(
    title: String,
    refusal: String?,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    PaiScaffold(topBar = { PushedBar(title, onBack) }) { padding ->
        Column(
            Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(padding)
                .padding(horizontal = 16.dp),
        ) {
            refusal?.let {
                NoticeCard(it, Modifier.padding(vertical = 4.dp).testTag(SettingsPageTags.REFUSAL), hue = PaiHue.Red)
            }
            content()
        }
    }
}

/** The one sentence that says what the page or the rows under it are for; it stands above what it speaks about. */
@Composable
fun PageIntro(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text,
        style = PaiType.body2,
        color = PaiColors.current.on2,
        modifier = modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp, bottom = 8.dp),
    )
}

/** A named group of [rows]; [intro] says above them what they do. */
@Composable
fun PageSection(
    title: String?,
    intro: String? = null,
    modifier: Modifier = Modifier,
    rows: @Composable () -> Unit,
) {
    Column(modifier) {
        if (title != null) SectionLabel(title, inset = 4.dp)
        if (intro != null) PageIntro(intro)
        PaiGroup(rows = rows)
    }
}

/** What a page that reads the registry shows before the server has answered, or when it cannot. */
@Composable
fun LoadPlaceholder(
    loadError: String?,
    onRetry: () -> Unit,
) {
    if (loadError == null) {
        LoadingText(Modifier.testTag(SettingsPageTags.LOADING))
    } else {
        NoticeCard(
            stringResource(R.string.settings_load_failed, loadError),
            Modifier.testTag(SettingsPageTags.RETRY),
            hue = PaiHue.Red,
            action = NoticeAction(stringResource(R.string.settings_retry), onRetry),
        )
    }
}
