package com.frederikberg.pai.kit.quickactions

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.SessionType
import com.frederikberg.pai.kit.net.ApiError
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.SerializationException

/** One text kept on the phone. */
interface KeptText {
    fun read(): String?

    fun write(text: String)
}

/** The arrangement of the person's tiles, kept on this phone. */
class QuickActionsStore(
    private val kept: KeptText,
) {
    private val _arrangement = MutableStateFlow(load())
    val arrangement: StateFlow<QuickActionArrangement> = _arrangement.asStateFlow()

    fun change(transform: (QuickActionArrangement) -> QuickActionArrangement) {
        _arrangement.update { transform(it) }
        kept.write(ContractJson.encodeToString(QuickActionArrangement.serializer(), _arrangement.value))
    }

    private fun load(): QuickActionArrangement {
        val text = kept.read() ?: return QuickActionArrangement.Standard
        return try {
            ContractJson.decodeFromString(QuickActionArrangement.serializer(), text).normalized()
        } catch (e: SerializationException) {
            QuickActionArrangement.Standard
        }
    }
}

/**
 * The session types the server offers this person, by id. The last answer is kept, so a tile shows the same
 * before the server has spoken and while the phone is offline.
 */
class SessionOffer(
    private val fetch: suspend () -> List<SessionType>,
    private val kept: KeptText,
) {
    private val _types =
        MutableStateFlow(
            kept
                .read()
                ?.split(',')
                ?.filter { it.isNotEmpty() }
                ?.toSet() ?: emptySet(),
        )
    val types: StateFlow<Set<String>> = _types.asStateFlow()

    suspend fun refresh() {
        val answer =
            try {
                fetch()
            } catch (e: ApiError) {
                return
            }
        _types.value = answer.map { it.id }.toSet()
        kept.write(_types.value.joinToString(","))
    }
}
