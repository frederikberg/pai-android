package com.frederikberg.pai.feedback

import android.app.Application
import androidx.compose.runtime.Composable
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.kit.session.Connection

/** Notes what ended the app unexpectedly, so the next start can offer to send it. Nothing the person wrote is in it. */
object CrashRecorder {
    /** The name of the screen in front, which the navigation keeps current. */
    @Volatile
    var screen: String? = null

    /** Called once when the process starts, before anything can fail. */
    fun install(app: Application) = Unit
}

/** Offers to send the note of the last crash, once, over whatever is on screen. */
@Composable
fun CrashSheetHost(
    graph: AppGraph,
    connection: Connection,
) = Unit
