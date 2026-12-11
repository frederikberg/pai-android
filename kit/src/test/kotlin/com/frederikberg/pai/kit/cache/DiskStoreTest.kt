package com.frederikberg.pai.kit.cache

import kotlinx.serialization.Serializable
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class DiskStoreTest {
    @get:Rule
    val folder = TemporaryFolder()

    @Serializable
    data class Page(
        val ids: List<String>,
        val cursor: String? = null,
    )

    private val root: File get() = File(folder.root, "store")

    private fun stores(): List<DiskStore> = listOf(FileDiskStore(root), InMemoryDiskStore())

    @Test
    fun aWrittenDocumentReadsBackAndAWriteReplacesIt() {
        stores().forEach { store ->
            store.write("sessions-page", Page.serializer(), Page(listOf("a", "b"), "c"))
            store.write("sessions-page", Page.serializer(), Page(listOf("d")))

            assertEquals(store::class.simpleName, Page(listOf("d")), store.read("sessions-page", Page.serializer()))
        }
    }

    @Test
    fun aMissingDocumentIsNull() {
        stores().forEach { store -> assertNull(store.read("nothing", Page.serializer())) }
    }

    @Test
    fun aDocumentThatNoLongerDecodesReadsAsAbsent() {
        root.mkdirs()
        File(root, "old").writeText("""{"entries":3}""")

        assertNull(FileDiskStore(root).read("old", Page.serializer()))
    }

    @Test
    fun deleteAndClearForget() {
        stores().forEach { store ->
            store.write("one", Page.serializer(), Page(listOf("a")))
            store.write("two", Page.serializer(), Page(listOf("b")))

            store.delete("one")
            assertNull(store.read("one", Page.serializer()))
            assertEquals(Page(listOf("b")), store.read("two", Page.serializer()))

            store.clear()
            assertNull(store.read("two", Page.serializer()))
        }
        assertFalse(root.exists())
    }

    @Test
    fun aWriteLeavesNoTemporaryFileBehind() {
        FileDiskStore(root).write("tail-00000000-0000-4000-8000-0000000000a1", Page.serializer(), Page(listOf("a")))

        assertEquals(listOf("tail-00000000-0000-4000-8000-0000000000a1"), root.list()!!.toList())
    }

    @Test
    fun aNameIsNeverAPath() {
        stores().forEach { store ->
            listOf("../escape", "a/b", ".hidden", "").forEach { name ->
                assertThrows(name, IllegalArgumentException::class.java) { store.read(name, Page.serializer()) }
                assertThrows(name, IllegalArgumentException::class.java) {
                    store.write(name, Page.serializer(), Page(emptyList()))
                }
            }
        }
    }
}
