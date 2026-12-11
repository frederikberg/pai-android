package com.frederikberg.pai.kit.composer

/**
 * Claude Code's own slash commands the composer marks, as opposed to skills. A built-in runs only as
 * the first token of the text, case-sensitively, and takes everything after the first whitespace as
 * its arguments.
 */
object BuiltinCommands {
    val commands = listOf("compact")

    /** The built-in command the text starts with, or null when it does not name one exactly. */
    fun find(text: String): String? {
        if (!text.startsWith("/")) return null
        return commands.firstOrNull { name ->
            val end = name.length + 1
            text.regionMatches(1, name, 0, name.length) && (text.length == end || SkillMentions.isWhitespace(text[end]))
        }
    }
}
