package com.frederikberg.pai.signin

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import com.frederikberg.pai.kit.session.Rejection
import com.frederikberg.pai.kit.session.SignInStatus
import com.frederikberg.pai.kit.session.Waiting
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
class SignInPicturesTest {
    @get:Rule
    val compose = createEmptyComposeRule()

    @Test
    fun firstLaunch() = compose.recordScreen("signin") { SignInScreen(SignInUiState(SignInStatus.Idle), {}, {}) }

    @Test
    fun aRefusedSignInWithKeptWork() =
        compose.recordScreen("signin-refused") {
            SignInScreen(
                SignInUiState(
                    SignInStatus.Idle,
                    Rejection("Your account is not known here."),
                    waiting = Waiting(messages = 2, drafts = 1),
                ),
                {},
                {},
            )
        }

    @Test
    fun waitingForTheBrowser() =
        compose.recordScreen("signin-waiting") { SignInScreen(SignInUiState(SignInStatus.WaitingForBrowser), {}, {}) }
}
