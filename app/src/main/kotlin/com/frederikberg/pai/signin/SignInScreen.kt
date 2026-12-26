package com.frederikberg.pai.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Rejection
import com.frederikberg.pai.kit.session.SignInStatus
import com.frederikberg.pai.kit.session.Waiting
import com.frederikberg.pai.start.PaiMark
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiButton
import com.frederikberg.pai.ui.kit.PaiButtonStyle
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.Sign
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiHue
import com.frederikberg.pai.ui.theme.PaiType

/** Stable handles for tests and for driving the screen on a device. */
object SignInTags {
    const val SIGN_IN = "signin-button"
    const val STATUS = "signin-status"
    const val REJECTION = "signin-rejection"
    const val KEPT = "signin-kept"
}

/** What the sign-in screen draws; the route that owns the typing and the browser holds the rest. */
data class SignInUiState(
    val status: SignInStatus,
    /** Set when a stored credential was refused, so the screen can say that instead of reading as a first launch. */
    val rejection: Rejection? = null,
    val fixtureMode: Boolean = false,
    /** Unsent work the phone keeps for the next sign-in. */
    val waiting: Waiting = Waiting.None,
) {
    val busy: Boolean get() = status is SignInStatus.Working || status is SignInStatus.Exchanging
    val waitingForBrowser: Boolean get() = status is SignInStatus.WaitingForBrowser
}

/** What a person without a sign-in sees: what this is, and the one button that goes on. */
@Composable
fun SignInScreen(
    state: SignInUiState,
    onSignIn: () -> Unit,
    onCancel: () -> Unit,
) {
    val colors = PaiColors.current
    PaiScaffold { padding ->
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val screen = maxHeight
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween,
                modifier =
                    Modifier
                        .align(Alignment.TopCenter)
                        .verticalScroll(rememberScrollState())
                        .heightIn(min = screen)
                        .widthIn(max = 480.dp)
                        .fillMaxWidth()
                        .padding(horizontal = 24.dp)
                        .padding(padding),
            ) {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.padding(top = screen * MARK_FROM_TOP, bottom = 32.dp),
                ) {
                    PaiMark()
                    Text(
                        stringResource(R.string.app_name),
                        style = PaiType.display,
                        color = colors.on,
                        modifier = Modifier.padding(top = 24.dp).semantics { heading() },
                    )
                    Text(
                        stringResource(R.string.signin_lead),
                        style = PaiType.body,
                        color = colors.on2,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(top = 8.dp),
                    )
                }
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Problem(state)
                    if (!state.waiting.isEmpty) {
                        NoticeCard(
                            stringResource(R.string.signin_kept, keptSummary(state.waiting)),
                            Modifier.testTag(SignInTags.KEPT),
                        )
                    }
                    PaiButton(
                        stringResource(
                            if (state.status is SignInStatus.Failed) R.string.signin_again else R.string.signin_button,
                        ),
                        onSignIn,
                        Modifier.fillMaxWidth().testTag(SignInTags.SIGN_IN),
                        enabled = !state.busy && !state.waitingForBrowser,
                    )
                    Below(state, onCancel)
                    if (state.fixtureMode) {
                        Text(stringResource(R.string.fixture_mode_label), style = PaiType.meta, color = colors.on3)
                    }
                }
            }
        }
    }
}

/** How far down the mark stands, as a share of the screen: a little above its middle, where the eye lands. */
private const val MARK_FROM_TOP = 0.26f

/** Why there is no sign-in although there was one, or why the last attempt did not work. */
@Composable
private fun Problem(state: SignInUiState) {
    val failed = state.status as? SignInStatus.Failed
    if (failed != null) {
        NoticeCard(
            failed.message,
            Modifier.testTag(SignInTags.STATUS),
            hue = PaiHue.Red,
            icon = Sign.Attention.filled,
        )
        return
    }
    val rejection = state.rejection ?: return
    if (rejection.deviceRevoked) {
        NoticeCard(stringResource(R.string.signin_device_revoked), Modifier.testTag(SignInTags.REJECTION))
    } else {
        val detail = rejection.detail?.takeIf { it.isNotBlank() }
        val refused = stringResource(R.string.signin_rejected)
        NoticeCard(
            text = detail ?: refused,
            modifier = Modifier.testTag(SignInTags.REJECTION),
            title = refused.takeIf { detail != null },
            hue = PaiHue.Red,
            icon = Sign.Attention.filled,
        )
    }
}

/** Under the button: what it does, or what the app is waiting for since it was pressed. */
@Composable
private fun Below(
    state: SignInUiState,
    onCancel: () -> Unit,
) {
    val waiting =
        when (state.status) {
            SignInStatus.Working -> R.string.signin_working
            SignInStatus.Exchanging -> R.string.signin_exchanging
            SignInStatus.WaitingForBrowser -> R.string.signin_waiting
            SignInStatus.Idle, is SignInStatus.Failed -> null
        }
    Text(
        stringResource(waiting ?: R.string.signin_footer),
        style = PaiType.meta,
        color = PaiColors.current.on3,
        textAlign = TextAlign.Center,
        modifier =
            if (waiting == null) {
                Modifier
            } else {
                Modifier.testTag(SignInTags.STATUS).semantics { liveRegion = LiveRegionMode.Polite }
            },
    )
    if (state.waitingForBrowser) {
        PaiButton(stringResource(R.string.signin_cancel), onCancel, style = PaiButtonStyle.Text)
    }
}

/** "2 unsent messages and 1 unsaved draft", naming only what there is. */
@Composable
private fun keptSummary(waiting: Waiting): String {
    val messages =
        pluralStringResource(R.plurals.signin_kept_messages, waiting.messages, waiting.messages)
    val drafts = pluralStringResource(R.plurals.signin_kept_drafts, waiting.drafts, waiting.drafts)
    return when {
        waiting.drafts == 0 -> messages
        waiting.messages == 0 -> drafts
        else -> stringResource(R.string.signin_kept_both, messages, drafts)
    }
}
