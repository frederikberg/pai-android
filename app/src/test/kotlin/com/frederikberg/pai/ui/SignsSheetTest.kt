package com.frederikberg.pai.ui

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.contract.DisplayState
import com.frederikberg.pai.sessions.StateSign
import com.frederikberg.pai.ui.kit.PaiIcon
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

/** Every sign of the table with its name, on one tall page to look through. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class SignsSheetTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    private val states =
        mapOf(
            Sign.Starting to DisplayState.Starting,
            Sign.Working to DisplayState.Working,
            Sign.Done to DisplayState.Done,
            Sign.Waiting to DisplayState.Blocked,
            Sign.Attention to DisplayState.Error,
            Sign.Closed to DisplayState.Closed,
        )

    @Test
    fun sheet() {
        compose.recordScreen("signs_sheet", heightDp = 1980) {
            Column(Modifier.fillMaxSize().background(PaiColors.current.bg).padding(12.dp)) {
                // The launcher shortcuts, which the home screen draws and no screen of the app does.
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    listOf(
                        R.drawable.ic_shortcut_session,
                        R.drawable.ic_shortcut_todo,
                        R.drawable.ic_shortcut_ultrafast,
                        R.drawable.ic_shortcut_quickactions,
                        R.drawable.ic_shortcut_alarm,
                    ).forEach { Image(painterResource(it), null, Modifier.size(48.dp)) }
                }
                Sign.entries.chunked(2).forEach { pair ->
                    Row(Modifier.padding(vertical = 6.dp)) {
                        pair.forEach { sign ->
                            Row(
                                Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val state = states[sign]
                                if (state != null) {
                                    StateSign(state, Modifier.size(width = 36.dp, height = 24.dp))
                                } else {
                                    PaiIcon(
                                        sign.icon,
                                        null,
                                        Modifier.size(width = 36.dp, height = 24.dp),
                                        tint = sign.tint,
                                    )
                                }
                                Text(sign.title, style = PaiType.meta, color = PaiColors.current.on)
                            }
                        }
                    }
                }
            }
        }
    }
}
