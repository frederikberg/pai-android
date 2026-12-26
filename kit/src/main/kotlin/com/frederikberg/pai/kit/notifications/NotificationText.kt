package com.frederikberg.pai.kit.notifications

import com.frederikberg.pai.contract.NotificationKind
import com.frederikberg.pai.contract.NotificationKindInfo
import com.frederikberg.pai.contract.PaiNotification
import com.frederikberg.pai.kit.openitems.DecisionMarkers
import com.frederikberg.pai.kit.openitems.ReplyPart

/**
 * The title a list, a banner and the tray show: a scheduled run is led by what a person calls it, the task's name or
 * else its session's, never the server's lower-case short form of it.
 */
val PaiNotification.listTitle: String
    get() {
        val slug = runSlug?.takeIf { it.isNotBlank() } ?: return title
        val name = taskName?.takeIf { it.isNotBlank() } ?: sessionTitle?.takeIf { it.isNotBlank() } ?: slug
        return "$name · $title"
    }

/** The body as a list shows it: an agent's without the open items it embeds (they lead the reply already). */
val PaiNotification.listBody: String
    get() =
        if (kind == NotificationKind.Agent) {
            DecisionMarkers
                .split(body)
                .filterIsInstance<ReplyPart.Text>()
                .joinToString("") { it.markdown }
                .trim()
        } else {
            body
        }

val PaiNotification.isUnread: Boolean get() = readAt == null

/** The kind id a row belongs to: the row's own `channel`, else the served kind that carries its wire kind; null for a kind nobody serves. */
fun PaiNotification.channelIn(kinds: List<NotificationKindInfo>): String? =
    channel ?: kinds.firstOrNull { kind in it.kinds }?.id

/**
 * Markdown read as plain text, for the few clamped lines of a preview: the first lines of an agent's
 * reply would otherwise show as hashes, asterisks and link syntax. Line structure stays, so a clamp
 * counts the same lines the full text has.
 */
fun plainPreview(markdown: String): String =
    markdown
        .lineSequence()
        .filterNot { FENCE.matches(it) }
        .map { line ->
            line
                .replace(BLOCK_PREFIX, "")
                .replace(IMAGE, "$1")
                .replace(LINK, "$1")
                .replace(EMPHASIS, "$2")
                .replace(CODE, "$1")
        }.joinToString("\n")
        .replace(BLANK_RUNS, "\n\n")
        .trim()

private val FENCE = Regex("""^\s*(```|~~~).*$""")
private val BLOCK_PREFIX = Regex("""^\s{0,3}(#{1,6}\s+|>\s?|[-*+]\s+\[[ xX]]\s+)""")
private val IMAGE = Regex("""!\[([^\]]*)]\([^)]*\)""")
private val LINK = Regex("""\[([^\]]+)]\([^)]*\)""")
private val EMPHASIS = Regex("""(\*\*|__|\*|_|~~)(\S(?:.*?\S)?)\1""")
private val CODE = Regex("""`([^`]+)`""")
private val BLANK_RUNS = Regex("""\n{3,}""")
