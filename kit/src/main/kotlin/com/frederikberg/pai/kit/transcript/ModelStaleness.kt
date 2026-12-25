package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.SessionEngine
import com.frederikberg.pai.contract.SessionModelInfo

/**
 * Whether a running session's live model differs from what its name means now: the catalogue's
 * `model_id` against the id the transcript last reported. A live model of another family says a
 * switch is under way, not that this name moved, so it reads as in step.
 */
data class ModelStaleness(
    val kind: Kind,
    /** The version the name means now, e.g. `5.6`. */
    val target: String,
    /** The model the session actually runs, as a person reads it: `Opus 5.5`. */
    val running: String,
) {
    /** `Update` when the name now means something newer than the session runs, `Back` when older. */
    enum class Kind { Update, Back }

    /** The picker row of the session's own name: `Opus · update to 5.6`. */
    fun rowLabel(name: String): String = "$name · ${if (kind == Kind.Update) "update to" else "back to"} $target"

    /** The line under the picker: a switch re-reads the conversation, which is billed in full. */
    fun note(name: String): String =
        "This session still runs $running; $name now means $target. " +
            "Changing it mid-session re-reads the whole conversation at full price."

    companion object {
        private val WIRE = Regex("""^claude-([a-z]+)-(\d+)(?:-(\d{1,2}))?(?:-\d{8})?(?:\[\w+])?$""")
        private val FAMILY = Regex("""^claude-([a-z]+)-""")
        private val BRACKET = Regex("""\[\w+]$""")
        private val DATE = Regex("""-\d{8}$""")

        /** `[5, 6]` for `claude-opus-5-6`, a dated snapshot or a `[1m]` id included; null for an id of another shape. */
        fun wireVersion(id: String): List<Int>? {
            val m = WIRE.matchEntire(id) ?: return null
            return listOfNotNull(m.groupValues[2].toInt(), m.groupValues[3].takeIf { it.isNotEmpty() }?.toInt())
        }

        private fun family(id: String): String? = FAMILY.find(id)?.groupValues?.get(1)

        private fun base(id: String): String = id.replace(BRACKET, "").replace(DATE, "")

        fun of(
            entry: SessionModelInfo?,
            liveModel: String?,
        ): ModelStaleness? {
            val now = entry?.modelId?.takeIf { it.isNotEmpty() }
            if (entry == null ||
                entry.engine != SessionEngine.Claude ||
                now == null ||
                liveModel.isNullOrEmpty()
            ) {
                return null
            }
            if (family(liveModel) != family(now) || base(liveModel) == base(now)) return null
            val live = wireVersion(liveModel)
            val wanted = wireVersion(now)
            var kind = Kind.Update
            if (live != null && wanted != null) {
                for (i in 0 until maxOf(live.size, wanted.size)) {
                    val a = live.getOrElse(i) { 0 }
                    val b = wanted.getOrElse(i) { 0 }
                    if (a != b) {
                        kind = if (a > b) Kind.Back else Kind.Update
                        break
                    }
                }
            }
            val target =
                entry.versionLabel?.takeIf { it.isNotEmpty() }?.substringAfterLast(' ') ?: wanted?.joinToString(".")
                    ?: now
            return ModelStaleness(kind, target, ModelLabels.label(liveModel.replace(BRACKET, "")))
        }
    }
}
