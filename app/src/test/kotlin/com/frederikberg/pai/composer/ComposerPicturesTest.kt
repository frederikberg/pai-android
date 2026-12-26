package com.frederikberg.pai.composer

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.material3.Text
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import com.frederikberg.pai.dictation.PastRecordingsScreen
import com.frederikberg.pai.dictation.RecordingBarContent
import com.frederikberg.pai.dictation.RecordingView
import com.frederikberg.pai.kit.composer.SentMessage
import com.frederikberg.pai.kit.dictation.KeptRecording
import com.frederikberg.pai.kit.playback.PlaybackCurrent
import com.frederikberg.pai.kit.playback.PlaybackStatus
import com.frederikberg.pai.playback.PlaybackActions
import com.frederikberg.pai.playback.PlaybackBarContent
import com.frederikberg.pai.playback.PlaybackBarState
import com.frederikberg.pai.playback.PlaybackSheet
import com.frederikberg.pai.playback.PlaybackSheetState
import com.frederikberg.pai.share.ShareScreen
import com.frederikberg.pai.share.ShareState
import com.frederikberg.pai.share.ShareTarget
import com.frederikberg.pai.share.ShareWay
import com.frederikberg.pai.share.SharedFile
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.recordScreen
import com.frederikberg.pai.ui.theme.PaiType
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.ByteArrayOutputStream

/** The message box and what belongs to it, as pictures to look at. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ComposerPicturesTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val garden =
        PictureBytes(
            ByteArrayOutputStream().use { out ->
                val picture = Bitmap.createBitmap(300, 200, Bitmap.Config.ARGB_8888)
                for (y in 0 until 200) {
                    for (x in 0 until 300) {
                        picture.setPixel(
                            x,
                            y,
                            0xFF205020.toInt() + x / 2 + (y / 2 shl 16),
                        )
                    }
                }
                picture.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.toByteArray()
            },
        )

    private fun box(
        name: String,
        text: String,
        view: ComposerView,
        recording: RecordingView? = null,
        words: String = "",
    ) = compose.recordScreen(name) {
        PaiScaffold(
            topBar = { PushedBar("Gewürze für veganen Braten", {}) },
            bottomBar = {
                ComposerBar(
                    TextFieldState(text),
                    view,
                    ComposerActions(),
                    recording = recording?.let { { RecordingBarContent(it, {}, {}, words = words) } },
                )
            },
        ) { Box(Modifier.fillMaxSize()) { Text("Dazu 1 TL Salz und ½ TL Pfeffer.", style = PaiType.body) } }
    }

    @Test
    fun theBox() {
        box("composer-empty", "", ComposerView())
        box("composer-stop", "", ComposerView(turnRuns = true))
        box(
            "composer-full",
            "Und wie lange muss der Braten in den Ofen?",
            ComposerView(
                canSend = true,
                chips =
                    listOf(
                        AttachmentChip("1", "garten.png", ChipState.Ready, picture = garden),
                        AttachmentChip("2", "rezept.png", ChipState.Uploading, picture = garden),
                        AttachmentChip("3", "Bescheid.pdf", ChipState.Ready),
                    ),
                refusal = "This month's share of fast chats is used up. It starts again on 1 January.",
                earlierDraft = true,
            ),
        )
    }

    @Test
    fun theRecordingBar() {
        val levels = listOf(0f, .2f, .5f, .9f, 1f, .6f, .4f, .7f, .3f, .1f, 0f, 0f)
        box(
            "recording",
            "",
            ComposerView(),
            RecordingView.Recording(7, levels),
            "Wie lange muss der Braten in den Ofen, wenn er schon vorgekocht ist",
        )
        box("recording-offline", "", ComposerView(), RecordingView.Recording(83, levels, offline = true))
        box("recording-finishing", "", ComposerView(), RecordingView.Finishing)
        box("recording-refused", "", ComposerView(), RecordingView.NotAllowed())
        box("recording-refused-once", "", ComposerView(), RecordingView.NotAllowed(askable = true))
        box(
            "recording-kept",
            "",
            ComposerView(),
            RecordingView.Ended("No connection. The recording is kept in Past recordings."),
        )
    }

    @Test
    fun whatThePlusBringsBack() {
        compose.recordScreen("plus-sheet") {
            PlusSheet(
                PlusView(
                    clipboardHasPicture = true,
                    recordings = 3,
                    readAloud = true,
                    canMoveToBackground = true,
                ),
                {},
                {},
                {},
            )
        }
        compose.recordScreen("past-messages") {
            PastMessagesScreen(
                listOf(
                    SentMessage(
                        "Welche Gewürze kann man nehmen, um eine Fleisch-Gewürzmischung zu ersetzen?",
                        1_766_700_000_000,
                    ),
                    SentMessage("Danke!", 1_766_600_000_000),
                ),
                {},
                {},
            )
        }
        compose.recordScreen("past-recordings") {
            PastRecordingsScreen(
                listOf(
                    KeptRecording(
                        "a",
                        "x",
                        1_766_700_000_000,
                        16_000 * 42,
                        "Schreib auf die Einkaufsliste Milch, Brot und Eier",
                        true,
                    ),
                    KeptRecording("b", "x", 1_766_600_000_000, 16_000 * 7),
                    KeptRecording("c", "x", 1_766_500_000_000, 16_000 * 95, "Erinnere mich bitte daran, dass"),
                ),
                setOf(),
                {},
                {},
                {},
                {},
            )
        }
        compose.recordScreen("past-recordings-empty") { PastRecordingsScreen(emptyList(), emptySet(), {}, {}, {}, {}) }
        compose.recordScreen(
            "temporary-note",
        ) { NoteScreen(TextFieldState("WLAN im Ferienhaus: Seeblick"), {}, {}, {}) }
    }

    @Test
    fun readingAloud() {
        val now =
            PlaybackCurrent("s", 1, "Die Grundmischung passt zu fast allem.", PlaybackStatus.Playing, 65_000, 150_000)
        compose.recordScreen("playback-line") {
            PaiScaffold(
                bottomBar = {
                    Column {
                        PlaybackBarContent(PlaybackBarState(on = true), PlaybackActions())
                        PlaybackBarContent(PlaybackBarState(on = true, current = now), PlaybackActions())
                        ComposerBar(TextFieldState(""), ComposerView(), ComposerActions())
                    }
                },
            ) {}
        }
        compose.recordScreen("playback-player") {
            PlaybackSheet(
                PlaybackSheetState("Gewürze für veganen Braten", true, true, now, 1.25, emptyList(), emptySet()),
                PlaybackActions(),
            )
        }
    }

    @Test
    fun sharing() {
        val state =
            ShareState(
                "Linsenbraten mit Rotweinsoße\nhttps://example.com/rezepte/linsenbraten",
                listOf(SharedFile("braten.png", garden)),
                sessions =
                    listOf(
                        ShareTarget("1", "Gewürze für veganen Braten"),
                        ShareTarget("2", "Brief vom Finanzamt"),
                    ),
                session = "1",
                lists = listOf(ShareTarget("l", "Haushalt")),
                list = "l",
            )
        compose.recordScreen("share-session") {
            ShareScreen(state.copy(way = ShareWay.Session), TextFieldState(""), {}, {}, {}, {}, {})
        }
        compose.recordScreen("share-todo") {
            ShareScreen(
                state.copy(way = ShareWay.Todo),
                TextFieldState("Linsenbraten mit Rotweinsoße"),
                {},
                {},
                {},
                {},
                {},
            )
        }
    }
}
