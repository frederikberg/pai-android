package com.frederikberg.pai.alarm

import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.frederikberg.pai.PaiApp
import com.frederikberg.pai.kit.alarm.AlarmStore
import com.frederikberg.pai.kit.session.SessionState
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.ZoneId

/**
 * The screen a ringing alarm shows, over the lock screen and with the display switched on, with one
 * Stop button and Snooze; it closes once nothing rings any more, whichever device stopped it. It reads the
 * alarm list itself while it is up, because the account stream is closed while the app is not in
 * front. Nothing here unlocks the phone.
 */
class RingingActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        showOverLockScreen()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        val graph = (application as PaiApp).currentGraph()
        val alarmId = intent.getStringExtra(EXTRA_ALARM_ID)
        val startName = intent.getStringExtra(EXTRA_ALARM_NAME)
        setContent {
            val sessionState by graph.session.state.collectAsState()
            val connection = (sessionState as? SessionState.SignedIn)?.connection
            if (connection == null) {
                RingingScreen(
                    name = startName,
                    fireAt = null,
                    zone = ZoneId.systemDefault(),
                    stopping = false,
                    onStop = {},
                )
            } else {
                val store: AlarmStore = remember(connection) { graph.alarmStore(connection) }
                val state by store.state.collectAsState()
                val scope = rememberCoroutineScope()
                var stopping by remember { mutableStateOf(false) }
                val lifecycle = LocalLifecycleOwner.current.lifecycle
                LaunchedEffect(store) {
                    lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                        while (true) {
                            store.refresh()
                            delay(AlarmStore.POLL_MS)
                        }
                    }
                }
                val ring =
                    state.ringing.firstOrNull { alarmId == null || it.id == alarmId } ?: state.ringing.firstOrNull()
                // Only an answer from after this screen opened can say that the ring is over.
                val readBefore = remember(store) { state.reads }
                LaunchedEffect(state.reads, ring == null) {
                    if (state.reads > readBefore && ring == null) {
                        AlarmRinging.cancel(this@RingingActivity)
                        finish()
                    }
                }
                // A refused Stop or Snooze says why; the alarm keeps ringing.
                LaunchedEffect(state.error) {
                    state.error?.let {
                        Toast.makeText(this@RingingActivity, it, Toast.LENGTH_LONG).show()
                        store.errorShown()
                    }
                }

                fun act(call: suspend () -> Unit) {
                    stopping = true
                    scope.launch {
                        call()
                        stopping = false
                    }
                }
                val name = ring?.name ?: startName
                RingingScreen(
                    name = name,
                    fireAt = ring?.fireAt,
                    zone = ZoneId.systemDefault(),
                    stopping = stopping,
                    onStop = { act { store.dismissRinging() } },
                    onSnooze = ring?.let { { act { store.snooze(it.name) } } },
                )
            }
        }
    }

    @Suppress("DEPRECATION")
    private fun showOverLockScreen() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O_MR1) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            window.addFlags(
                WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON,
            )
        }
    }

    companion object {
        const val EXTRA_ALARM_ID = "alarm_id"
        const val EXTRA_ALARM_NAME = "alarm_name"
    }
}
