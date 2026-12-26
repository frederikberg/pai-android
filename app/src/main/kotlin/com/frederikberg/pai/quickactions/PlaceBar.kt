package com.frederikberg.pai.quickactions

import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import com.frederikberg.pai.ui.AppHeaderActions
import com.frederikberg.pai.ui.LocalAppHeader
import com.frederikberg.pai.ui.kit.FirstScreenBar
import com.frederikberg.pai.ui.kit.PushedBar

/**
 * The bar of an app that may or may not stand in the navigation bar: a place of the app with its large title and
 * the bell there, an ordinary page with a way back otherwise.
 */
@Composable
fun PlaceBar(
    title: String,
    onBack: () -> Unit,
    subtitle: String? = null,
    actions: @Composable RowScope.() -> Unit = {},
) {
    if (LocalAppHeader.current?.navigationBar == true) {
        FirstScreenBar(title, onBack = onBack, subtitle = subtitle) {
            actions()
            AppHeaderActions()
        }
    } else {
        PushedBar(title, onBack, subtitle = subtitle, actions = actions)
    }
}
