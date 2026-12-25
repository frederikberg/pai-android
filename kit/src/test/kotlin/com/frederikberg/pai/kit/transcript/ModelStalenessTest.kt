package com.frederikberg.pai.kit.transcript

import com.frederikberg.pai.contract.SessionEngine
import com.frederikberg.pai.contract.SessionModelInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A name that moved since the session started offers a catch-up row; the same model in another spelling does not. */
class ModelStalenessTest {
    private fun opus(
        modelId: String?,
        version: String? = "Opus 5.6",
    ) = SessionModelInfo(
        "opus",
        emptyList(),
        "Opus",
        SessionEngine.Claude,
        modelId,
        if (modelId ==
            null
        ) {
            null
        } else {
            version
        },
    )

    @Test
    fun aNewerNameOffersAnUpdateAndAnOlderOneAGoBack() {
        val update = ModelStaleness.of(opus("claude-opus-5-6"), "claude-opus-5-5")
        assertEquals(ModelStaleness.Kind.Update, update?.kind)
        assertEquals("Opus · update to 5.6", update?.rowLabel("Opus"))
        assertEquals("Opus 5.5", update?.running)
        val back = ModelStaleness.of(opus("claude-opus-5-5", "Opus 5.5"), "claude-opus-5-6")
        assertEquals("Opus · back to 5.5", back?.rowLabel("Opus"))
    }

    @Test
    fun versionsCompareNumericallySoFiveTenIsNewerThanFiveNine() {
        val stale = ModelStaleness.of(opus("claude-opus-5-9", "Opus 5.9"), "claude-opus-5-10")
        assertEquals(ModelStaleness.Kind.Back, stale?.kind)
        assertEquals("5.9", stale?.target)
    }

    @Test
    fun aDatedSnapshotOrOneMillionSuffixOfTheSameIdIsInStep() {
        assertNull(ModelStaleness.of(opus("claude-opus-5-6"), "claude-opus-5-6[1m]"))
        assertNull(ModelStaleness.of(opus("claude-opus-5-6"), "claude-opus-5-6-20261201"))
    }

    @Test
    fun anotherFamilyAnUnknownIdOrAnOlderServerSayNothing() {
        assertNull(ModelStaleness.of(opus("claude-opus-5-6"), "claude-sonnet-5-5"))
        assertNull(ModelStaleness.of(opus(null), "claude-opus-5-5"))
        assertNull(ModelStaleness.of(opus("claude-opus-5-6"), null))
        assertNull(ModelStaleness.of(null, "claude-opus-5-5"))
    }

    @Test
    fun theNoteNamesWhatRunsAndWhatTheNameMeansAndTheCost() {
        val note = ModelStaleness.of(opus("claude-opus-5-6"), "claude-opus-5-5[1m]")?.note("Opus")
        assertEquals(
            "This session still runs Opus 5.5; Opus now means 5.6. " +
                "Changing it mid-session re-reads the whole conversation at full price.",
            note,
        )
    }
}
