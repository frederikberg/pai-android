package com.frederikberg.pai.todos

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.AppHeaderActions

/** The bar over every Todos screen: Back and the page's name; the app's first screen also carries the shared header. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TodosTopBar(
    title: String,
    onBack: () -> Unit,
    appHeader: Boolean = false,
) {
    TopAppBar(
        title = { Text(title) },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.back))
            }
        },
        actions = { if (appHeader) AppHeaderActions() },
    )
}
