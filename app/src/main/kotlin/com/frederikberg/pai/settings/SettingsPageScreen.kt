package com.frederikberg.pai.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.paddingAboveKeyboard

object SettingsPageTags {
    const val REFUSAL = "settings-refusal"
    const val LOADING = "settings-loading"
    const val RETRY = "settings-retry"
}

/** The frame of one settings page: title, Back, and the last refused write shown above what was being edited. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsPageFrame(
    title: String,
    refusal: String?,
    onBack: () -> Unit,
    content: @Composable ColumnScope.() -> Unit,
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text(title) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
                    }
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().paddingAboveKeyboard(padding)) {
            refusal?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.error,
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp).testTag(SettingsPageTags.REFUSAL),
                )
            }
            Column(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .verticalScroll(rememberScrollState())
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
                content = content,
            )
        }
    }
}

/** A titled group of rows; [scope] says whose the choice is, [footer] what it does. */
@Composable
fun PageSection(
    title: String,
    scope: String?,
    footer: String? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (scope == null) title else "$title · $scope",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary,
        )
        content()
        footer?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** What a page that reads the registry shows before the server has answered, or when it cannot. */
@Composable
fun LoadPlaceholder(
    loadError: String?,
    onRetry: () -> Unit,
) {
    if (loadError == null) {
        Text(stringResource(R.string.settings_loading), modifier = Modifier.testTag(SettingsPageTags.LOADING))
    } else {
        Text(stringResource(R.string.settings_load_failed, loadError), color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = onRetry, modifier = Modifier.testTag(SettingsPageTags.RETRY)) {
            Text(stringResource(R.string.settings_retry))
        }
    }
}
