package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.ApiSessionCatalog
import com.frederikberg.pai.contract.ModelSwitchApplied
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionEngine
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionModelInfo
import com.frederikberg.pai.contract.SessionModelsResponse
import com.frederikberg.pai.contract.SetSessionModelResponse
import com.frederikberg.pai.contract.SseStatusEvent
import com.frederikberg.pai.kit.api.getSessionModels
import com.frederikberg.pai.kit.api.setSessionModel
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/** The two calls the model picker of a session's header makes. */
interface SessionModelRemote {
    suspend fun models(): SessionModelsResponse

    suspend fun switch(
        sessionId: String,
        model: String,
        thinking: String?,
    ): SetSessionModelResponse
}

class ApiSessionModelRemote(
    private val api: ApiClient,
) : SessionModelRemote {
    override suspend fun models(): SessionModelsResponse = api.getSessionModels()

    override suspend fun switch(
        sessionId: String,
        model: String,
        thinking: String?,
    ): SetSessionModelResponse = api.setSessionModel(sessionId, model, thinking)
}

/** What the header's model chip shows and what its picker offers; the rules of the web's model badge. */
object SessionModelSwitch {
    /** What the chip reads for a switchable session that names no model. */
    const val DEFAULT_LABEL = "Default"

    private val KINDS_WITHOUT_PROCESS = setOf(SessionKind.Subagent, SessionKind.Supervisor, SessionKind.Computer)

    /** A session with a Claude process, or an API session whose next reply reads its stored model. */
    fun canSwitch(session: Session?): Boolean {
        val kind = session?.kind ?: return session != null
        return kind == SessionKind.Ultrafast || kind !in KINDS_WITHOUT_PROCESS
    }

    fun isApiSession(session: Session?): Boolean = session?.kind == SessionKind.Ultrafast

    /** The alias the next reply (or launch) runs on: a switch nothing has answered from yet, else the stored alias. */
    fun currentAlias(
        session: Session?,
        status: SseStatusEvent?,
    ): String? = status?.pendingModel ?: session?.pendingModel ?: status?.model ?: session?.model

    /**
     * How the session's own name compares with the model it runs. A switch in flight has nothing to
     * catch up to yet, and the name is the stored one, else the catalogue's default.
     */
    fun staleness(
        catalog: SessionModelsResponse?,
        session: Session?,
        status: SseStatusEvent?,
    ): Pair<String, ModelStaleness>? {
        if (status?.pendingModel != null || session?.pendingModel != null) return null
        val name = status?.model ?: session?.model ?: catalog?.defaultModel ?: return null
        val entry = catalog?.models?.firstOrNull { it.id == name }
        val stale = ModelStaleness.of(entry, status?.liveModel ?: session?.liveModel) ?: return null
        return name to stale
    }

    /**
     * The models the picker lists. A Hermes route is offered only where the session's type may run
     * on one; the server refuses it elsewhere, a guest's namespace sessions included.
     */
    fun options(
        catalog: SessionModelsResponse?,
        session: Session?,
    ): List<SessionModelInfo> {
        val hermes = session != null && NewSessionRules.allowsHermes(session.sessionType)
        return catalog?.models.orEmpty().filter { it.engine == SessionEngine.Claude || hermes }
    }

    /** The API session's model and thinking as the row has them, else what the catalogue launches with. */
    fun apiChoice(
        session: Session?,
        catalog: ApiSessionCatalog?,
    ): Pair<String?, String?> =
        (session?.ultrafastModel ?: catalog?.defaultModel) to (session?.thinking ?: catalog?.defaultThinking)
}

/** What choosing a model came to. */
sealed interface ModelSwitchOutcome {
    /** The chosen model is already the session's; nothing was sent. */
    data object Unchanged : ModelSwitchOutcome

    /** The running session took it, or an API session reads it from its next reply. */
    data object Switched : ModelSwitchOutcome

    /** The session is closed; [text] tells when it applies. */
    data class NextLaunch(
        val text: String,
    ) : ModelSwitchOutcome

    data object Failed : ModelSwitchOutcome
}

data class ModelSwitchState(
    val catalog: SessionModelsResponse? = null,
    val busy: Boolean = false,
    /** The server's own words for the last refusal, shown inside the picker. */
    val error: String? = null,
)

/** The picker behind the header's model chip: reads the catalogue and switches one session. */
class SessionModelSwitchStore(
    private val sessionId: String,
    private val remote: SessionModelRemote,
) {
    private val _state = MutableStateFlow(ModelSwitchState())
    val state: StateFlow<ModelSwitchState> = _state.asStateFlow()

    suspend fun load() {
        try {
            val catalog = remote.models()
            _state.update { it.copy(catalog = catalog) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _state.update { it.copy(error = "Couldn't load the models: ${e.userMessage}") }
        }
    }

    /**
     * Switches to [alias]; [current] is what the chip already runs on. [catchUp] sends the switch
     * even when [alias] is the current name, because the name now means another model than the one running.
     */
    suspend fun choose(
        alias: String,
        current: String?,
        label: String,
        catchUp: Boolean = false,
    ): ModelSwitchOutcome {
        if (_state.value.busy) return ModelSwitchOutcome.Failed
        if (alias == current && !catchUp) return ModelSwitchOutcome.Unchanged
        val result = switch(alias, null) ?: return ModelSwitchOutcome.Failed
        return if (result.applied == ModelSwitchApplied.NextLaunch) {
            ModelSwitchOutcome.NextLaunch("$label from the session's next start")
        } else {
            ModelSwitchOutcome.Switched
        }
    }

    /** Pins an API session to [model] and, when named, [thinking], from its next reply. */
    suspend fun chooseApi(
        model: String,
        thinking: String?,
    ): Boolean = !_state.value.busy && switch(model, thinking) != null

    private suspend fun switch(
        model: String,
        thinking: String?,
    ): SetSessionModelResponse? {
        _state.update { it.copy(busy = true, error = null) }
        return try {
            remote.switch(sessionId, model, thinking)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _state.update { it.copy(error = "Couldn't switch the model: ${e.userMessage}") }
            null
        } finally {
            _state.update { it.copy(busy = false) }
        }
    }
}
