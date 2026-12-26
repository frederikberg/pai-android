package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.BrowseResult
import com.frederikberg.pai.contract.ClaudeAuth
import com.frederikberg.pai.contract.CredentialHealth
import com.frederikberg.pai.contract.GuestCredit
import com.frederikberg.pai.contract.SessionModelsResponse
import com.frederikberg.pai.contract.SessionType
import com.frederikberg.pai.kit.api.addFavoriteFolder
import com.frederikberg.pai.kit.api.browseFolders
import com.frederikberg.pai.kit.api.getClaudeAuth
import com.frederikberg.pai.kit.api.getFavoriteFolders
import com.frederikberg.pai.kit.api.getSessionModels
import com.frederikberg.pai.kit.api.getSessionTypes
import com.frederikberg.pai.kit.api.removeFavoriteFolder
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

sealed interface CatalogState {
    data object Loading : CatalogState

    data class Failed(
        val message: String,
    ) : CatalogState

    data class Loaded(
        val types: List<SessionType>,
        val models: SessionModelsResponse?,
    ) : CatalogState
}

/** The folder picker: where it stands, what is in it, and the person's favourite folders. */
data class FolderBrowser(
    val listing: BrowseResult? = null,
    val loading: Boolean = false,
    val error: String? = null,
    val favorites: List<String> = emptyList(),
) {
    /** The folder one level up, or null at a root or with nothing listed. */
    val parent: String? get() {
        val path = listing?.path?.trimEnd('/') ?: return null
        if (path.isEmpty() || listing.roots.any { it.trimEnd('/') == path }) return null
        return path.substringBeforeLast('/', "").ifEmpty { if (path.startsWith("/")) "/" else null }
    }
}

/**
 * What the new-session screen offers: the session types this person may start and the models with their
 * effort levels, as the server lists them for them; the folders a custom session can start in; and
 * whether the machine can start a Claude session at all. The models list is a refinement, so a failed
 * read of it leaves the types usable with only "Default" to pick.
 */
class NewSessionStore(
    private val api: ApiClient,
    private val spaces: SpaceMemory = InMemorySpaceMemory(),
) {
    private val _state = MutableStateFlow<CatalogState>(CatalogState.Loading)
    val state: StateFlow<CatalogState> = _state.asStateFlow()

    /** The no-memory switch belongs to the creation in hand, never to the synced draft, so another device opening New Session cannot turn it off unseen. */
    private val _noMemory = MutableStateFlow(false)
    val noMemory: StateFlow<Boolean> = _noMemory.asStateFlow()

    private val _claude = MutableStateFlow<ClaudeAuth?>(null)

    /** The machine's Claude sign-in, null until read or when it could not be. */
    val claude: StateFlow<ClaudeAuth?> = _claude.asStateFlow()

    private val _credit = MutableStateFlow<GuestCredit?>(null)

    /** A guest's month of ultra-fast, null until read; a failed read keeps the last answer. */
    val credit: StateFlow<GuestCredit?> = _credit.asStateFlow()

    private val _space = MutableStateFlow(spaces.slug)

    /** The namespace picked for a guest's ultra-fast chat, null where none was. */
    val space: StateFlow<String?> = _space.asStateFlow()

    fun chooseSpace(slug: String) {
        spaces.slug = slug
        _space.value = slug
    }

    suspend fun loadCredit() {
        attempt { api.getGuestCredit() }?.let { _credit.value = it }
    }

    private val _folders = MutableStateFlow(FolderBrowser())
    val folders: StateFlow<FolderBrowser> = _folders.asStateFlow()

    fun setNoMemory(on: Boolean) {
        _noMemory.value = on
    }

    suspend fun load() {
        _claude.value = attempt { api.getClaudeAuth() }
        val types =
            try {
                api.getSessionTypes()
            } catch (e: CancellationException) {
                throw e
            } catch (e: ApiError) {
                _state.value = CatalogState.Failed(e.userMessage)
                return
            }
        _state.value = CatalogState.Loaded(types, attempt { api.getSessionModels() })
    }

    /** Lists [path] (empty: where the server starts this person) and reads the favourites beside it. */
    suspend fun browse(path: String = "") {
        _folders.update { it.copy(loading = true, error = null) }
        try {
            val listing = api.browseFolders(path)
            val favorites = attempt { api.getFavoriteFolders() }?.map { it.path }
            _folders.update { it.copy(listing = listing, loading = false, favorites = favorites ?: it.favorites) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _folders.update { it.copy(loading = false, error = e.userMessage) }
        }
    }

    /** Marks or unmarks [path]; the star moves at once and goes back if the server refuses. */
    suspend fun setFavorite(
        path: String,
        favorite: Boolean,
    ) {
        val before = _folders.value.favorites
        _folders.update { it.copy(favorites = if (favorite) (before + path).distinct() else before - path) }
        try {
            if (favorite) api.addFavoriteFolder(path) else api.removeFavoriteFolder(path)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            _folders.update { it.copy(favorites = before, error = e.userMessage) }
        }
    }

    private suspend fun <T> attempt(block: suspend () -> T): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (_: ApiError) {
            null
        }

    companion object {
        /**
         * Whether to warn that no Claude session can start: only on what the machine reported, never
         * while it has not reported, which is not the same as signed out.
         */
        fun claudeUnavailable(auth: ClaudeAuth?): Boolean =
            auth != null &&
                auth.known &&
                (
                    auth.loggedIn == false ||
                        auth.health == CredentialHealth.Rejected ||
                        auth.health == CredentialHealth.SignedOut
                )
    }
}
