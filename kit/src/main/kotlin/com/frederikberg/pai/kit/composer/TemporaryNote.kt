package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.kit.cache.DiskStore
import com.frederikberg.pai.kit.drafts.PickedFile
import kotlinx.serialization.builtins.serializer

/** One note that is not sent by itself, kept on this phone until it is emptied. */
class TemporaryNote(
    private val disk: DiskStore,
) {
    @Volatile var text: String = disk.read(NAME, String.serializer()).orEmpty()
        private set

    /** Keeps [text] at once; blocks for the write. */
    @Synchronized
    fun write(text: String) {
        if (text == this.text) return
        this.text = text
        if (text.isEmpty()) disk.delete(NAME) else disk.write(NAME, String.serializer(), text)
    }

    /** The note as a file for a message: what it says reaches the model without standing in the conversation. */
    fun asFile(name: String) = PickedFile(name, "text/plain", text.encodeToByteArray())

    private companion object {
        const val NAME = "temporary-note"
    }
}
