package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.ApiSessionGroup
import com.frederikberg.pai.contract.MistralOffer
import com.frederikberg.pai.contract.SessionBilling
import com.frederikberg.pai.contract.SessionEngine
import com.frederikberg.pai.contract.SessionModelGroup
import com.frederikberg.pai.contract.SessionModelInfo

/**
 * One group of a model picker: [group] is the server's heading for it (null for a list without headings), [offerNote]
 * is why the Mistral group's models cannot be picked right now, and [items] are what belongs to it.
 */
data class ModelGroupSection<T>(
    val group: SessionModelGroup?,
    val offerNote: MistralOffer?,
    val items: List<T>,
)

/** Where a model runs and who pays, from the parts the server gives; the words around them are the screen's. */
data class ModelAbout(
    val label: String,
    val groupLabel: String?,
    val payerLabel: String?,
    val previewNote: String?,
)

/** How the pickers divide the models into the groups the server names, and which of them can be picked now. */
object ModelPicker {
    /** Whether the Mistral plan's models are on offer to the caller; any other model always is. A server that sends no offer is taken to offer. */
    fun isOnOffer(
        info: SessionModelInfo,
        offer: MistralOffer?,
    ): Boolean = info.billing != SessionBilling.MistralPlan || offer?.available != false

    /**
     * [items] in the groups of [groups], in the server's order. A server that sends no groups gets one list without a
     * heading; an item whose engine no group names follows in a list of its own, so none is lost. The Mistral group
     * stays while its models cannot be offered, so that it can say why.
     */
    fun <T> sections(
        items: List<T>,
        engineOf: (T) -> SessionEngine,
        groups: List<SessionModelGroup>,
        offer: MistralOffer?,
    ): List<ModelGroupSection<T>> {
        if (groups.isEmpty()) return if (items.isEmpty()) emptyList() else listOf(ModelGroupSection(null, null, items))
        val grouped =
            groups.mapNotNull { group ->
                val mine = items.filter { engineOf(it) == group.engine }
                val note = offer?.takeIf { !it.available && group.engine == SessionEngine.Vibe }
                if (mine.isEmpty() && note == null) null else ModelGroupSection(group, note, mine)
            }
        val named = groups.map { it.engine }.toSet()
        val rest = items.filter { engineOf(it) !in named }
        return if (rest.isEmpty()) grouped else grouped + ModelGroupSection(null, null, rest)
    }

    /**
     * The ultra-fast models in the server's payer groups, in its order: the payer is all that differs between them. A
     * server that sends no groups gets one list; a model whose payer no group names follows in a list of its own.
     */
    fun <T> byPayer(
        items: List<T>,
        payerOf: (T) -> String?,
        groups: List<ApiSessionGroup>,
    ): List<Pair<ApiSessionGroup?, List<T>>> {
        if (groups.isEmpty()) return if (items.isEmpty()) emptyList() else listOf(null to items)
        val byGroup = groups.map { group -> group to items.filter { payerOf(it) == group.payer } }
        val grouped = byGroup.filter { it.second.isNotEmpty() }
        val named = groups.map { it.payer }.toSet()
        val rest = items.filter { payerOf(it) !in named }
        return if (rest.isEmpty()) grouped else grouped + (null to rest)
    }

    /**
     * What a person is told about [info] beyond its name, or null when the server says nothing more: a model of
     * another engine, or one that is in preview. The same sentence is the long-press and the accessibility label.
     */
    fun about(
        info: SessionModelInfo,
        groups: List<SessionModelGroup>,
    ): ModelAbout? {
        if (info.payerLabel == null && info.previewNote == null) return null
        if (info.engine == SessionEngine.Claude && !info.preview) return null
        val group = groups.firstOrNull { it.engine == info.engine }
        return ModelAbout(info.label, group?.label, info.payerLabel, info.previewNote)
    }
}
