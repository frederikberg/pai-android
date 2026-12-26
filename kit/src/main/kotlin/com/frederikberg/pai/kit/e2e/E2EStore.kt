package com.frederikberg.pai.kit.e2e

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.E2EKeyRow
import com.frederikberg.pai.contract.E2EKeyUpload
import com.frederikberg.pai.kit.api.getE2EKey
import com.frederikberg.pai.kit.api.putE2EKey
import com.frederikberg.pai.kit.auth.SealedFile
import com.frederikberg.pai.kit.cache.DiskStore
import com.frederikberg.pai.kit.net.ApiClient
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import java.util.Base64
import javax.crypto.SecretKey
import kotlin.coroutines.CoroutineContext

/** The key routes; [ApiE2ERemote] is the real one. */
interface E2ERemote {
    /** The person's key row, or null while they have none. */
    suspend fun get(): E2EKeyRow?

    suspend fun put(upload: E2EKeyUpload): E2EKeyRow
}

class ApiE2ERemote(
    private val api: ApiClient,
) : E2ERemote {
    override suspend fun get(): E2EKeyRow? =
        try {
            api.getE2EKey()
        } catch (e: ApiError) {
            if (e.statusCode == 404) null else throw e
        }

    override suspend fun put(upload: E2EKeyUpload) = api.putE2EKey(upload)
}

/**
 * The key as this phone keeps it: the secret and the two values the server holds, so the whole key is rebuilt
 * without the network. [confirmed] is false for a key made here whose upload has not been answered yet.
 */
@Serializable
data class StoredKey(
    val secret: String,
    val publicKey: String,
    val wrappedPrivate: String,
    val confirmed: Boolean,
) {
    override fun toString() = "StoredKey(confirmed=$confirmed)"
}

/** Where the phone keeps its key. */
interface E2EVault {
    fun read(): StoredKey?

    fun write(key: StoredKey)

    fun clear()
}

class InMemoryE2EVault(
    private var key: StoredKey? = null,
) : E2EVault {
    override fun read() = key

    override fun write(key: StoredKey) {
        this.key = key
    }

    override fun clear() {
        key = null
    }
}

/**
 * The key sealed under the platform's key, as one document of [files]: the per-server files of the sign-in,
 * which a chosen sign-out and a sign-in as someone else remove. Anything unreadable reads as no key.
 */
class SealedE2EVault(
    private val files: DiskStore,
    private val platformKey: () -> SecretKey,
) : E2EVault {
    @Serializable
    private data class Doc(
        val sealed: String,
    )

    override fun read(): StoredKey? =
        runCatching {
            val doc = files.read(DOC, Doc.serializer()) ?: return null
            val plain = SealedFile.openBytes(platformKey, Base64.getDecoder().decode(doc.sealed)) ?: return null
            ContractJson.decodeFromString(StoredKey.serializer(), plain.decodeToString())
        }.getOrNull()

    override fun write(key: StoredKey) {
        val plain = ContractJson.encodeToString(StoredKey.serializer(), key).encodeToByteArray()
        files.write(
            DOC,
            Doc.serializer(),
            Doc(Base64.getEncoder().encodeToString(SealedFile.sealBytes(platformKey, plain))),
        )
    }

    override fun clear() = files.delete(DOC)

    private companion object {
        const val DOC = "key"
    }
}

/** What the server holds: not asked yet, no key, or a key. */
enum class ServerKey { Unknown, None, Exists }

/** Something the person should be told about their last step. */
enum class E2EProblem {
    /** A typed key that does not start like one. */
    NotAKey,

    /** A typed key with a part missing: a cut paste. */
    Incomplete,

    /** A typed key with a wrong character. */
    WrongCharacter,

    /** A whole key, but not the one this account has. */
    NotYours,

    /** A key was entered while the account has none yet. */
    NoKeyYet,

    /** A key was being created while another device created one first. */
    AlreadyExists,

    /** The key on the server does not open with this secret: made by a faulty client. */
    Damaged,

    /** The server could not be reached; nothing changed. */
    Unreachable,

    /** The server refused; nothing changed. */
    Refused,
}

data class E2EState(
    val server: ServerKey = ServerKey.Unknown,
    /** When the server's key was made, as the server wrote it. */
    val createdAt: String? = null,
    /** Whether this phone holds the account's key and so reads and writes encrypted todos. */
    val onPhone: Boolean = false,
    /** A key made here whose upload did not get an answer: creating it again finishes it. */
    val unfinished: Boolean = false,
    val loadFailed: Boolean = false,
    val busy: Boolean = false,
    /** The text of a key made just now, shown until the person says they saved it. */
    val justCreated: String? = null,
    /** The key's text, shown because the person asked to see it again. */
    val shown: String? = null,
    val problem: E2EProblem? = null,
)

/**
 * The person's encryption key for one sign-in: whether the account has one, whether this phone holds it, and
 * the three things a person does with it (create, enter, remove from this phone). [key] is what the apps
 * seal and open with; it is null until this phone holds a key the server has confirmed as the account's.
 */
class E2EStore(
    private val remote: E2ERemote,
    private val vault: E2EVault,
    private val io: CoroutineContext = Dispatchers.IO,
) {
    private val _state = MutableStateFlow(E2EState())
    val state: StateFlow<E2EState> = _state.asStateFlow()

    private val _key = MutableStateFlow<E2EKey?>(null)
    val key: StateFlow<E2EKey?> = _key.asStateFlow()

    private val steps = Mutex()

    /** Takes the key this phone kept, so encrypted todos open before the server has answered. */
    suspend fun restore() {
        val stored = withContext(io) { vault.read() } ?: return
        val rebuilt = rebuild(stored) ?: return withContext(io) { vault.clear() }
        if (stored.confirmed) _key.value = rebuilt
        _state.update { it.copy(onPhone = stored.confirmed, unfinished = !stored.confirmed) }
    }

    /** Asks the server whether the account has a key; a kept key that is not the account's is dropped. */
    suspend fun load() =
        steps.withLock {
            val row =
                try {
                    remote.get()
                } catch (e: CancellationException) {
                    throw e
                } catch (e: ApiError) {
                    _state.update { it.copy(loadFailed = true) }
                    return@withLock
                }
            adopt(row)
        }

    private suspend fun adopt(row: E2EKeyRow?) {
        val stored = withContext(io) { vault.read() }
        val kept = stored?.let(::rebuild)
        when {
            row != null && kept != null && kept.kid == row.kid -> {
                if (!stored.confirmed) {
                    withContext(io) { vault.write(stored.copy(confirmed = true)) }
                    // Made here and now the account's: its text has not been shown, whichever step got the answer.
                    _state.update { it.copy(justCreated = kept.text) }
                }
                _key.value = kept
            }
            // Another account's key, or one made here while another device made the account's first.
            row != null && kept != null -> forgetHere()
            // No key on the server: a key made here that never reached it stays until it does, and a confirmed one
            // stays too, since a key is never taken off the server and an answer is no reason to lose it.
        }
        val held = _key.value != null
        _state.update {
            it.copy(
                server = if (row == null) ServerKey.None else ServerKey.Exists,
                createdAt = row?.createdAt,
                onPhone = held,
                unfinished = row == null && stored?.confirmed == false && kept != null,
                loadFailed = false,
            )
        }
    }

    /**
     * Makes the account's key on this phone and stores its public half on the server. The key is kept on the
     * phone before it is sent, so an upload whose answer is lost is finished by trying again with the same key
     * rather than leaving the account with a key nobody has the text of.
     */
    suspend fun create() =
        step {
            val begun = withContext(io) { vault.read() }?.takeIf { !it.confirmed && rebuild(it) != null }
            val stored =
                begun
                    ?: E2EKey.create().let { made ->
                        val upload = made.upload()
                        StoredKey(B64u.encode(made.secret), upload.publicKey, upload.wrappedPrivate, confirmed = false)
                            .also { withContext(io) { vault.write(it) } }
                    }
            val made = rebuild(stored) ?: return@step
            _state.update { it.copy(unfinished = true) }
            val row =
                try {
                    remote.put(E2EKeyUpload(made.kid, stored.publicKey, stored.wrappedPrivate))
                } catch (e: ApiError) {
                    if (e.statusCode == CONFLICT) {
                        withContext(io) { vault.clear() }
                        adopt(remote.get())
                        _state.update { it.copy(problem = E2EProblem.AlreadyExists) }
                        return@step
                    }
                    // A plain no to a key sent for the first time: there is nothing to finish.
                    if (begun == null && !e.isTransient && e.statusCode != null) forgetHere()
                    throw e
                }
            adopt(row)
        }

    /** Takes the key the person typed or pasted, once the server confirms it is this account's. */
    suspend fun enter(text: String) =
        step {
            val secret =
                try {
                    E2E.secretFromText(text)
                } catch (e: InvalidKeyText) {
                    val problem =
                        when (e.problem) {
                            KeyTextProblem.NotAKey -> E2EProblem.NotAKey
                            KeyTextProblem.Incomplete -> E2EProblem.Incomplete
                            KeyTextProblem.WrongCharacter -> E2EProblem.WrongCharacter
                        }
                    _state.update { it.copy(problem = problem) }
                    return@step
                }
            val row = remote.get()
            val problem =
                when {
                    row == null -> E2EProblem.NoKeyYet
                    row.kid != E2E.derive(secret).kid -> E2EProblem.NotYours
                    else -> null
                }
            if (row == null || problem != null) {
                _state.update {
                    it.copy(problem = problem, server = if (row == null) ServerKey.None else ServerKey.Exists)
                }
                return@step
            }
            try {
                E2EKey.of(secret, row.publicKey, row.wrappedPrivate)
            } catch (e: InvalidEnvelope) {
                _state.update { it.copy(problem = E2EProblem.Damaged) }
                return@step
            }
            val stored = StoredKey(B64u.encode(secret), row.publicKey, row.wrappedPrivate, confirmed = true)
            withContext(io) { vault.write(stored) }
            adopt(row)
        }

    /** Removes the key from this phone only; the account keeps it, and encrypted todos read as locked here. */
    suspend fun forget() = steps.withLock { forgetHere() }

    private suspend fun forgetHere() {
        withContext(io) { vault.clear() }
        _key.value = null
        _state.update { it.copy(onPhone = false, unfinished = false, justCreated = null, shown = null) }
    }

    fun acknowledgeCreated() = _state.update { it.copy(justCreated = null) }

    /** Shows the key's text again, for the person to save it; only a phone that holds the key can. */
    fun reveal() = _state.update { it.copy(shown = _key.value?.text) }

    fun hide() = _state.update { it.copy(shown = null) }

    fun problemShown() = _state.update { it.copy(problem = null) }

    private suspend fun step(action: suspend () -> Unit) {
        if (!steps.tryLock()) return
        _state.update { it.copy(busy = true, problem = null) }
        try {
            action()
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            val unreachable = e.isTransient
            _state.update { it.copy(problem = if (unreachable) E2EProblem.Unreachable else E2EProblem.Refused) }
        } finally {
            _state.update { it.copy(busy = false) }
            steps.unlock()
        }
    }

    private fun rebuild(stored: StoredKey): E2EKey? =
        runCatching { E2EKey.of(B64u.decode(stored.secret), stored.publicKey, stored.wrappedPrivate) }.getOrNull()

    private companion object {
        const val CONFLICT = 409
    }
}
