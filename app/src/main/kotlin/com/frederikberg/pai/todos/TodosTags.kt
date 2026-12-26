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
    const val ENCRYPT_ROW = "todos-encrypt-row"
    const val ENCRYPT_SWITCH = "todos-encrypt-switch"
    const val DECRYPT_CONFIRM = "todos-decrypt-confirm"

    fun page(key: String) = "todos-open-$key"

    fun row(id: String) = "todos-row-$id"

    fun tick(id: String) = "todos-tick-$id"

    fun bulk(what: String) = "todos-bulk-$what"
}
