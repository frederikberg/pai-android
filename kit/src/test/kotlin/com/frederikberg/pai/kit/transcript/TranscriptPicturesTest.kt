package com.frederikberg.pai.kit.transcript

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneOffset

class TranscriptPicturesTest {
    private val labels = TimeLabels(ZoneOffset.UTC)

    // A page rendered, then rebuilt and offered again under the same path between two other pictures.
    private val rows =
        listOf(
            reply(1, "pai-file: /out/b.png\npai-file: /out/a.png\npai-file: /out/c.png"),
            reply(2, "rebuilt:\npai-file: /out/a.png\npai-file: /out/d.png"),
        ).flatMap { MessageRouting.rows(it, labels) }

    @Test
    fun theViewerOpensOnThePictureTappedNotOnAnEarlierMessageShowingTheSamePath() {
        val pictures = TranscriptPictures.of(rows)
        val start = TranscriptPictures.indexOf(pictures, 2, "/out/a.png")

        assertEquals("/out/c.png", pictures[start - 1].path)
        assertEquals("/out/d.png", pictures[start + 1].path)
    }

    @Test
    fun everyPictureOfAPathIsCachedUnderItsLatestMessage() {
        val versions = TranscriptPictures.versions(TranscriptPictures.of(rows))

        assertEquals(2L, versions["/out/a.png"])
        assertEquals(1L, versions["/out/b.png"])
    }
}
