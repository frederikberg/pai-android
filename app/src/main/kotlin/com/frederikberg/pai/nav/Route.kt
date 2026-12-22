package com.frederikberg.pai.nav

import kotlinx.serialization.Serializable

/**
 * Every destination of the signed-in app, declared here for every area so that no area adds one to
 * a shared file. Serializable so the back stack survives process death; ids only, since a route can
 * be restored long after what it named has changed.
 */
sealed interface Route {
    /** The start screen: the apps this person may open. */
    @Serializable
    data object Start : Route

    @Serializable
    data object Sessions : Route

    /**
     * One session's transcript. [messageId] is where to jump once it is open; [notificationId] names a
     * notification whose place in the transcript is resolved on open.
     */
    @Serializable
    data class Session(
        val id: String,
        val messageId: Long? = null,
        val notificationId: String? = null,
    ) : Route

    /** A file a session's transcript names, [path] as the transcript gives it, tapped in message [messageId] when known. */
    @Serializable
    data class FileViewer(
        val sessionId: String,
        val path: String,
        val messageId: Long? = null,
    ) : Route

    @Serializable
    data object NewSession : Route

    /** The subagents a session started. */
    @Serializable
    data class Subagents(
        val parentId: String,
    ) : Route

    @Serializable
    data class Terminal(
        val sessionId: String,
    ) : Route

    /** The notification centre; [notificationId] is one to open from there, resolved to its session if it has one. */
    @Serializable
    data class Notifications(
        val notificationId: String? = null,
    ) : Route

    @Serializable
    data object Usage : Route

    @Serializable
    data object Settings : Route

    /** One page of a person's settings, named by the category the server's registry groups it under. */
    @Serializable
    data class SettingsPage(
        val category: String,
    ) : Route

    /** Devices and sign-ins. */
    @Serializable
    data object SignIns : Route

    @Serializable
    data object OpenItems : Route

    @Serializable
    data object Reports : Route

    @Serializable
    data class Report(
        val id: String,
    ) : Route

    /** The Alarm app; [alarmId] is the alarm a ringing push named, which opening it stops. */
    @Serializable
    data class Alarm(
        val alarmId: String? = null,
    ) : Route

    @Serializable
    data object Weather : Route

    /** Todos' home, with the todo numbered [todo] opened over it. */
    @Serializable
    data class Todos(
        val todo: Int? = null,
    ) : Route

    /** One view (`v/<id>`) or list (`l/<id>`) of Todos, the web app's own path shape, with [todo] opened over it. */
    @Serializable
    data class TodosPage(
        val key: String,
        val todo: Int? = null,
    ) : Route

    /** The Calendar section of Todos: connecting a calendar and what each link does. */
    @Serializable
    data object TodosCalendar : Route
}
