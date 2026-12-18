package com.frederikberg.pai.kit.drafts

import com.frederikberg.pai.contract.Draft
import com.frederikberg.pai.contract.DraftAttachment
import com.frederikberg.pai.contract.DraftAttachmentState
import com.frederikberg.pai.contract.ReadAs
import com.frederikberg.pai.contract.TextState
import com.frederikberg.pai.kit.api.DraftAttachmentText
import com.frederikberg.pai.kit.composer.settle
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.net.RawBody
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.currentTime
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
                createdAt = "t",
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

        /** What the next switch answers: the row as the server then holds it, or a refusal. */
        var switchAnswer: (DraftAttachment) -> DraftAttachment = { it }
        var refusal: ApiError? = null
        val switched = mutableListOf<String>()

        override suspend fun setReadAs(
            key: String,
            id: String,
            readAs: ReadAs,
        ): DraftAttachment {
            switched += "$id:${readAs.raw}"
            refusal?.let { throw it }
            return switchAnswer(row(id).copy(readAs = readAs.raw))
        }

        override suspend fun text(
            key: String,
            id: String,
        ) = DraftAttachmentText(TextState.Ready, "text of $id")

        fun row(id: String) =
            DraftAttachment(
                id,
                "photo.jpg",
                "/up/$id",
                4,
                "image/jpeg",
                DraftAttachmentState.Stored,
                createdAt = "t",
            )
    }

    private val photo = PickedFile("photo.jpg", "image/jpeg", ByteArray(4))

    @Test
    fun aPickedFileUploadsAtOnceAndTheSendClaimsItsRow() =
        runTest {
            val gateway = FakeUploads()
            val store = AttachmentStore(backgroundScope, gateway, newId = { "a1" })
            store.addFiles("s1", listOf(photo))
            settle()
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
            settle()
            // Nothing is lost: a send now carries the bytes and names the upload for the server to drop.
            assertEquals(listOf("photo.jpg"), store.inlineFiles("s1").map { it.filename })
            assertEquals(listOf("a1"), store.supersededIds("s1"))
            assertTrue(store.claimableIds("s1").isEmpty())

            gateway.offline = false
            store.retryUpload("s1", "a1")
            settle()
            assertEquals(listOf("a1"), store.claimableIds("s1"))
            assertTrue(store.inlineFiles("s1").isEmpty())
        }

    @Test
    fun aPictureSwitchedToTextShowsAtOnceAndKeepsTheReadingTheServerAnswers() =
        runTest {
            val gateway = FakeUploads()
            val store = AttachmentStore(backgroundScope, gateway, newId = { "a1" })
            store.addFiles("s1", listOf(photo))
            settle()
            gateway.switchAnswer = { it.copy(textState = TextState.Reading.raw) }

            val problem = store.setReadAs("s1", "a1", ReadAs.Text)

            assertEquals(null, problem)
            assertEquals(listOf("a1:text"), gateway.switched)
            val row =
                store.state.value
                    .chips("s1")
                    .single()
                    .serverRow!!
            assertEquals(ReadAs.Text.raw, row.readAs)
            assertEquals(TextState.Reading.raw, row.textState)
        }

    @Test
    fun aRefusedSwitchPutsTheRowBackAndSaysWhy() =
        runTest {
            val gateway = FakeUploads()
            val store = AttachmentStore(backgroundScope, gateway, newId = { "a1" })
            store.addFiles("s1", listOf(photo))
            settle()
            gateway.refusal = ApiError.Detail("Only JPEG, PNG, GIF and WebP pictures can be sent as text.", 400)

            val problem = store.setReadAs("s1", "a1", ReadAs.Text)

            assertEquals("Only JPEG, PNG, GIF and WebP pictures can be sent as text.", problem)
            assertEquals(
                ReadAs.Image.raw,
                store.state.value
                    .chips("s1")
                    .single()
                    .serverRow!!
                    .readAs,
            )
        }

    @Test
    fun aReadingThatFinishedOnTheServerReachesTheChipThroughTheDraftSync() =
        runTest {
            val gateway = FakeUploads()
            val store = AttachmentStore(backgroundScope, gateway, newId = { "a1" }, clock = { currentTime })
            store.addFiles("s1", listOf(photo))
            settle()
            val reading = gateway.row("a1")
            val finished = reading.copy(readAs = ReadAs.Text.raw, textState = TextState.Ready.raw, textChars = 12)

            store.adoptRemote(
                listOf(Draft("s1", version = 1, attachments = listOf(finished))),
                requestedAtMs =
                    currentTime + 1,
            )

            val row =
                store.state.value
                    .chips("s1")
                    .single()
                    .serverRow!!
            assertEquals(TextState.Ready.raw, row.textState)
            assertEquals(12, row.textChars)
        }

    @Test
    fun aFileStillUploadingHasNoRowToSwitch() =
        runTest {
            val gateway = FakeUploads().apply { offline = true }
            val store = AttachmentStore(backgroundScope, gateway, newId = { "a1" })
            store.addFiles("s1", listOf(photo))
            settle()

            assertEquals(null, store.setReadAs("s1", "a1", ReadAs.Text))
            assertTrue(gateway.switched.isEmpty())
        }
}
