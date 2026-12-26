package com.frederikberg.pai.kit.todos

import com.frederikberg.pai.contract.TodoList
import com.frederikberg.pai.contract.TodoTag
import com.frederikberg.pai.contract.TodoView
import com.frederikberg.pai.contract.TodosMe
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull

/**
 * The colours a person gives tags, views and lists, by the key the server stores. The values and the order are those of
 * the web app's `shell/palette.ts`: `ink` for a symbol on the page, `chip` and `chipText` for a tag, each light then
 * dark, as ARGB.
 */
enum class TodoColor(
    val swatch: Pair<Long, Long>,
    val ink: Pair<Long, Long>,
    val chip: Pair<Long, Long>,
    val chipText: Pair<Long, Long>,
) {
    Red(
        0xFFDC2626 to 0xFFEF4444,
        0xFFB91C1C to 0xFFF87171,
        0xFFFEE2E2 to 0x99450A0A,
        0xFF991B1B to 0xFFFCA5A5,
    ),
    Rose(
        0xFFF43F5E to 0xFFFB7185,
        0xFFE11D48 to 0xFFFB7185,
        0xFFFFE4E6 to 0x994C0519,
        0xFF9F1239 to 0xFFFDA4AF,
    ),
    Orange(
        0xFFF97316 to 0xFFFB923C,
        0xFFEA580C to 0xFFFB923C,
        0xFFFFEDD5 to 0x99431407,
        0xFF9A3412 to 0xFFFDBA74,
    ),
    Amber(
        0xFFF59E0B to 0xFFFBBF24,
        0xFFD97706 to 0xFFFBBF24,
        0xFFFEF3C7 to 0x99451A03,
        0xFF78350F to 0xFFFCD34D,
    ),
    Yellow(
        0xFFEAB308 to 0xFFFACC15,
        0xFFA16207 to 0xFFFACC15,
        0xFFFEF9C3 to 0x99422006,
        0xFF713F12 to 0xFFFDE047,
    ),
    Lime(
        0xFF84CC16 to 0xFFA3E635,
        0xFF4D7C0F to 0xFFA3E635,
        0xFFECFCCB to 0x991A2E05,
        0xFF365314 to 0xFFBEF264,
    ),
    Green(
        0xFF22C55E to 0xFF4ADE80,
        0xFF16A34A to 0xFF4ADE80,
        0xFFDCFCE7 to 0x99052E16,
        0xFF166534 to 0xFF86EFAC,
    ),
    Emerald(
        0xFF10B981 to 0xFF34D399,
        0xFF059669 to 0xFF34D399,
        0xFFD1FAE5 to 0x99022C22,
        0xFF065F46 to 0xFF6EE7B7,
    ),
    Teal(
        0xFF14B8A6 to 0xFF2DD4BF,
        0xFF0D9488 to 0xFF2DD4BF,
        0xFFCCFBF1 to 0x99042F2E,
        0xFF115E59 to 0xFF5EEAD4,
    ),
    Cyan(
        0xFF06B6D4 to 0xFF22D3EE,
        0xFF0891B2 to 0xFF22D3EE,
        0xFFCFFAFE to 0x99083344,
        0xFF155E75 to 0xFF67E8F9,
    ),
    Sky(
        0xFF0EA5E9 to 0xFF38BDF8,
        0xFF0284C7 to 0xFF38BDF8,
        0xFFE0F2FE to 0x99082F49,
        0xFF075985 to 0xFF7DD3FC,
    ),
    Blue(
        0xFF3B82F6 to 0xFF60A5FA,
        0xFF2563EB to 0xFF60A5FA,
        0xFFDBEAFE to 0x99172554,
        0xFF1E40AF to 0xFF93C5FD,
    ),
    Indigo(
        0xFF6366F1 to 0xFF818CF8,
        0xFF4F46E5 to 0xFF818CF8,
        0xFFE0E7FF to 0x991E1B4B,
        0xFF3730A3 to 0xFFA5B4FC,
    ),
    Violet(
        0xFF8B5CF6 to 0xFFA78BFA,
        0xFF7C3AED to 0xFFA78BFA,
        0xFFEDE9FE to 0x992E1065,
        0xFF5B21B6 to 0xFFC4B5FD,
    ),
    Purple(
        0xFF9333EA to 0xFFB873F8,
        0xFF7E22CE to 0xFFC084FC,
        0xFFF3E8FF to 0x993B0764,
        0xFF6B21A8 to 0xFFD8B4FE,
    ),
    Fuchsia(
        0xFFD946EF to 0xFFE879F9,
        0xFFC026D3 to 0xFFE879F9,
        0xFFFAE8FF to 0x994A044E,
        0xFF86198F to 0xFFF0ABFC,
    ),
    Brown(
        0xFFA16B4A to 0xFFC08A68,
        0xFF8A5A3C to 0xFFC9966F,
        0xFFF3E8E0 to 0x993A2417,
        0xFF5E3B25 to 0xFFE0C3AB,
    ),
    Slate(
        0xFF94A3B8 to 0xFF64748B,
        0xFF64748B to 0xFF94A3B8,
        0xFFF1F5F9 to 0xFF1E293B,
        0xFF334155 to 0xFFCBD5E1,
    ),
    ;

    val key: String get() = name.lowercase()

    companion object {
        private val byHex =
            mapOf(
                "#f43f5e" to Rose,
                "#f59e0b" to Amber,
                "#10b981" to Emerald,
                "#0ea5e9" to Sky,
                "#8b5cf6" to Violet,
                "#ec4899" to Fuchsia,
                "#64748b" to Slate,
            )
        private val derived =
            listOf(Rose, Orange, Amber, Lime, Emerald, Teal, Sky, Blue, Indigo, Violet, Fuchsia)

        /** A stored colour; null for nothing stored and for a key this app does not know. */
        fun stored(value: String?): TodoColor? {
            val key = value?.trim()?.lowercase() ?: return null
            return entries.firstOrNull { it.key == key } ?: byHex[key]
        }

        /** The colour of a name nobody coloured, the same on every device: FNV-1a over its lower-cased letters. */
        fun derived(name: String): TodoColor {
            var hash = 0x811c9dc5.toInt()
            name.trim().lowercase().forEach { hash = (hash xor it.code) * 0x01000193 }
            return derived[(hash.toUInt() % derived.size.toUInt()).toInt()]
        }
    }
}

/** What a view, a list or a tag looks like: [icon] is a key of the shared symbols (`sun`, `user`, `hash`). */
data class TodoIdentity(
    val icon: String,
    val color: TodoColor,
)

/** The colours of the person's tags: the chosen ones, else a parent's, else the one the family's name derives. */
class TagColors(
    tags: List<TodoTag>,
) {
    private val chosen =
        HashMap<String, TodoColor>().apply {
            tags.sortedBy { it.id }.forEach { tag ->
                TodoColor.stored(tag.color)?.let { putIfAbsent(tag.name.lowercase(), it) }
            }
        }

    fun of(name: String): TodoColor {
        val parts = name.trim().lowercase().split('/')
        for (depth in parts.size downTo 1) {
            chosen[parts.take(depth).joinToString("/")]?.let { return it }
        }
        return TodoColor.derived(parts.first())
    }
}

object TodoLook {
    private val builtin =
        mapOf(
            "today" to TodoIdentity("sun", TodoColor.Amber),
            "upcoming" to TodoIdentity("calendar", TodoColor.Rose),
            "all" to TodoIdentity("layers", TodoColor.Sky),
            "chrono" to TodoIdentity("clock", TodoColor.Slate),
            "logbook" to TodoIdentity("done", TodoColor.Emerald),
        )

    fun of(
        view: TodoView,
        tags: TagColors,
    ): TodoIdentity {
        val own = builtin[view.builtin]
        val tag = tagOfPage("q/" + view.query.trim())
        val color = (view.display["color"] as? JsonPrimitive)?.contentOrNull
        return TodoIdentity(
            view.icon ?: own?.icon ?: if (tag != null) "hash" else "filter",
            TodoColor.stored(color) ?: own?.color ?: tag?.let(tags::of) ?: TodoColor.derived(view.name),
        )
    }

    fun of(list: TodoList): TodoIdentity =
        TodoIdentity(
            list.icon ?: when (list.kind) {
                "shared" -> "users"
                "issues" -> "bug"
                else -> "user"
            },
            TodoColor.stored(list.color) ?: TodoColor.derived(list.name),
        )

    /** The look of the page [key]; null for one that is not the person's. */
    fun ofPage(
        key: String,
        me: TodosMe,
    ): TodoIdentity? {
        val tags = TagColors(me.tags)
        return me.lists.firstOrNull { "l/${it.id}" == key }?.let(::of)
            ?: me.views.firstOrNull { "v/${it.id}" == key }?.let { of(it, tags) }
            ?: tagOfPage(key)?.let { TodoIdentity("hash", tags.of(it)) }
    }

    /** What a tag's chip says: the last part of a nested one. */
    fun leaf(tag: String): String = tag.substringAfterLast('/').ifEmpty { tag }
}
