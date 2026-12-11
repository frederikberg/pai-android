package com.frederikberg.pai.kit.cache

import com.frederikberg.pai.contract.ContractJson
import kotlinx.serialization.KSerializer
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException
import java.nio.file.AtomicMoveNotSupportedException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * Named JSON documents kept across restarts: a copy of server data shown at a cold start and while
 * offline, or something the server does not have yet. Reads and writes block; call them off the main
 * thread.
 *
 * A [name] is one plain file name (letters, digits, `.`, `_`, `-`, not starting with a dot), so an id
 * from the server can be part of it but never a path.
 */
interface DiskStore {
    /** The document, or null when there is none or it no longer decodes (written by an older build). */
    fun <T> read(
        name: String,
        serializer: KSerializer<T>,
    ): T?

    /** Replaces the document whole: a reader sees the old one or the new one, never a part. */
    fun <T> write(
        name: String,
        serializer: KSerializer<T>,
        value: T,
    )

    fun delete(name: String)

    /** Forgets every document of this store. */
    fun clear()

    companion object {
        private val NAME = Regex("[A-Za-z0-9_-][A-Za-z0-9._-]*")

        fun requireName(name: String) {
            require(NAME.matches(name)) { "not a document name: $name" }
        }
    }
}

/** One directory of files, written through a temporary file and a rename. */
class FileDiskStore(
    private val root: File,
    private val json: Json = ContractJson,
) : DiskStore {
    override fun <T> read(
        name: String,
        serializer: KSerializer<T>,
    ): T? {
        val file = fileOf(name)
        val text =
            try {
                if (!file.isFile) return null
                file.readText()
            } catch (e: IOException) {
                return null
            }
        return try {
            json.decodeFromString(serializer, text)
        } catch (e: SerializationException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    override fun <T> write(
        name: String,
        serializer: KSerializer<T>,
        value: T,
    ) {
        val file = fileOf(name)
        root.mkdirs()
        val temporary = File.createTempFile(".tmp-$name", null, root)
        try {
            temporary.writeText(json.encodeToString(serializer, value))
            try {
                Files.move(
                    temporary.toPath(),
                    file.toPath(),
                    StandardCopyOption.ATOMIC_MOVE,
                    StandardCopyOption.REPLACE_EXISTING,
                )
            } catch (e: AtomicMoveNotSupportedException) {
                Files.move(temporary.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        } finally {
            temporary.delete()
        }
    }

    override fun delete(name: String) {
        fileOf(name).delete()
    }

    override fun clear() {
        root.deleteRecursively()
    }

    private fun fileOf(name: String): File {
        DiskStore.requireName(name)
        return File(root, name)
    }
}

/**
 * The same documents in memory, encoded as the file store encodes them, for tests and for a fixture
 * run, which keeps nothing on the device.
 */
class InMemoryDiskStore(
    private val json: Json = ContractJson,
) : DiskStore {
    private val documents = HashMap<String, String>()

    override fun <T> read(
        name: String,
        serializer: KSerializer<T>,
    ): T? {
        DiskStore.requireName(name)
        val text = synchronized(documents) { documents[name] } ?: return null
        return try {
            json.decodeFromString(serializer, text)
        } catch (e: SerializationException) {
            null
        } catch (e: IllegalArgumentException) {
            null
        }
    }

    override fun <T> write(
        name: String,
        serializer: KSerializer<T>,
        value: T,
    ) {
        DiskStore.requireName(name)
        val text = json.encodeToString(serializer, value)
        synchronized(documents) { documents[name] = text }
    }

    override fun delete(name: String) {
        DiskStore.requireName(name)
        synchronized(documents) { documents.remove(name) }
    }

    override fun clear() {
        synchronized(documents) { documents.clear() }
    }
}
