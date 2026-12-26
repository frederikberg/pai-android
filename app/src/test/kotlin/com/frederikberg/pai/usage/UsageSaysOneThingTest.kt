package com.frederikberg.pai.usage

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.frederikberg.pai.contract.ContractJson
import com.frederikberg.pai.contract.GuestCredit
import com.frederikberg.pai.contract.Usage
import com.frederikberg.pai.kit.composer.GuestSpace
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.kit.drafts.DraftEntry
import com.frederikberg.pai.kit.nav.AppRegistry
import com.frederikberg.pai.kit.nav.StatusLine
import com.frederikberg.pai.kit.nav.StatusPart
import com.frederikberg.pai.kit.usage.UsageState
import com.frederikberg.pai.kit.usage.tightest
import com.frederikberg.pai.newsession.NewSessionScreen
import com.frederikberg.pai.newsession.NewSessionState
import com.frederikberg.pai.newsession.NewSessionTags
import com.frederikberg.pai.start.AppOnHome
import com.frederikberg.pai.start.AppTile
import com.frederikberg.pai.start.StartScreen
import com.frederikberg.pai.start.StartUiState
import com.frederikberg.pai.ui.theme.PaiTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDateTime

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35], qualifiers = "w412dp-h915dp-xhdpi")
class UsageSaysOneThingTest {
    @get:Rule
    val compose = createComposeRule()

    private val usage =
        ContractJson.decodeFromString(
            Usage.serializer(),
            """{"guest":{"share":{"percent":60.0,"used_percent":30.0,"limit_percent":50.0,"level":"on_pace",
               "resets_at":"2026-11-25T09:00:00+00:00"},"plan_alert":[]}}""",
        )
    private val credit =
        ContractJson.decodeFromString(
            GuestCredit.serializer(),
            """{"enabled":true,"share":{"state":"warning","percent":83.6,"level":"over",
               "resets_at":"2027-01-01T00:00:00+00:00"}}""",
        )
    private val state = UsageState(usage, isLoading = false, credit = credit)
    private val sentence = "Ultra-fast: 84% used this month"

    private enum class Place { Home, Page, Card, Bar }

    private var place by mutableStateOf(Place.Home)

    /** Home holds a part of a line together with a space that does not break, which reads as any other. */
    private fun says(words: String) =
        compose.onNode(
            SemanticsMatcher("says \"$words\"") { node ->
                node.config
                    .getOrNull(
                        SemanticsProperties.Text,
                    ).orEmpty()
                    .any { words in it.text.replace('\u00a0', ' ') }
            },
            useUnmergedTree = true,
        )

    @Test
    fun homeThePageTheNewSessionCardAndTheBarSayTheSameAboutTheTightestBudget() {
        val line = StatusLine(StatusPart.Usage(state.tightest()!!))
        compose.setContent {
            PaiTheme {
                when (place) {
                    Place.Home ->
                        StartScreen(
                            StartUiState(
                                first = listOf(AppOnHome(AppTile.of(AppRegistry.USAGE)!!, line)),
                                rest = emptyList(),
                                now = LocalDateTime.of(2026, 12, 26, 9, 41),
                                name = "Anna",
                                unread = 0,
                            ),
                            onOpen = {},
                            onSettings = {},
                            onNotifications = {},
                            onAsk = {},
                            onRefresh = {},
                            onWaiting = {},
                        )
                    Place.Page -> UsageScreen(state, onRetry = {}, onBack = {})
                    Place.Card ->
                        NewSessionScreen(
                            state =
                                NewSessionState(
                                    pickers =
                                        NewSessionRules.pickers(
                                            DraftEntry(sessionType = "ultrafast"),
                                            emptyList(),
                                            null,
                                            false,
                                        ),
                                    guest = true,
                                    spaces = listOf(GuestSpace("anja", "Anja", shared = false)),
                                    credit = credit.share,
                                ),
                            onBack = {},
                            onType = {},
                            onModel = {},
                            onThinking = {},
                            onNoMemory = {},
                            onPickFolder = {},
                            usageBadge = {},
                            composer = {},
                            onSpace = {},
                        )
                    Place.Bar ->
                        androidx.compose.material3.Text(monthSays(LocalContext.current, state.credit)?.words.orEmpty())
                }
            }
        }

        says(sentence).assertExists()
        place = Place.Page
        says(sentence).assertExists()
        compose.onNodeWithTag(UsageTags.DETAILS).performScrollTo().performClick()
        says("60% used").assertExists()
        place = Place.Card
        compose.onNodeWithTag(NewSessionTags.STRIP).assertExists()
        says(sentence).assertExists()
        place = Place.Bar
        says(sentence).assertExists()
    }
}
