package com.frederikberg.pai.sessions

/** Test tags of the session list screen. */
object SessionsTags {
    const val LIST = "sessions-list"
    const val SEARCH = "sessions-search"
    const val SEARCH_FIELD = "sessions-search-field"
    const val SEARCH_CLOSE = "sessions-search-close"
    const val NEW = "sessions-new"
    const val SETTINGS = "sessions-settings"
    const val FILTERS = "sessions-filters"
    const val HIDE_CLOSED = "sessions-hide-closed"
    const val HIDE_CLOSED_CHIP = "sessions-hide-closed-chip"
    const val WINDOW = "sessions-window"
    const val WINDOW_CHIP = "sessions-window-chip"
    const val MODE_TEXT = "sessions-mode-text"
    const val MODE_MEANING = "sessions-mode-meaning"
    const val STATUS = "sessions-status"
    const val EMPTY = "sessions-empty"
    const val RETRY = "sessions-retry"
    const val LESS_LIKELY = "sessions-less-likely"
    const val ACTIONS = "sessions-actions"
    const val ACTION_RENAME = "sessions-action-rename"
    const val ACTION_PIN = "sessions-action-pin"
    const val ACTION_RESUME = "sessions-action-resume"
    const val ACTION_PICTURES_AS_TEXT = "sessions-action-pictures-as-text"
    const val ACTION_COMPACT = "sessions-action-compact"
    const val ACTION_CLOSE = "sessions-action-close"
    const val ACTION_DELETE = "sessions-action-delete"
    const val CONFIRM = "sessions-confirm"
    const val RENAME_FIELD = "sessions-rename-field"
    const val RENAME_FOLLOW = "sessions-rename-follow"
    const val RENAME_SAVE = "sessions-rename-save"

    fun row(sessionId: String) = "sessions-row-$sessionId"

    fun scope(wire: String) = "sessions-scope-$wire"

    fun window(name: String) = "sessions-window-$name"
}
