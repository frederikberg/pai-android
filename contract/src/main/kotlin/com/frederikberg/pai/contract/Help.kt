package com.frederikberg.pai.contract

import kotlinx.serialization.Serializable

/**
 * `GET /api/help?client=android`: the welcome guide and the Help page as the server words them for
 * the person signed in. The words are the same on every client; only [HelpEntry.symbol] is drawn by
 * this app.
 */
@Serializable
data class HelpDocument(
    val guide: List<HelpGuideStep>,
    val sections: List<HelpSection>,
)

/** One card of the welcome guide; its entries are drawn as a small legend under the text. */
@Serializable
data class HelpGuideStep(
    val id: String,
    val title: String,
    val text: String,
    val symbol: String? = null,
    val entries: List<HelpEntry> = emptyList(),
)

/** One part of the Help page. */
@Serializable
data class HelpSection(
    val id: String,
    val title: String,
    val lead: String,
    val entries: List<HelpEntry>,
)

/**
 * One thing a person meets on screen, and what it is. [symbol] names a glyph this app maps to its own
 * and draws nothing for when it does not know it; [app] is the app the entry is about, by the id the
 * app list uses, and the entry is left out for a person without that app.
 */
@Serializable
data class HelpEntry(
    val id: String,
    val name: String,
    val text: String,
    val symbol: String? = null,
    val app: String? = null,
)
