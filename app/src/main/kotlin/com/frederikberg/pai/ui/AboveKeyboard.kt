package com.frederikberg.pai.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Modifier

/**
 * Lays out what a Scaffold holds inside its [scaffold] padding and, while the keyboard is open, directly above it.
 * The keyboard's height includes the navigation bar, which [scaffold] already leaves room for: consuming that
 * padding first keeps the bar from being counted twice.
 */
fun Modifier.paddingAboveKeyboard(scaffold: PaddingValues): Modifier =
    padding(scaffold).consumeWindowInsets(scaffold).imePadding()
