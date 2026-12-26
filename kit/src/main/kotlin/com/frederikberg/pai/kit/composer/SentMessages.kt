package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.kit.cache.DiskStore
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer

@Serializable
data class SentMessage(
    val text: String,
    val atMs: Long,
    /** The session it went to; null for the first message of a new one. */
    val sessionId: String? = null,
)

/** The last messages sent from this phone, newest first, to use again. They stay on the phone. */
class SentMessages(
    private val disk: DiskStore,
) {
    private val _messages = MutableStateFlow(disk.read(NAME, SERIALIZER).orEmpty())
    val messages: StateFlow<List<SentMessage>> = _messages.asStateFlow()

    /** Notes [text]; one sent before moves to the top rather than standing there twice. */
    @Synchronized
    fun add(
        text: String,
        atMs: Long,
        sessionId: String? = null,
    ) {
        if (text.isBlank()) return
        val next = (listOf(SentMessage(text, atMs, sessionId)) + _messages.value.filter { it.text != text }).take(KEEP)
        _messages.value = next
        disk.write(NAME, SERIALIZER, next)
    }

    companion object {
        const val KEEP = 50
        private const val NAME = "sent-messages"
        private val SERIALIZER = ListSerializer(SentMessage.serializer())
    }
}
