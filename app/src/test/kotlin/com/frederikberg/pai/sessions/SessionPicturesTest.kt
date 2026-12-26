package com.frederikberg.pai.sessions

import androidx.compose.material3.Text
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.contract.GuestCreditShare
import com.frederikberg.pai.contract.GuestCreditState
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.contract.SessionKind
import com.frederikberg.pai.contract.SessionState
import com.frederikberg.pai.contract.SessionStatus
import com.frederikberg.pai.contract.SessionType
import com.frederikberg.pai.contract.UsagePaceLevel
import com.frederikberg.pai.kit.composer.GuestSpace
import com.frederikberg.pai.kit.composer.NewSessionRules
import com.frederikberg.pai.kit.drafts.DraftEntry
import com.frederikberg.pai.kit.sessions.SessionListContents
import com.frederikberg.pai.kit.sessions.SessionListPhase
import com.frederikberg.pai.kit.sessions.SessionListState
import com.frederikberg.pai.kit.sessions.SessionPlace
import com.frederikberg.pai.kit.sessions.SessionSearchState
import com.frederikberg.pai.newsession.GoesAlongRow
import com.frederikberg.pai.newsession.NewSessionScreen
import com.frederikberg.pai.newsession.NewSessionState
import com.frederikberg.pai.newsession.NewSessionTags
import com.frederikberg.pai.ui.recordScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.util.Locale

/** The screens of the session list and of starting one, recorded in light, dark and large text. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class SessionPicturesTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val now = Instant.parse("2026-11-20T17:30:00Z")
    private val today = Instant.parse("2026-11-20T00:00:00Z")

    private fun session(
        id: String,
        title: String,
        display: DisplayState,
        at: String,
        first: String? = null,
        pinned: Boolean = false,
        kind: SessionKind? = null,
    ) = Session(
        kind = kind,
        id = id,
        sessionType = "ns-waltraud",
        status = SessionStatus.Active,
        title = title,
        displayState = display,
        state = if (display == DisplayState.Closed) SessionState.Closed else SessionState.Ready,
        lastActivityAt = at,
        createdAt = at,
        initialMessage = first,
        pinnedAt = if (pinned) "2026-11-01T00:00:00+00:00" else null,
        sessionTokens = 18_400,
        effectiveIdleTimeoutMinutes = 120,
    )

    private val rows =
        listOf(
            session(
                "a",
                "Einkaufsliste für Sonntag",
                DisplayState.Blocked,
                "2026-11-20T17:12:00+00:00",
                "Was fehlt uns noch für das Essen am Sonntag?",
            ),
            session(
                "c",
                "Gewürze für veganen Braten",
                DisplayState.Done,
                "2026-11-20T17:00:00+00:00",
                "Welche Gewürze passen zu einem veganen Braten?",
                pinned = true,
            ),
            session(
                "u",
                "Öffnungszeiten vom Schwimmbad",
                DisplayState.Done,
                "2026-11-20T17:08:00+00:00",
                "Wann macht das Schwimmbad morgen auf?",
                kind = SessionKind.Ultrafast,
            ),
            session("b", "Zugverbindung nach Hamburg vergleichen", DisplayState.Working, "2026-11-20T17:05:00+00:00"),
            session(
                "d",
                "Balkonpflanzen im Winter",
                DisplayState.Done,
                "2026-11-19T15:00:00+00:00",
                "Wie überwintern meine Geranien auf dem Balkon?",
            ),
            session(
                "e",
                "Brief an die Hausverwaltung",
                DisplayState.Closed,
                "2026-11-16T09:00:00+00:00",
                "Schreib einen höflichen Brief an Frau Lindner.",
            ),
            session(
                "f",
                "Rezept: Linsensuppe wie bei Oma",
                DisplayState.Closed,
                "2026-11-02T09:00:00+00:00",
                "Wie hat Oma die Linsensuppe gemacht?",
            ),
        )

    private fun german(test: () -> Unit) {
        val before = Locale.getDefault()
        Locale.setDefault(Locale.GERMANY)
        try {
            test()
        } finally {
            Locale.setDefault(before)
        }
    }

    @Test
    fun theSessionList() {
        val list =
            SessionListState(
                SessionListPhase.Ready,
                rows,
                places =
                    rows.associate {
                        it.id to
                            when {
                                it.displayState == DisplayState.Blocked -> SessionPlace.Waiting
                                it.pinnedAt != null -> SessionPlace.Pinned
                                else -> SessionPlace.ByTime
                            }
                    },
            )
        val search = SessionSearchState()
        compose.recordScreen("sessions") {
            SessionsScreen(list, search, SessionListContents.of(list, search, today), now, null, SessionsCallbacks())
        }
    }

    @Test
    fun theSessionSheet() {
        compose.recordScreen("session-sheet") {
            SessionActionsSheet(
                SessionSheetState(rows[1], model = "Opus 5.5", now = now),
                SessionSheetCallbacks(),
                onDismiss = {},
            )
        }
    }

    @Test
    fun theSessionSheetWithTheRest() {
        compose.recordScreen(
            "session-sheet-more",
            prepare = { onNodeWithTag(SessionsTags.ACTION_MORE).performScrollTo().performClick() },
        ) {
            SessionActionsSheet(
                SessionSheetState(rows[1], model = "Opus 5.5", now = now),
                SessionSheetCallbacks(),
                onDismiss = {},
            )
        }
    }

    @Test
    fun theRenameSheet() {
        compose.recordScreen("session-rename") {
            SessionRenameSheet(rows[1].copy(titleLocked = true), onRename = { _, _ -> null }, onDismiss = {})
        }
    }

    @Test
    fun newUltraFastSessionOfAGuest() = newSession("new-session")

    @Test
    fun newSessionWithItsOptions() =
        newSession("new-session-options") {
            onNodeWithTag(NewSessionTags.OPTIONS).performScrollTo().performClick()
        }

    private fun newSession(
        name: String,
        prepare: ComposeTestRule.() -> Unit = {},
    ) {
        val types =
            listOf(
                SessionType("ns-waltraud", "Waltraud", "home"),
                SessionType("ns-familie", "Familie", "home", shared = true),
                SessionType("ultrafast", "Ultra-fast", "bolt"),
            )
        val pickers = NewSessionRules.pickers(DraftEntry(sessionType = "ultrafast"), types, null, false)
        compose.recordScreen(name, prepare = prepare) {
            NewSessionScreen(
                state =
                    NewSessionState(
                        pickers = pickers,
                        guest = true,
                        spaces =
                            listOf(
                                GuestSpace("waltraud", "Waltraud", false),
                                GuestSpace("familie", "Familie", true),
                            ),
                        space = GuestSpace("familie", "Familie", true),
                        credit =
                            GuestCreditShare(
                                GuestCreditState.Ok,
                                16.0,
                                UsagePaceLevel.OnPace,
                                "2026-12-01T00:00:00+00:00",
                            ),
                        goesAlong = listOf(GoesAlongRow.Report("r", "Reiseplan Hamburg")),
                    ),
                onBack = {},
                onType = {},
                onModel = {},
                onThinking = {},
                onNoMemory = {},
                onPickFolder = {},
                usageBadge = {},
                composer = { Text("  [composer]") },
            )
        }
    }
}
