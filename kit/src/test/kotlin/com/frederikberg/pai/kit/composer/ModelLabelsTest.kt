package com.frederikberg.pai.kit.composer

import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.SessionModelsResponse
import com.frederikberg.pai.kit.drafts.DraftEntry
import org.junit.Assert.assertEquals
import org.junit.Test

/** The server words each name's version; an older server sends none and the pickers keep today's labels. */
class ModelLabelsTest {
    private val current =
        """
        {"models":[
          {"id":"opus","effort_levels":["low"],"label":"Opus","engine":"claude",
           "model_id":"claude-opus-5-6","version_label":"Opus 5.6"},
          {"id":"hermes:kimi","effort_levels":[],"label":"Hermes · Kimi","engine":"hermes"}],
         "default_model":"opus","fast_default_model":"sonnet","fast_default_thinking":"low",
         "ultrafast":{"default_model":"a/b","default_thinking":"low","models":[]}}
        """.trimIndent()

    private val older =
        """
        {"models":[{"id":"opus","effort_levels":["low"],"label":"Opus","engine":"claude"}],
         "fast_default_model":"sonnet","fast_default_thinking":"low",
         "ultrafast":{"default_model":"a/b","default_thinking":"low","models":[]}}
        """.trimIndent()

    private fun pickers(json: String) =
        NewSessionRules.pickers(
            DraftEntry(sessionType = "home"),
            emptyList(),
            ContractJson.decodeFromString(SessionModelsResponse.serializer(), json),
            noMemory = false,
        )

    @Test
    fun pickersReadNameAndVersionAndTheDefaultRowNamesWhatItStartsOn() {
        val rows = pickers(current).models
        assertEquals(listOf("Default · Opus 5.6", "Opus · 5.6"), rows.take(2).map { it.label })
    }

    @Test
    fun anOlderServerKeepsTodaysLabels() {
        assertEquals(listOf("Default", "Opus"), pickers(older).models.take(2).map { it.label })
    }
}
