package com.frederikberg.pai.kit.markdown

/**
 * A LaTeX formula as a line of text a person can read: `2 \cdot 23\,\text{kg}` is "2 · 23 kg". Only what a line can
 * say truthfully is translated; a matrix, an unknown command or an unbalanced brace answers null, and the caller shows
 * the formula as it was written.
 */
object FormulaText {
    fun of(latex: String): String? =
        try {
            Reader(latex).all().tidy().takeIf { it.isNotEmpty() }
        } catch (_: Unreadable) {
            null
        }

    private class Unreadable : RuntimeException(null, null, false, false)

    private class Reader(
        private val source: String,
    ) {
        private var at = 0

        fun all(): String = sequence(closing = null)

        private fun sequence(closing: Char?): String {
            val out = StringBuilder()
            while (at < source.length) {
                val c = source[at]
                if (c == closing) {
                    at++
                    return out.toString()
                }
                out.append(
                    when (c) {
                        '}', '&' -> throw Unreadable()
                        '^' -> raised(SUPERSCRIPTS, "^")
                        '_' -> raised(SUBSCRIPTS, "_")
                        else -> piece()
                    },
                )
            }
            if (closing != null) throw Unreadable()
            return out.toString()
        }

        /** One thing: a group in braces, a command with what it takes, or a single character. */
        private fun piece(): String {
            val c = source.getOrNull(at++) ?: throw Unreadable()
            return when {
                c == '{' -> sequence(closing = '}')
                c == '\\' -> command()
                c == '~' -> "\u00A0"
                c == '-' -> "−"
                c == '=' || c == '<' || c == '>' -> " $c "
                c.isWhitespace() -> " "
                else -> c.toString()
            }
        }

        private fun argument(): String {
            while (source.getOrNull(at)?.isWhitespace() == true) at++
            return piece()
        }

        /** What stands in braces, letter for letter: words keep their spaces and their hyphens. */
        private fun words(): String {
            if (source.getOrNull(at) != '{') throw Unreadable()
            val end = source.indexOf('}', at)
            val inner = if (end < 0) throw Unreadable() else source.substring(at + 1, end)
            if (inner.any { it == '{' || it == '\\' || it == '$' }) throw Unreadable()
            at = end + 1
            return inner
        }

        private fun raised(
            letters: Map<Char, Char>,
            sign: String,
        ): String {
            at++
            val inner = argument().tidy()
            return when {
                inner == "°" || inner == "′" -> inner
                inner.isNotEmpty() && inner.all { it in letters } ->
                    inner.map { letters.getValue(it) }.joinToString("")
                inner.length == 1 || sign == "_" -> sign + inner
                else -> "$sign($inner)"
            }
        }

        private fun command(): String {
            val first = source.getOrNull(at) ?: throw Unreadable()
            if (!first.isLetter()) {
                at++
                return when (first) {
                    ',', ':', ';' -> "\u202F"
                    '!' -> ""
                    ' ' -> " "
                    '%', '$', '#', '&', '_', '{', '}' -> first.toString()
                    else -> throw Unreadable()
                }
            }
            val start = at
            while (source.getOrNull(at)?.isLetter() == true) at++
            val name = source.substring(start, at)
            return when (name) {
                "text", "textbf", "textit", "textrm", "mathrm", "operatorname" -> words()
                "mathbf", "mathit", "boxed" -> argument()
                "frac", "dfrac", "tfrac" -> "${bracketed(argument())}/${bracketed(argument())}"
                "sqrt" -> root()
                "left", "right" -> if (source.getOrNull(at) == '.') "".also { at++ } else ""
                "big", "Big", "bigg", "Bigg", "displaystyle" -> ""
                else -> sign(name) ?: OPERATORS[name]?.let { " $it " } ?: throw Unreadable()
            }
        }

        /** A letter or a mark; the space behind its name only ends the name. */
        private fun sign(name: String): String? =
            SIGNS[name]?.also { while (source.getOrNull(at)?.isWhitespace() == true) at++ }

        private fun root(): String {
            // A root of another degree has no sign that reads well in a line.
            if (source.getOrNull(at) == '[') throw Unreadable()
            return "√" + bracketed(argument())
        }

        /** [part] as one thing beside a slash or under a root: in brackets as soon as it is more than one number or word. */
        private fun bracketed(part: String): String {
            val inner = part.tidy()
            if (inner.isEmpty()) throw Unreadable()
            return if (inner.all { it.isLetterOrDigit() || it in ",." }) inner else "($inner)"
        }
    }

    /** Single spaces between the signs, none at the ends. */
    private fun String.tidy(): String = replace(SPACES, " ").trim()

    private val SPACES = Regex(" {2,}")

    private val SUPERSCRIPTS = "0123456789+−=()ni".zip("⁰¹²³⁴⁵⁶⁷⁸⁹⁺⁻⁼⁽⁾ⁿⁱ").toMap()
    private val SUBSCRIPTS = "0123456789+−=()aeioxhklmnpst".zip("₀₁₂₃₄₅₆₇₈₉₊₋₌₍₎ₐₑᵢₒₓₕₖₗₘₙₚₛₜ").toMap()

    /** Signs that stand between two things. */
    private val OPERATORS =
        mapOf(
            "cdot" to "·",
            "times" to "×",
            "div" to "÷",
            "pm" to "±",
            "le" to "≤",
            "leq" to "≤",
            "ge" to "≥",
            "geq" to "≥",
            "ne" to "≠",
            "neq" to "≠",
            "approx" to "≈",
            "equiv" to "≡",
            "sim" to "~",
            "to" to "→",
            "rightarrow" to "→",
            "Rightarrow" to "⇒",
            "implies" to "⇒",
            "in" to "∈",
            "sin" to "sin",
            "cos" to "cos",
            "tan" to "tan",
            "log" to "log",
            "ln" to "ln",
            "min" to "min",
            "max" to "max",
            "quad" to "\u00A0",
            "qquad" to "\u00A0",
        )

    private val SIGNS =
        mapOf(
            "circ" to "°",
            "degree" to "°",
            "prime" to "′",
            "percent" to "%",
            "euro" to "€",
            "infty" to "∞",
            "ldots" to "…",
            "dots" to "…",
            "cdots" to "…",
            "sum" to "∑",
            "Delta" to "Δ",
            "Omega" to "Ω",
            "alpha" to "α",
            "beta" to "β",
            "gamma" to "γ",
            "delta" to "δ",
            "varepsilon" to "ε",
            "epsilon" to "ε",
            "eta" to "η",
            "theta" to "θ",
            "lambda" to "λ",
            "mu" to "μ",
            "pi" to "π",
            "rho" to "ρ",
            "sigma" to "σ",
            "tau" to "τ",
            "varphi" to "φ",
            "phi" to "φ",
            "omega" to "ω",
        )
}
