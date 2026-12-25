package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.SessionBilling
import com.frederikberg.pai.contract.SessionModelsResponse
import com.frederikberg.pai.kit.drafts.DraftEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** A route of another engine is handled by the fields the server states on its entry; a server that states none keeps the Hermes-only rules. */
class ModelCapabilitiesTest {
    private val served =
        """
        {"models":[
          {"id":"opus","effort_levels":["low"],"label":"Opus","engine":"claude","needs_claude":true,
           "can_compact":true,"can_fork":true,"no_memory_ok":true,"billing":"claude_plan","session_types":null},
          {"id":"vibe:large","effort_levels":["off","low"],"label":"Vibe · Large","engine":"vibe",
           "needs_claude":false,"can_compact":true,"can_fork":false,"no_memory_ok":false,
           "billing":"mistral_plan","session_types":["custom","home"]},
          {"id":"future:x","effort_levels":[],"label":"Future","engine":"future","needs_claude":false,
           "can_compact":false,"can_fork":false,"no_memory_ok":false,"billing":"someday","session_types":["home"]}],
         "vibe_account":{"signed_in":true,"plan":"Pro","week_pct":40.0},
         "fast_default_model":"sonnet","fast_default_thinking":"low",
         "ultrafast":{"default_model":"a/b","default_thinking":"low","models":[]}}
        """.trimIndent()

    private val unstated =
        """
        {"models":[
          {"id":"opus","effort_levels":["low"],"label":"Opus","engine":"claude"},
          {"id":"hermes:kimi","effort_levels":[],"label":"Hermes · Kimi","engine":"hermes"}],
         "fast_default_model":"sonnet","fast_default_thinking":"low",
         "ultrafast":{"default_model":"a/b","default_thinking":"low","models":[]}}
        """.trimIndent()

    private fun decode(json: String) = ContractJson.decodeFromString(SessionModelsResponse.serializer(), json)

    private fun pickers(
        json: String,
        type: String?,
        noMemory: Boolean = false,
    ) = NewSessionRules.pickers(DraftEntry(sessionType = type), emptyList(), decode(json), noMemory)

    @Test
    fun theFieldsAndAnEngineThisBuildDoesNotKnowDecode() {
        val response = decode(served)
        val vibe = response.models[1]
        assertEquals(SessionBilling.MistralPlan, vibe.billing)
        assertEquals(listOf("custom", "home"), vibe.sessionTypes)
        assertTrue(
            response.models[2]
                .engine.isKnown
                .not(),
        )
        assertEquals("Pro", response.vibeAccount?.plan)
        assertNull(decode(unstated).vibeAccount)
    }

    @Test
    fun aRouteIsOfferedOnlyInTheTypesItNames() {
        assertEquals(listOf("opus", "vibe:large", "future:x"), pickers(served, "home").models.drop(1).map { it.id })
        assertEquals(listOf("opus", "vibe:large"), pickers(served, "custom").models.drop(1).map { it.id })
        assertEquals(listOf("opus"), pickers(served, "fast").models.drop(1).map { it.id })
    }

    @Test
    fun thinkingLevelsComeFromTheEntryAndOffHasAWord() {
        val selected =
            NewSessionRules.pickers(
                DraftEntry(sessionType = "home", model = "vibe:large"),
                emptyList(),
                decode(served),
                false,
            )
        assertEquals(listOf("off", "low"), selected.effortLevels)
        assertEquals("Off", NewSessionRules.effortLabel("off"))
    }

    @Test
    fun noMemoryDisablesWhatTheServerSaysCannotRunIt() {
        val rows = pickers(served, "home", noMemory = true).models.drop(1)
        assertEquals(
            listOf("opus" to false, "vibe:large" to true, "future:x" to true),
            rows.map { it.id to it.disabled },
        )
    }

    @Test
    fun theStatedFlagWinsOverTheEngineName() {
        val response = decode(served)
        val odd = response.copy(models = listOf(response.models[0].copy(noMemoryOk = false)))
        val rows = NewSessionRules.pickers(DraftEntry(sessionType = "home"), emptyList(), odd, noMemory = true).models
        assertTrue(rows.last().disabled)
    }

    @Test
    fun aServerThatStatesNothingKeepsTheHermesRules() {
        assertEquals(listOf("opus", "hermes:kimi"), pickers(unstated, "home").models.drop(1).map { it.id })
        assertEquals(listOf("opus"), pickers(unstated, "fast").models.drop(1).map { it.id })
        assertEquals(listOf(false, true), pickers(unstated, "home", noMemory = true).models.drop(1).map { it.disabled })
    }

    @Test
    fun anEntryThatNamesNoTypesRunsInEveryType() {
        val info = decode(served).models[0]
        assertFalse(ModelCapabilities.restrictsSessionTypes(info))
        val any = info.copy(engine = decode(served).models[1].engine, needsClaude = false, noMemoryOk = false)
        assertFalse(ModelCapabilities.restrictsSessionTypes(any))
        assertTrue(ModelCapabilities.fits(any, "fast"))
    }
}
