package com.frederikberg.pai.ui

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.kit.FirstScreenBar
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType

object PlaceholderTags {
    const val SCREEN = "placeholder"
}

/** A destination whose screen is not built: its title, Back, and a line saying so. */
@Composable
fun PlaceholderScreen(
    title: String,
    onBack: () -> Unit,
) {
    PaiScaffold(topBar = { FirstScreenBar(title, onBack = onBack) { AppHeaderActions() } }) { padding ->
        Box(
            Modifier.fillMaxSize().padding(padding).testTag(PlaceholderTags.SCREEN),
            contentAlignment = Alignment.Center,
        ) {
            Text(stringResource(R.string.not_available_yet), style = PaiType.body, color = PaiColors.current.on2)
        }
    }
}
