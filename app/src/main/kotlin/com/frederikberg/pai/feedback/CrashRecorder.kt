package com.frederikberg.pai.feedback

import android.app.Application
import android.content.Context
import com.frederikberg.pai.BuildConfig
import com.frederikberg.pai.kit.feedback.CrashFile
import com.frederikberg.pai.kit.feedback.CrashRecord
import java.io.File
import java.time.Instant

/** Notes what ended the app unexpectedly, so the next start can offer to send it. Nothing the person wrote is in it. */
object CrashRecorder {
    /** The name of the screen in front, which the navigation keeps current. */
    @Volatile
    var screen: String? = null

    fun file(context: Context): CrashFile = CrashFile(File(context.filesDir, "crash.json"))

    /** Called once when the process starts, before anything can fail. */
    fun install(app: Application) {
        val previous = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            // Noting the crash must never keep it from ending the app the usual way.
            runCatching {
                val at = Instant.now().toString()
                file(app).write(CrashRecord.of(error, BuildConfig.VERSION_NAME, screen?.substringAfterLast('.'), at))
            }
            previous?.uncaughtException(thread, error)
        }
    }
}
