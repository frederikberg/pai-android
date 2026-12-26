package com.frederikberg.pai.kit.nav

import java.net.URI
import java.net.URISyntaxException

/** A page of the Todos app a link names: one view or one list. */
sealed interface TodoPage {
    data class View(
        val id: String,
    ) : TodoPage

    data class List(
        val id: String,
    ) : TodoPage

    /** Todos > Settings > Calendar, where a calendar notice leads. */
    data object Calendar : TodoPage
}

/** What of the Todos app opens over its page. */
enum class TodoDoor {
    /** The line that adds a todo. */
    Add,

    /** The desk, unfolded. */
    Desk,

    Search,

    /** The list of views, lists and tags. */
    GoTo,
}

/**
 * Somewhere in the app that something outside it asked for: a `pai://` link (a shortcut, another
 * app), a tapped notification, or a link to the web app. Carries ids only: a link is kept and opened
 * much later, when anything richer would describe what has since changed.
 */
sealed interface DeepLink {
    /** One session; [messageId] is where to jump once the transcript is open. */
    data class Session(
        val id: String,
        val messageId: Long? = null,
    ) : DeepLink

    /**
     * A notification, named by its own id: its place in the transcript is resolved when it is read,
     * not when it is sent. [sessionId] is set when the link already says which session it belongs to.
     */
    data class Notification(
        val id: String,
        val sessionId: String? = null,
    ) : DeepLink

    data object Sessions : DeepLink

    /** The page that starts a session; [type] is the session type to choose there when it is offered. */
    data class CreateSession(
        val type: String? = null,
    ) : DeepLink

    /** The tiles that do one thing each; [camera] takes a picture for a new session at once. */
    data class QuickActions(
        val camera: Boolean = false,
    ) : DeepLink

    /** The open items, a tab of the Reports app. */
    data object OpenItems : DeepLink

    /** The notification centre. */
    data object Notifications : DeepLink

    /** The Reports app; [id] is one report's page, null the list. */
    data class Reports(
        val id: String? = null,
    ) : DeepLink

    /** The Alarm app; [id] is the alarm a ringing push names, [create] opens the sheet for a new one. */
    data class Alarm(
        val id: String? = null,
        val create: Boolean = false,
    ) : DeepLink

    data object Weather : DeepLink

    data object Usage : DeepLink

    /** Todos: its home ([page] null) or one view or list, with the todo numbered [todo] or [door] opened over it. */
    data class Todos(
        val page: TodoPage? = null,
        val todo: Int? = null,
        val door: TodoDoor? = null,
    ) : DeepLink

    companion object {
        /**
         * Reads a link, or null for anything this app does not understand: a link it cannot place
         * must not open some other screen. Three forms are read:
         *
         * - `pai://session/<id>`, `pai://notification/<id>`, `pai://sessions`, `pai://createsession[/<type>]`,
         *   `pai://quickactions[/camera]`, `pai://notifications`, `pai://reports[/<id>]`, `pai://openitems`,
         *   `pai://alarm[/new]`, `pai://weather`, `pai://usage`, `pai://newtodo` and
         *   `pai://todos[/add|/desk|/search|/goto|/v/<view>|/l/<list>|/t/<number>]`
         *   (also with an empty host: `pai:///session/<id>`);
         * - a web app address, `https://<any host>/<path>`, whose host is not checked: which domain
         *   opens the app is decided by the system's link verification, not here;
         * - the bare path a push carries (`/session/<id>?n=<notification id>`).
         *
         * The paths are `/session/<id>` (with `?m=<message id>` to jump, or `?n=<notification id>`),
         * `/apps/notifications[?a=<notification id>]`, `/apps/reports[/<id>]`, `/apps/alarm`,
         * `/apps/weather`, and `/apps/todos` with `/v/<view>`, `/l/<list>`, `/t/<number>`, `/settings/calendar` and `?t=<number>`.
         */
        fun parse(link: String): DeepLink? {
            val uri =
                try {
                    URI(link.trim())
                } catch (e: URISyntaxException) {
                    return null
                }
            return when (uri.scheme?.lowercase()) {
                "pai" -> fromAppLink(uri)
                "https" -> fromWebPath(uri)
                null -> fromWebPath(uri).takeIf { uri.rawAuthority == null && uri.rawPath.orEmpty().startsWith("/") }
                else -> null
            }
        }

        private fun fromAppLink(uri: URI): DeepLink? {
            val segments = segmentsOf(uri.rawPath).toMutableList()
            uri.rawAuthority?.takeIf { it.isNotEmpty() }?.let { segments.add(0, it) }
            val kind = segments.firstOrNull()?.lowercase() ?: return null
            val single = segments.size == 1
            val id = if (segments.size == 2) decoded(segments[1]) else null
            return when (kind) {
                "session" -> id?.let { Session(it) }
                "notification" -> id?.let { Notification(it) }
                "sessions" -> Sessions.takeIf { single }
                "createsession" -> if (single) CreateSession() else id?.let { CreateSession(it.lowercase()) }
                "quickactions" -> if (single) QuickActions() else QuickActions(camera = true).takeIf { id == "camera" }
                "openitems" -> OpenItems.takeIf { single }
                "notifications" -> Notifications.takeIf { single }
                "alarm" -> if (single) Alarm() else Alarm(create = true).takeIf { id == "new" }
                "weather" -> Weather.takeIf { single }
                "usage" -> Usage.takeIf { single }
                "newtodo" -> Todos(door = TodoDoor.Add).takeIf { single }
                "todos" -> todosLink(segments.drop(1))
                "reports" ->
                    when {
                        single -> Reports()
                        id != null -> Reports(id)
                        else -> null
                    }
                else -> null
            }
        }

        private fun fromWebPath(uri: URI): DeepLink? {
            val segments = segmentsOf(uri.rawPath)
            val query = queryOf(uri.rawQuery)
            return when (segments.firstOrNull()) {
                "session" -> {
                    val sessionId = segments.getOrNull(1)?.let(::decoded)
                    if (segments.size != 2 || sessionId == null) return null
                    val notificationId = query["n"]
                    if (notificationId != null) {
                        Notification(notificationId, sessionId)
                    } else {
                        Session(sessionId, query["m"]?.toLongOrNull()?.takeIf { it > 0 })
                    }
                }
                "apps" -> fromAppPath(segments.drop(1), query)
                else -> null
            }
        }

        private fun fromAppPath(
            segments: List<String>,
            query: Map<String, String>,
        ): DeepLink? {
            val app = segments.firstOrNull() ?: return null
            val single = segments.size == 1
            return when (app) {
                "notifications" -> if (!single) null else query["a"]?.let { Notification(it) } ?: Notifications
                "alarm" -> Alarm().takeIf { single }
                "weather" -> Weather.takeIf { single }
                "reports" ->
                    when {
                        single -> Reports()
                        segments.size == 2 -> decoded(segments[1])?.let { Reports(it) }
                        else -> null
                    }
                "todos" -> todos(segments.drop(1), query["t"])
                else -> null
            }
        }

        private fun todosLink(segments: List<String>): DeepLink? {
            val arg = segments.getOrNull(1)?.let(::decoded)
            return when {
                segments.isEmpty() -> Todos()
                segments.size == 1 ->
                    when (segments.single()) {
                        "add" -> Todos(door = TodoDoor.Add)
                        "desk" -> Todos(door = TodoDoor.Desk)
                        "search" -> Todos(door = TodoDoor.Search)
                        "goto" -> Todos(door = TodoDoor.GoTo)
                        else -> null
                    }
                segments.size != 2 || arg == null -> null
                segments[0] == "v" -> Todos(TodoPage.View(arg))
                segments[0] == "l" -> Todos(TodoPage.List(arg))
                segments[0] == "t" -> positive(arg)?.let { Todos(todo = it) }
                else -> null
            }
        }

        /** A page the phone has no screen for opens the home, still with its todo. */
        private fun todos(
            segments: List<String>,
            todo: String?,
        ): DeepLink {
            val number = positive(todo)
            val arg = segments.getOrNull(1)?.let(::decoded)
            val kind = segments.firstOrNull()
            return when {
                kind == "v" && arg != null -> Todos(TodoPage.View(arg), number)
                kind == "l" && arg != null -> Todos(TodoPage.List(arg), number)
                kind == "t" -> Todos(null, positive(arg) ?: number)
                kind == "settings" && segments.getOrNull(1) == "calendar" -> Todos(TodoPage.Calendar, number)
                else -> Todos(null, number)
            }
        }

        private fun positive(text: String?): Int? =
            text?.takeIf { it.isNotEmpty() && it.all { c -> c in '0'..'9' } }?.toIntOrNull()?.takeIf { it > 0 }

        /** Splits the still-encoded path, so an escaped slash inside an id stays inside it. */
        private fun segmentsOf(rawPath: String?): List<String> = rawPath.orEmpty().split('/').filter { it.isNotEmpty() }

        private fun queryOf(rawQuery: String?): Map<String, String> =
            rawQuery
                .orEmpty()
                .split('&')
                .mapNotNull { pair ->
                    val name = pair.substringBefore('=')
                    val value = decoded(pair.substringAfter('=', ""))
                    if (name.isEmpty() || value == null) null else name to value
                }.toMap()

        /** Percent-decodes one segment; `+` stays a plus. Null for an empty or malformed one. */
        private fun decoded(segment: String): String? {
            val bytes = java.io.ByteArrayOutputStream()
            var i = 0
            while (i < segment.length) {
                val c = segment[i]
                if (c == '%') {
                    if (i + 2 >= segment.length) return null
                    val byte = segment.substring(i + 1, i + 3).toIntOrNull(16) ?: return null
                    bytes.write(byte)
                    i += 3
                } else {
                    bytes.write(c.toString().toByteArray(Charsets.UTF_8))
                    i++
                }
            }
            return bytes.toString(Charsets.UTF_8.name()).takeIf { it.isNotEmpty() }
        }
    }
}
