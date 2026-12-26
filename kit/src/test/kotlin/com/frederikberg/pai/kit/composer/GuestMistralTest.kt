package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.MistralOffer
import com.frederikberg.pai.contract.SessionBilling
import com.frederikberg.pai.contract.SessionEngine
import com.frederikberg.pai.contract.SessionModelsResponse
import com.frederikberg.pai.contract.Usage
import com.frederikberg.pai.kit.drafts.DraftEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A guest's answers from a running pod, and what the pickers and the used-up banner make of them. */
class GuestMistralTest {
    private fun resource(
        name: String,
    ) = checkNotNull(javaClass.getResourceAsStream("/pod/$name")).bufferedReader().readText()

    private val catalog: SessionModelsResponse =
        ContractJson.decodeFromString(SessionModelsResponse.serializer(), resource("guest-session-models.json"))

    private val usedUp =
        ContractJson.decodeFromString(
            MistralOffer.serializer(),
            """{"available":false,"reason":"guest_share_used_up","until":"2027-01-02T07:21:33+00:00"}""",
        )

    private fun pickers(
        models: SessionModelsResponse,
        draft: DraftEntry = DraftEntry(sessionType = "ns-guest"),
    ) = NewSessionRules.pickers(draft, emptyList(), models, noMemory = false)

    @Test
    fun theGuestsCatalogueDecodesWithItsGroupsPayersPreviewAndStart() {
        assertEquals(listOf(SessionEngine.Claude, SessionEngine.Vibe), catalog.groups.map { it.engine })
        assertEquals(listOf("Claude", "Mistral"), catalog.groups.map { it.label })
        val flash = catalog.models.single { it.id == "vibe:flash" }
        assertTrue(flash.preview)
        assertNotNull(flash.previewNote)
        assertEquals(SessionBilling.MistralPlan, flash.billing)
        assertEquals("Mistral plan", flash.payerLabel)
        assertTrue(catalog.mistralOffer!!.available)
        assertTrue(catalog.start!!.available)
        assertEquals(listOf("anthropic_api", "mistral_api", "infomaniak"), catalog.ultrafast.groups.map { it.payer })
    }

    @Test
    fun theGuestsUsageHasTheirMistralShareAndNeverTheOwners() {
        val usage = ContractJson.decodeFromString(Usage.serializer(), resource("guest-usage.json"))

        assertNull(usage.mistral)
        val mistral = checkNotNull(usage.guestMistral)
        assertEquals(35.0, mistral.share!!.percent, 0.0)
        assertTrue(mistral.available)
        assertTrue(mistral.planAlert.isEmpty())
    }

    @Test
    fun anOlderPodsAnswerWithNoGroupsOfferOrPayersStillBuildsPickersAndOffersEverything() {
        val older =
            ContractJson.decodeFromString(
                SessionModelsResponse.serializer(),
                """{"models":[{"id":"opus","effort_levels":["low"],"label":"Opus","engine":"claude"},
                   {"id":"vibe:large","effort_levels":[],"label":"Mistral Large","engine":"vibe","billing":"mistral_plan"}],
                   "default_model":"opus","fast_default_model":"sonnet","fast_default_thinking":"low",
                   "ultrafast":{"default_model":"a/b","default_thinking":"low","models":[]}}""",
            )

        val rows = pickers(older, DraftEntry(sessionType = "home")).models

        assertEquals(listOf(null, "opus", "vibe:large"), rows.map { it.id })
        assertTrue("no offer is taken to offer", rows.none { it.unavailable })
        assertFalse(GuestMistral.isUsedUp(older.mistralOffer))
        assertNull(older.start)
    }

    @Test
    fun aMistralModelThatIsNotOnOfferIsShownButNeverTakenAsTheChoice() {
        val closed = catalog.copy(mistralOffer = usedUp)

        val picked = pickers(closed, DraftEntry(sessionType = "ns-guest", model = "vibe:large"))

        assertTrue(picked.models.single { it.id == "vibe:large" }.unavailable)
        assertNull("the choice falls back to Default, which is what a launch sends", picked.selectedModel)
        assertEquals(SessionBilling.ClaudePlan, picked.billing)
        assertEquals(
            "vibe:large",
            pickers(catalog, DraftEntry(sessionType = "ns-guest", model = "vibe:large")).selectedModel,
        )
    }

    @Test
    fun theStartModelPreselectsOnlyAnUntouchedDraftAndOnlyWhenTheServerSaysItCanStart() {
        val start =
            ContractJson.decodeFromString(
                com.frederikberg.pai.contract.SessionStart
                    .serializer(),
                """{"model":"vibe:large","thinking":"high","available":true}""",
            )
        val withStart = catalog.copy(start = start)
        val untouched = DraftEntry(sessionType = "ns-guest")

        assertEquals(StartChoice("vibe:large", "high"), NewSessionRules.startChoice(withStart, untouched))
        assertNull(NewSessionRules.startChoice(withStart, untouched.copy(model = "opus")))
        assertNull(
            "a fast session has its own default",
            NewSessionRules.startChoice(withStart, DraftEntry(sessionType = "fast")),
        )

        val cannot = withStart.copy(start = start.copy(available = false, note = "Mistral is used up for now"))
        assertNull(NewSessionRules.startChoice(cannot, untouched))
        assertEquals("Mistral is used up for now", pickers(cannot, untouched).startNote)
    }

    @Test
    fun theBannerShowsOnlyForAMistralPlanChatWhileTheShareIsUsedUp() {
        val closed = catalog.copy(mistralOffer = usedUp)
        val signedOut =
            catalog.copy(
                mistralOffer = MistralOffer(false, com.frederikberg.pai.contract.MistralOfferReason.SignedOut),
            )

        assertTrue(GuestMistral.bannerShows(closed, "vibe:large"))
        assertFalse("a Claude chat is not stopped", GuestMistral.bannerShows(closed, "opus"))
        assertFalse("open again", GuestMistral.bannerShows(catalog, "vibe:large"))
        assertFalse("another reason is not the share", GuestMistral.bannerShows(signedOut, "vibe:large"))
    }

    @Test
    fun thePlansOwnWeekBeingUsedUpStopsAMistralChatLikeTheShare() {
        val planUsedUp =
            catalog.copy(
                mistralOffer =
                    ContractJson.decodeFromString(
                        MistralOffer.serializer(),
                        """{"available":false,"reason":"plan_used_up","until":null}""",
                    ),
            )

        assertTrue(GuestMistral.bannerShows(planUsedUp, "vibe:large"))
        assertFalse(GuestMistral.bannerShows(planUsedUp, "opus"))
    }

    @Test
    fun switchingToClaudeTakesTheStartModelThenTheDefaultAndNeverAMistralOne() {
        val start =
            ContractJson.decodeFromString(
                com.frederikberg.pai.contract.SessionStart
                    .serializer(),
                """{"model":"vibe:large","available":true}""",
            )

        assertEquals("opus", GuestMistral.claudeToSwitchTo(catalog.copy(start = start)))
        assertNull(GuestMistral.claudeToSwitchTo(null))
    }
}
