package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.SessionBilling
import com.frederikberg.pai.contract.SessionEngine
import com.frederikberg.pai.contract.SessionModelInfo
import com.frederikberg.pai.contract.SessionModelsResponse
import com.frederikberg.pai.kit.api.getSessionModels
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * The server's model catalogue as the screens that only read it need it (a session's header, the banner of a used-up
 * share): read when asked, the last answer kept when a read fails, since an old answer names the same models.
 */
class ModelCatalogStore(
    private val api: ApiClient,
) {
    private val _catalog = MutableStateFlow<SessionModelsResponse?>(null)
    val catalog: StateFlow<SessionModelsResponse?> = _catalog.asStateFlow()

    suspend fun refresh() {
        try {
            _catalog.value = api.getSessionModels()
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiError) {
            return
        }
    }
}

/** What the catalogue says about the model a session is on. */
object ModelCatalog {
    fun entry(
        catalog: SessionModelsResponse?,
        model: String?,
    ): SessionModelInfo? = model?.let { id -> catalog?.models?.firstOrNull { it.id == id } }

    /** Whose allowance a session draws on; a name the catalogue has no entry for (a Claude alias, "Default") is the Claude plan's. */
    fun billing(
        catalog: SessionModelsResponse?,
        model: String?,
    ): SessionBilling = entry(catalog, model)?.billing ?: SessionBilling.ClaudePlan

    /** The Claude models a session can be switched to, in the server's order. */
    fun claudeEntries(catalog: SessionModelsResponse?): List<SessionModelInfo> =
        catalog?.models.orEmpty().filter { it.engine == SessionEngine.Claude }
}
