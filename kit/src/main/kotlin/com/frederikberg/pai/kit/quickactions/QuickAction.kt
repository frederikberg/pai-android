package com.frederikberg.pai.kit.quickactions

import com.frederikberg.pai.kit.stores.Capabilities

/** The session type the server offers to whoever may start ultra-fast chats. */
const val ULTRAFAST_TYPE = "ultrafast"

/**
 * The built-in actions a tile can do. [id] is what the stored arrangement names; [link] is the `pai://`
 * address that does the same from outside the app, null for what only the app itself can do.
 */
enum class QuickAction(
    val id: String,
    val link: String?,
) {
    UltraFast("ultrafast", "pai://createsession/$ULTRAFAST_TYPE"),
    Camera("camera", "pai://quickactions/camera"),
    Session("session", "pai://createsession"),
    NewTodo("new-todo", "pai://todos/add"),
    Todos("todos", "pai://todos"),
    Alarm("alarm", "pai://alarm/new"),
    Weather("weather", "pai://weather"),
    SearchTodos("search-todos", "pai://todos/search"),
    GoTo("goto", "pai://todos/goto"),
    Desk("desk", "pai://todos/desk"),
    OpenItems("open-items", "pai://openitems"),
    Usage("usage", "pai://usage"),
    PausePush("pause-push", null),
    ;

    /**
     * Whether this person may use it. [offered] holds the ids of the session types the server offers them:
     * nothing the server would refuse is ever shown.
     */
    fun isAvailable(
        capabilities: Capabilities,
        offered: Set<String>,
    ): Boolean =
        when (this) {
            UltraFast, Camera -> ULTRAFAST_TYPE in offered
            Session, Usage -> true
            NewTodo, Todos, SearchTodos, GoTo, Desk -> capabilities.canOpenTodos
            Alarm -> capabilities.canOpenAlarm
            Weather -> capabilities.canOpenWeather
            OpenItems -> capabilities.canOpenOpenItems
            PausePush -> capabilities.canRegisterPush
        }

    companion object {
        fun of(id: String): QuickAction? = entries.firstOrNull { it.id == id }
    }
}
