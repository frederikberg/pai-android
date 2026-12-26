package com.frederikberg.pai.nav

import com.frederikberg.pai.kit.nav.TodoDoor
import kotlinx.serialization.Serializable

/**
 * Every destination of the signed-in app, declared here for every area so that no area adds one to
 * a shared file. Serializable so the back stack survives process death; ids only, since a route can
 * be restored long after what it named has changed.
 */
sealed interface Route {
    /** A page there is one of: opening it while it is in front changes nothing. */
    sealed interface OnePage : Route

    /** The start screen: the apps this person may open. */
    @Serializable
    data object Start : OnePage

    @Serializable
    data object Sessions : OnePage

    /**
     * One session's transcript. [messageId] is where to jump once it is open; [notificationId] names a
     * notification whose place in the transcript is resolved on open; [search] opens it with the search up.
     */
    @Serializable
    data class Session(
        val id: String,
        val messageId: Long? = null,
        val notificationId: String? = null,
        val search: Boolean = false,
    ) : Route

    /** A file a session's transcript names, [path] as the transcript gives it, tapped in message [messageId] when known. */
    @Serializable
    data class FileViewer(
        val sessionId: String,
        val path: String,
        val messageId: Long? = null,
    ) : Route

    /**
     * Starting a session. [type] chooses the session type when it is offered, [dictate] starts with the microphone,
     * [attachUris] are files to attach (content addresses this app may read).
     */
    @Serializable
    data class NewSession(
        val type: String? = null,
        val dictate: Boolean = false,
        val attachUris: List<String> = emptyList(),
    ) : Route

    /** What there is to know about a session: its model, folder, tokens, id. */
    @Serializable
    data class SessionDetails(
        val id: String,
    ) : Route

    /** One message, answer or step of a session in full, to read and select; [key] is its row in the transcript. */
    @Serializable
    data class FullText(
        val sessionId: String,
        val key: String,
    ) : Route

    /** A table of an answer on a screen of its own: the [index]th table of the row [key]. */
    @Serializable
    data class TableViewer(
        val sessionId: String,
        val key: String,
        val index: Int,
    ) : Route

    /** What the person sent before, to use again in the session [sessionId] (null: in a new one). */
    @Serializable
    data class PastMessages(
        val sessionId: String? = null,
    ) : Route

    @Serializable
    data class PastRecordings(
        val sessionId: String? = null,
    ) : Route

    /** A note that is not sent by itself, kept until it is emptied; it can go onto the message in [sessionId] (null: a new one) as a file. */
    @Serializable
    data class TemporaryNote(
        val sessionId: String? = null,
    ) : Route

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
    data object Usage : OnePage

    @Serializable
    data object Settings : OnePage

    /** One page of a person's settings, named by the category the server's registry groups it under. */
    @Serializable
    data class SettingsPage(
        val category: String,
    ) : Route

    /** Devices and sign-ins. */
    @Serializable
    data object SignIns : OnePage

    /** Name, role, server and signing out. */
    @Serializable
    data object Account : OnePage

    /** Saying what went wrong; [sessionId] is the session it is about, when it was opened from one. */
    @Serializable
    data class ReportProblem(
        val sessionId: String? = null,
    ) : Route

    /** The tiles that do one thing each; [camera] takes a picture for a new session at once. */
    @Serializable
    data class QuickActions(
        val camera: Boolean = false,
    ) : OnePage

    /** The Reports app, on its first tab or on [tab]. */
    @Serializable
    data class Reports(
        val tab: String? = null,
    ) : Route {
        companion object {
            const val OPEN_ITEMS = "open-items"
        }
    }

    @Serializable
    data class Report(
        val id: String,
    ) : Route

    /** The Alarm app; [alarmId] is the alarm a ringing push named, which opening it stops; [create] opens a new one. */
    @Serializable
    data class Alarm(
        val alarmId: String? = null,
        val create: Boolean = false,
    ) : Route

    /** How long an alarm rings and how often it comes back. */
    @Serializable
    data object AlarmRingSettings : OnePage

    @Serializable
    data object Weather : OnePage

    /** Todos' home, with the todo numbered [todo] or the [door] opened over it. */
    @Serializable
    data class Todos(
        val todo: Int? = null,
        val door: TodoDoor? = null,
    ) : Route

    @Serializable
    data object TodosSearch : OnePage

    /** Todos' own settings, on [page] when one is named. */
    @Serializable
    data class TodosSettings(
        val page: String? = null,
    ) : Route

    /** One view (`v/<id>`) or list (`l/<id>`) of Todos, the web app's own path shape, with [todo] opened over it. */
    @Serializable
    data class TodosPage(
        val key: String,
        val todo: Int? = null,
    ) : Route

    /** The Calendar section of Todos: connecting a calendar and what each link does. */
    @Serializable
    data object TodosCalendar : OnePage
}
