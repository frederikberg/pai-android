package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.ApiSessionCatalog
import com.frederikberg.pai.contract.ApiSessionGroup
import com.frederikberg.pai.contract.MistralOffer
import com.frederikberg.pai.contract.SessionBilling
import com.frederikberg.pai.contract.SessionEngine
import com.frederikberg.pai.contract.SessionModelGroup
import com.frederikberg.pai.contract.SessionModelInfo
import com.frederikberg.pai.contract.SessionModelsResponse
import com.frederikberg.pai.contract.SessionType
import com.frederikberg.pai.kit.drafts.DraftEntry

/** One entry of the model picker; a null [id] is "Default": the flag is left out and the plan picks. */
data class ModelOption(
    val id: String?,
    val label: String,
    val effortLevels: List<String> = emptyList(),
    /** Offered but not selectable, as a model that keeps its own history is for a no-memory session. */
    val disabled: Boolean = false,
    /** One word on how an API session's model compares with the others, as the server says it. */
    val hint: String? = null,
    /** The catalogue's entry, for the group it sits in, its payer tag and what it says about itself; null for Default and an API model. */
    val info: SessionModelInfo? = null,
    /** Shown but not to be picked: the Mistral plan's models while the server says they are not on offer. */
    val unavailable: Boolean = false,
    /** Who answers an API session's model, which the ultra-fast picker groups by. */
    val payer: String? = null,
    /** What to say about an API model in preview. */
    val previewNote: String? = null,
) {
    /** The name where one name stands for the choice (the screen's row): the server's badge for a model of another engine, else its picker label. */
    val chosenLabel: String get() = info?.takeIf { it.engine != SessionEngine.Claude }?.badgeLabel ?: label
}

/** The pickers of the new-session screen, computed once from the server's catalogues and the draft's choices. */
data class NewSessionPickers(
    /** The types to choose between; empty or a single one means there is nothing to choose. */
    val types: List<SessionType>,
    val selectedType: String?,
    val models: List<ModelOption>,
    /** The model that runs with nothing chosen: a fast or API session's own default, else null. */
    val defaultModel: String?,
    val defaultThinking: String?,
    val selectedModel: String?,
    val selectedThinking: String?,
    /** The effort levels of [selectedModel], empty when none is known. */
    val effortLevels: List<String>,
    val noMemory: Boolean,
    /** The picker's groups as the server lists them; empty from a server that sends none. */
    val groups: List<SessionModelGroup> = emptyList(),
    /** The ultra-fast picker's groups, one per payer; empty from a server that sends none. */
    val apiGroups: List<ApiSessionGroup> = emptyList(),
    /** Whether the Mistral plan's models are on offer to this person; null when the server does not say. */
    val offer: MistralOffer? = null,
    /** Why the person's own start model is not the one preselected, in the server's words; null when nothing is amiss. */
    val startNote: String? = null,
    /** Whose allowance the launch draws on, for the usage badge beside the model. */
    val billing: SessionBilling = SessionBilling.ClaudePlan,
) {
    /** The model a launch runs on, for the button that opens the picker; null reads as "Default". */
    val resolvedModel: String? get() = selectedModel ?: defaultModel
    val resolvedThinking: String? get() = selectedThinking ?: defaultThinking.takeIf { resolvedModel == defaultModel }
}

/** The model, and its thinking level, a fresh new-session screen starts on. */
data class StartChoice(
    val model: String,
    val thinking: String?,
)

object NewSessionRules {
    /** The type a fresh screen preselects: written into the draft rather than merely shown, so what is shown is what is sent. */
    const val PRESELECTED_TYPE = "home"

    private const val FAST = "fast"
    private val API_KINDS = setOf("ultrafast", "mailverdict")

    /** Built into the pod, never something to start as an ordinary session. */
    private val EXCLUDED = setOf("supervisor")

    /** Environments that sink under Custom on the web; the phone offers a folder instead, which starts a custom session. */
    private val SUNK = setOf("websearch", "web", "confined", "mailverdict")

    private val EFFORT_LABELS =
        mapOf(
            "none" to "No thinking",
            "low" to "Low",
            "medium" to "Medium",
            "high" to "High",
            "xhigh" to "Extra high",
            "max" to "Max",
            "off" to "Off",
        )

    fun effortLabel(level: String): String = EFFORT_LABELS[level] ?: level

    fun isApiKind(type: String?) = type in API_KINDS

    /** The types the picker lists as choices of their own: no internal kinds, and Custom only through a folder. */
    fun offeredTypes(types: List<SessionType>): List<SessionType> =
        types.filter { it.id !in EXCLUDED && it.id !in SUNK && it.id != "custom" }

    /** What the draft should hold for the type: its own choice if still offered, else the preselected one, else the first. */
    fun typeToSelect(
        offered: List<SessionType>,
        current: String?,
    ): String? =
        when {
            offered.isEmpty() -> null
            current != null && offered.any { it.id == current } -> current
            else -> (offered.firstOrNull { it.id == PRESELECTED_TYPE } ?: offered.first()).id
        }

    fun pickers(
        draft: DraftEntry,
        types: List<SessionType>,
        models: SessionModelsResponse?,
        noMemory: Boolean,
    ): NewSessionPickers {
        val offered = offeredTypes(types)
        val type = draft.sessionType
        val apiCatalog =
            when (type) {
                "ultrafast" -> models?.ultrafast
                else -> null
            }
        val options: List<ModelOption> =
            if (apiCatalog != null) {
                apiCatalog.models.map {
                    ModelOption(
                        it.id,
                        it.label.ifEmpty { apiModelLabel(it.id) },
                        it.effortLevels,
                        hint = it.hint,
                        payer = it.payer,
                        previewNote = it.previewNote,
                    )
                }
            } else {
                models
                    ?.models
                    .orEmpty()
                    .filter { isOffered(it, type) }
                    .map { it.toOption(noMemory, models?.mistralOffer) }
            }
        val defaultModel =
            when {
                apiCatalog != null -> apiCatalog.defaultModel
                type == FAST -> models?.fastDefaultModel
                else -> null
            }
        val defaultThinking =
            when {
                apiCatalog != null -> apiCatalog.defaultThinking
                type == FAST -> models?.fastDefaultThinking
                else -> null
            }
        // A choice the list no longer offers would be refused at the create; Default stands in for it.
        val selectedModel = draft.model?.takeIf { id -> options.any { it.id == id && !it.disabled && !it.unavailable } }
        val active = selectedModel ?: defaultModel
        val levels = options.firstOrNull { it.id == active }?.effortLevels.orEmpty()
        return NewSessionPickers(
            types = offered,
            selectedType = type,
            models =
                listOf(
                    ModelOption(
                        null,
                        if (apiCatalog !=
                            null
                        ) {
                            ModelLabels.DEFAULT
                        } else {
                            ModelLabels.defaultRowLabel(models)
                        },
                    ),
                ) +
                    options,
            defaultModel = defaultModel,
            defaultThinking = defaultThinking,
            selectedModel = selectedModel,
            selectedThinking = draft.thinking?.takeIf { it in levels },
            effortLevels = levels,
            noMemory = noMemory,
            apiGroups = apiCatalog?.groups.orEmpty(),
            groups = models?.groups.orEmpty(),
            offer = models?.mistralOffer,
            startNote = startNote(models, draft),
            billing = ModelCatalog.billing(models, selectedModel ?: defaultModel ?: models?.defaultModel),
        )
    }

    /** What the person's start model asks of an untouched draft, or null when it asks nothing or cannot be had. */
    fun startChoice(
        models: SessionModelsResponse?,
        draft: DraftEntry,
    ): StartChoice? {
        val start = models?.start ?: return null
        val id = start.model ?: return null
        if (!start.available || draft.model != null || !startApplies(draft.sessionType)) return null
        val entry = models.models.firstOrNull { it.id == id } ?: return null
        if (!isOffered(entry, draft.sessionType)) return null
        return StartChoice(id, start.thinking?.takeIf { it in entry.effortLevels })
    }

    private fun startNote(
        models: SessionModelsResponse?,
        draft: DraftEntry,
    ): String? =
        models
            ?.start
            ?.takeIf { it.model != null && !it.available && draft.model == null && startApplies(draft.sessionType) }
            ?.note

    /** The start model is for sessions with a model of their own; a fast or API session has its own default. */
    private fun startApplies(type: String?) = type != FAST && !isApiKind(type)

    /** An entry that names its session types is offered only in one of them. */
    fun isOffered(
        info: SessionModelInfo,
        type: String?,
    ): Boolean = !ModelCapabilities.restrictsSessionTypes(info) || ModelCapabilities.fits(info, type)

    private fun SessionModelInfo.toOption(
        noMemory: Boolean,
        offer: MistralOffer?,
    ) = ModelOption(
        id,
        ModelLabels.pickerLabel(this),
        effortLevels,
        disabled = noMemory && !ModelCapabilities.allowsNoMemory(this),
        info = this,
        unavailable = !ModelPicker.isOnOffer(this, offer),
    )

    /** An API session's model as a person reads it where the server names none: the id without its vendor prefix. */
    fun apiModelLabel(id: String): String = id.substringAfterLast('/')

    /**
     * The catalogue's name of the model an API session says it runs on. The session holds the id without its vendor,
     * cut to the column's length, so it is matched against the catalogue rather than read.
     */
    fun apiModelName(
        catalog: ApiSessionCatalog?,
        model: String,
    ): String {
        val wanted = apiModelLabel(model)
        val found =
            catalog?.models?.firstOrNull { it.id == model || apiModelLabel(it.id).take(wanted.length) == wanted }
        return found?.label?.ifEmpty { null } ?: wanted
    }
}
