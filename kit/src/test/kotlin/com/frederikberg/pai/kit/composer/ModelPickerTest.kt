package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.ApiSessionGroup
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.MistralOffer
import com.frederikberg.pai.contract.MistralOfferReason
import com.frederikberg.pai.contract.SessionEngine
import com.frederikberg.pai.contract.SessionModelGroup
import com.frederikberg.pai.contract.SessionModelInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ModelPickerTest {
    private val groups =
        listOf(
            SessionModelGroup(SessionEngine.Claude, "Claude", "Claude plan"),
            SessionModelGroup(SessionEngine.Vibe, "Mistral", "Mistral plan"),
        )

    private fun sections(
        engines: List<SessionEngine>,
        offer: MistralOffer? = null,
        groups: List<SessionModelGroup> = this.groups,
    ) = ModelPicker.sections(engines, { it }, groups, offer)

    @Test
    fun modelsFallIntoTheServersGroupsInTheServersOrderWhateverOrderTheyCameIn() {
        val result = sections(listOf(SessionEngine.Vibe, SessionEngine.Claude, SessionEngine.Vibe))

        assertEquals(listOf("Claude", "Mistral"), result.map { it.group?.label })
        assertEquals(listOf(1, 2), result.map { it.items.size })
    }

    @Test
    fun theMistralGroupStaysWithItsReasonWhileNothingCanBeOffered() {
        val closed = MistralOffer(false, MistralOfferReason.GuestShareUsedUp, "2027-01-02T07:21:33+00:00")

        val result = sections(listOf(SessionEngine.Claude), closed)

        assertEquals(listOf("Claude", "Mistral"), result.map { it.group?.label })
        assertEquals(closed, result.last().offerNote)
        assertTrue(result.last().items.isEmpty())
        assertEquals(
            listOf("Claude"),
            sections(listOf(SessionEngine.Claude), MistralOffer(true)).map { it.group?.label },
        )
    }

    @Test
    fun aModelOfAnEngineNoGroupNamesIsKeptInAListOfItsOwnAndNoGroupsMeansOneList() {
        val result = sections(listOf(SessionEngine.Claude, SessionEngine.Hermes))

        assertEquals(listOf("Claude", null), result.map { it.group?.label })
        assertEquals(listOf(SessionEngine.Hermes), result.last().items)
        assertEquals(1, sections(listOf(SessionEngine.Claude, SessionEngine.Vibe), groups = emptyList()).size)
        assertTrue(sections(emptyList(), groups = emptyList()).isEmpty())
    }

    @Test
    fun ultraFastModelsAreGroupedByPayerInTheServersOrderAndAnUnnamedPayerStillShows() {
        val payers =
            listOf(ApiSessionGroup("anthropic_api", "Anthropic API"), ApiSessionGroup("infomaniak", "Infomaniak"))

        val result = ModelPicker.byPayer(listOf("infomaniak", "anthropic_api", "mistral_api"), { it }, payers)

        assertEquals(listOf("Anthropic API", "Infomaniak", null), result.map { it.first?.label })
        assertEquals(listOf("mistral_api"), result.last().second)
    }

    private fun info(
        engine: SessionEngine,
        payerLabel: String? = null,
        preview: Boolean = false,
        note: String? = null,
    ) = ContractJson.decodeFromString(
        SessionModelInfo.serializer(),
        """{"id":"m","label":"M","engine":"${engine.raw}","preview":$preview,
            "payer_label":${payerLabel?.let { "\"$it\"" }},"preview_note":${note?.let { "\"$it\"" }}}""",
    )

    @Test
    fun aPlainClaudeModelHasNothingToSayButAnotherEnginesAndAPreviewDo() {
        assertNull(ModelPicker.about(info(SessionEngine.Claude, "Claude plan"), groups))

        val mistral = ModelPicker.about(info(SessionEngine.Vibe, "Mistral plan"), groups)
        assertEquals("Mistral", mistral?.groupLabel)
        assertEquals("Mistral plan", mistral?.payerLabel)

        assertEquals(
            "Be careful",
            ModelPicker.about(info(SessionEngine.Claude, "Claude plan", true, "Be careful"), groups)?.previewNote,
        )
    }
}
