package com.frederikberg.pai.feedback

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import androidx.compose.foundation.text.input.TextFieldState
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithTag
import com.frederikberg.pai.kit.feedback.Report
import com.frederikberg.pai.kit.feedback.ReportFile
import com.frederikberg.pai.kit.feedback.ReportSpace
import com.frederikberg.pai.ui.recordScreen
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [35])
class ReportScreensTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val words =
        "Als ich die Tastatur geöffnet habe, war die Antwort plötzlich weg " +
            "und das Feld stand ganz oben."

    private val screen = ReportFile("s", "screen.jpg", "image/jpeg", isScreen = true)

    private fun picture() =
        Bitmap
            .createBitmap(96, 148, Bitmap.Config.ARGB_8888)
            .also { bitmap ->
                val canvas = Canvas(bitmap)
                canvas.drawColor(0xFFFFFFFF.toInt())
                canvas.drawRect(30f, 20f, 88f, 46f, Paint().apply { color = 0xFF2563EB.toInt() })
            }.asImageBitmap()

    private fun view(
        draft: Report,
        session: String? = "Gewürze für veganen Braten",
    ) = ReportView(draft, session, "PAI 1.0.0 · Pixel 8a · Android 16", mapOf("s" to picture(), "p" to picture()))

    private fun shared(
        namespace: String,
        name: String,
    ) = ReportSpace(namespace, name, true)

    @Composable
    private fun Page(view: ReportView) {
        ReportScreen(
            state = view,
            field = TextFieldState(view.draft.text),
            dictation = null,
            onDictate = {},
            onClose = {},
            onSend = {},
            onDiscard = {},
            onAddPicture = {},
            onTakePhoto = {},
            onRemove = {},
            onInclude = {},
            onSpace = {},
        )
    }

    private fun record(
        name: String,
        view: ReportView,
    ) {
        compose.recordScreen(name) {
            Page(view)
        }
    }

    @Test
    fun written() = record("feedback-written", view(Report("1", words, listOf(screen), sessionId = "x")))

    @Test
    fun refusedWithPictures() =
        record(
            "feedback-refused",
            view(
                Report(
                    "1",
                    words,
                    listOf(screen, ReportFile("p", "a.jpg", "image/jpeg")),
                    refusal = "A file is larger than the 50 MB this server takes.",
                ),
                null,
            ),
        )

    @Test
    fun whichSpace() =
        record(
            "feedback-space",
            view(Report("1", words, spaces = listOf(shared("a", "Familie"), shared("b", "Zuhause")))),
        )

    @Test
    fun emptyCannotBeSent() {
        compose.recordScreen(
            "feedback-empty",
            prepare = { onNodeWithTag(ReportTags.SEND).assertIsNotEnabled() },
        ) {
            // The picture the app took by itself says nothing without words.
            Page(view(Report("1", files = listOf(screen)), null))
        }
    }

    @Test
    fun crash() {
        compose.recordScreen("feedback-crash") {
            CrashSheet("Time: 2026-12-26T10:00:00Z\nApp: 1.0.0\njava.lang.IllegalStateException", {}, {})
        }
    }
}
