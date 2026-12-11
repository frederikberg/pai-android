package com.frederikberg.pai.ui.markdown

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/** Markdown as the transcript draws it, for every screen that shows an agent's words. Draws the text as it is. */
@Composable
fun MarkdownText(
    markdown: String,
    modifier: Modifier = Modifier,
    onLink: (String) -> Unit = {},
) {
    Text(markdown, modifier)
}
