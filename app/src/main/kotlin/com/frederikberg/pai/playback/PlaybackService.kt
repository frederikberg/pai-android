package com.frederikberg.pai.playback

import android.app.PendingIntent
import android.content.Intent
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import com.frederikberg.pai.MainActivity
import com.frederikberg.pai.PaiApp
import com.frederikberg.pai.kit.session.SessionState

/**
 * The foreground service that keeps a reply playing with the screen off or the app in the background, and
 * puts the system's media controls (notification, lock screen, headset, watch) around the player. The
 * player is [PlaybackController.sessionPlayer]: it shows the engine's state and sends every command back to
 * the engine, so the service holds no playback logic.
 *
 * The app binds it by connecting a media controller while a reply is in hand; the service starts as a
 * foreground service by itself once the player plays, and ends when the controller is released.
 */
class PlaybackService : MediaSessionService() {
    private var session: MediaSession? = null

    override fun onCreate() {
        super.onCreate()
        val graph = (application as PaiApp).currentGraph()
        val connection = (graph.session.state.value as? SessionState.SignedIn)?.connection
        if (connection == null) {
            stopSelf()
            return
        }
        val open =
            PendingIntent.getActivity(
                this,
                0,
                Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
        session = MediaSession.Builder(this, graph.playback(connection).sessionPlayer).setSessionActivity(open).build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onDestroy() {
        // The player belongs to the sign-in, not to the service: only the session around it goes.
        session?.release()
        session = null
        super.onDestroy()
    }
}
