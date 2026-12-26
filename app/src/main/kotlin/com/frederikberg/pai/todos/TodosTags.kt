package com.frederikberg.pai.todos

object TodosTags {
    const val PAGE = "todos-page"
    const val LIST = "todos-list"
    const val MORE = "todos-more"
    const val ADD = "todos-add"
    const val ADD_SHEET = "todos-add-sheet"
    const val ADD_FIELD = "todos-add-field"
    const val ADD_BODY = "todos-add-body"
    const val ADD_CHIPS = "todos-add-chips"
    const val ADD_FULL = "todos-add-full"
    const val ADD_SEND = "todos-add-send"
    const val ADD_UNDO = "todos-add-undo"
    const val DESK = "todos-desk"
    const val DESK_MORE = "todos-desk-more"
    const val SELECTION = "todos-selection"
    const val PICK_DONE = "todos-pick-done"
    const val TAG_FIELD = "todos-tag-field"
    const val CALENDAR = "todos-calendar-entry"
    const val SHEET = "todos-sheet"
    const val SUBTASK_FIELD = "todos-subtask-field"
    const val ENCRYPT_NEW = "todos-encrypt-new"
    const val LENGTH_FIELD = "todos-length-field"
    const val REPEAT_OWN = "todos-repeat-own"
    const val TITLE = "todos-title"
    const val DESCRIPTION = "todos-description"
    const val DESCRIPTION_FIELD = "todos-description-field"
    const val DESCRIPTION_DONE = "todos-description-done"
    const val ADD_SUBTASK = "todos-add-subtask"
    const val SHEET_MORE = "todos-sheet-more"
    const val PARENT_FIELD = "todos-parent-field"
    const val KEEP_MINE = "todos-keep-mine"
    const val DECRYPT_CONFIRM = "todos-decrypt-confirm"

    const val GO_TO = "todos-go-to"
    const val GO_TO_FIELD = "todos-go-to-field"
    const val NEW_LIST = "todos-new-list"
    const val DAYS = "todos-days"
    const val SEARCH_FIELD = "todos-search-field"
    const val SEARCH_RESULTS = "todos-search-results"
    const val SEARCH_ADD = "todos-search-add"
    const val ARRANGE = "todos-arrange"
    const val NAME = "todos-name"
    const val COLOUR = "todos-colour"
    const val SYMBOL = "todos-symbol"
    const val ADD_PERSON = "todos-add-person"
    const val SHARE = "todos-share"
    const val SHARE_MAIL = "todos-share-mail"
    const val LEAVE = "todos-leave"
    const val ARCHIVE = "todos-archive"
    const val REMOVE = "todos-remove"
    const val CONFIRM = "todos-confirm"
    const val MERGE = "todos-merge"
    const val DELETE = "todos-delete"
    const val QUERY = "todos-query"
    const val SAVE = "todos-save"

    fun settings(what: String) = "todos-settings-$what"

    fun page(key: String) = "todos-open-$key"

    fun row(id: String) = "todos-row-$id"

    fun tick(id: String) = "todos-tick-$id"

    /** A row of the todo's fields, by its name: `when`, `reminder`, `tags`, `more`, ... */
    fun field(name: String) = "todos-field-$name"

    /** An entry of the todo's menu. */
    const val HISTORY = "todos-history"

    fun change(id: String) = "todos-change-$id"

    fun undo(change: String) = "todos-undo-$change"

    fun action(name: String) = "todos-action-$name"

    fun bulk(what: String) = "todos-bulk-$what"
}
