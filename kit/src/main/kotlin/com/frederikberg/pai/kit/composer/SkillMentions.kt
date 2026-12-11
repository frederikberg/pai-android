package com.frederikberg.pai.kit.composer

/**
 * Which `/name` tokens in a message Claude Code will treat as skills.
 *
 * The rules are Claude Code's own: a token is a slash, a letter, then letters, digits and `.:-_`, with
 * trailing dots cut off, and it counts only with whitespace or the edge of the text on both sides, so
 * `/dummy,` and `/tmp/x` never do. When the message starts with a slash, the leading run of tokens
 * separated by nothing but whitespace is the invocation chain: those run, everything later is a
 * mention. Only names from the session's own listing count, so a typo is visible here exactly when
 * Claude Code would ignore it. The web composer and the iPhone app answer the same. Offsets are string
 * indices (UTF-16 units).
 */
object SkillMentions {
    enum class Kind { Runs, Mention, NearMiss }

    data class Mention(
        val kind: Kind,
        /** The name as typed, without the slash. */
        val token: String,
        /** The skill it names; for a near miss, the one it was probably meant to be. */
        val name: String,
        /** Where the token sits, slash included: `[start, end)`. */
        val start: Int,
        val end: Int,
    )

    data class Completion(
        /** The partial token at the caret, slash included: `[start, end)`. */
        val start: Int,
        val end: Int,
        val candidates: List<String>,
    )

    private const val NEAR_MISS_SCAN_LIMIT = 32
    private const val MAX_CANDIDATES = 6

    private val tokenPattern = Regex("(^|[\\s。、？！])(/[a-zA-Z][a-zA-Z0-9.:\\-_]*)")

    /** Every skill the text names, in order, each name once. */
    fun find(
        text: String,
        names: List<String>,
    ): List<Mention> {
        val known = names.toSet()
        val result = mutableListOf<Mention>()
        val seen = HashSet<String>()
        var inChain = text.startsWith("/")
        var chainEnd = 0
        var unknownScanned = 0
        for (range in tokens(text)) {
            val runs = inChain && text.substring(chainEnd, range.first).isBlank()
            if (runs) chainEnd = range.last + 1 else inChain = false
            if (!isBounded(text, range)) continue
            val token = text.substring(range.first + 1, range.last + 1)
            if (token in known) {
                if (!seen.add(token)) continue
                result += Mention(if (runs) Kind.Runs else Kind.Mention, token, token, range.first, range.last + 1)
                continue
            }
            // A command at the start may be a built-in or a user-only skill the listing does not name.
            if (runs || unknownScanned >= NEAR_MISS_SCAN_LIMIT || !seen.add("?$token")) continue
            unknownScanned++
            nearestName(token, names)?.let {
                result += Mention(Kind.NearMiss, token, it, range.first, range.last + 1)
            }
        }
        return result
    }

    /** The names a partial `/token` ending at [caret] could complete to: prefix matches on the full name or a plugin skill's bare name. */
    fun completion(
        text: String,
        caret: Int,
        names: List<String>,
    ): Completion? {
        if (caret < 0 || caret > text.length) return null
        if (caret < text.length && !isWhitespace(text[caret])) return null
        var slash = caret - 1
        while (slash >= 0 && isTokenCharacter(text[slash])) slash--
        if (slash < 0 || text[slash] != '/') return null
        if (slash > 0 && !isWhitespace(text[slash - 1])) return null
        val prefix = text.substring(slash + 1, caret)
        val first = prefix.firstOrNull() ?: return null
        if (!(first in 'a'..'z' || first in 'A'..'Z')) return null
        val candidates =
            names
                .filter { name ->
                    name != prefix &&
                        (name.startsWith(prefix) || name.substringAfterLast(':').startsWith(prefix))
                }.sortedWith(compareBy({ it.length }, { it }))
                .take(MAX_CANDIDATES)
        if (candidates.isEmpty()) return null
        return Completion(slash, caret, candidates)
    }

    /** The text with `[start, end)` replaced by `/name` and one space after it (an existing one is stepped over); answers the caret too. */
    fun replace(
        text: String,
        start: Int,
        end: Int,
        name: String,
    ): Pair<String, Int> {
        val before = text.substring(0, start)
        val after = text.substring(end)
        val token = "/$name"
        val tokenEnd = start + token.length
        return when {
            after.startsWith(" ") -> before + token + after to tokenEnd + 1
            after.firstOrNull()?.let(::isWhitespace) == true -> before + token + after to tokenEnd
            else -> "$before$token $after" to tokenEnd + 1
        }
    }

    private fun tokens(text: String): List<IntRange> =
        tokenPattern
            .findAll(text)
            .mapNotNull { match ->
                val group = match.groups[2] ?: return@mapNotNull null
                var last = group.range.last
                while (last > group.range.first && text[last] == '.') last--
                group.range.first..last
            }.toList()

    private fun isBounded(
        text: String,
        range: IntRange,
    ): Boolean =
        (range.first == 0 || isWhitespace(text[range.first - 1])) &&
            (range.last + 1 == text.length || isWhitespace(text[range.last + 1]))

    /** JavaScript's `\s` over one UTF-16 unit: the class Claude Code tests against. */
    fun isWhitespace(c: Char): Boolean = c.isWhitespace() || c == '\uFEFF'

    private fun isTokenCharacter(c: Char) = c in 'a'..'z' || c in 'A'..'Z' || c in '0'..'9' || c in ".:-_"

    /** One edit for a name of up to six letters, two for a longer one, nothing under three; ties go to the alphabetically first. */
    private fun nearestName(
        token: String,
        names: List<String>,
    ): String? {
        if (token.length < 3) return null
        val limit = if (token.length <= 6) 1 else 2
        var best: String? = null
        var bestDistance = limit + 1
        for (name in names) {
            val distance = distance(token, name, limit)
            if (distance < bestDistance || (distance == bestDistance && best != null && name < best)) {
                best = name
                bestDistance = distance
            }
        }
        return best.takeIf { bestDistance <= limit }
    }

    private fun distance(
        a: String,
        b: String,
        limit: Int,
    ): Int {
        if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
        var previous = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val current = IntArray(b.length + 1)
            current[0] = i
            var rowMin = i
            for (j in 1..b.length) {
                val cost = if (a[i - 1] == b[j - 1]) 0 else 1
                current[j] = minOf(previous[j] + 1, current[j - 1] + 1, previous[j - 1] + cost)
                rowMin = minOf(rowMin, current[j])
            }
            if (rowMin > limit) return limit + 1
            previous = current
        }
        return previous[b.length]
    }
}
