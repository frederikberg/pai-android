package com.frederikberg.pai.kit.drafts

import com.frederikberg.pai.contract.DraftAttachment
import com.frederikberg.pai.contract.DraftAttachmentState
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.net.RawBody
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AttachmentStoreTest {
    private class FakeUploads : AttachmentGateway {
        var offline = false
        val uploaded = mutableListOf<String>()

        override suspend fun upload(
            key: String,
            id: String,
            file: PickedFile,
        ): DraftAttachment {
            if (offline) throw ApiError.Transport("offline", IOException())
            uploaded += id
            return DraftAttachment(
                id,
                file.filename,
                "/up/$id",
                file.bytes.size.toLong(),
                file.contentType,
                DraftAttachmentState.Stored,
                "t",
            )
        }

        override suspend fun remove(
            key: String,
            id: String,
        ) = Unit

        override suspend fun bytes(
            key: String,
            id: String,
        ): RawBody = throw ApiError.Transport("offline", IOException())
    }

    private val photo = PickedFile("photo.jpg", "image/jpeg", ByteArray(4))

    @Test
    fun aPickedFileUploadsAtOnceAndTheSendClaimsItsRow() =
        runTest {
            val gateway = FakeUploads()
            val store = AttachmentStore(backgroundScope, gateway, newId = { "a1" })
            store.addFiles("s1", listOf(photo))
            advanceUntilIdle()
            assertEquals(listOf("a1"), gateway.uploaded)
            assertEquals(listOf("a1"), store.claimableIds("s1"))
            assertTrue(store.inlineFiles("s1").isEmpty())
        }

    @Test
    fun aFailedUploadTravelsInlineAndARetryPutsItOnTheDraft() =
        runTest {
            val gateway = FakeUploads().apply { offline = true }
            val store = AttachmentStore(backgroundScope, gateway, newId = { "a1" })
            store.addFiles("s1", listOf(photo))
            advanceUntilIdle()
            // Nothing is lost: a send now carries the bytes and names the upload for the server to drop.
            assertEquals(listOf("photo.jpg"), store.inlineFiles("s1").map { it.filename })
            assertEquals(listOf("a1"), store.supersededIds("s1"))
            assertTrue(store.claimableIds("s1").isEmpty())

            gateway.offline = false
            store.retryUpload("s1", "a1")
            advanceUntilIdle()
            assertEquals(listOf("a1"), store.claimableIds("s1"))
            assertTrue(store.inlineFiles("s1").isEmpty())
        }
}
