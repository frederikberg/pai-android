package com.frederikberg.pai.signin

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.session.Rejection
import com.frederikberg.pai.kit.session.SignInStatus
import com.frederikberg.pai.kit.session.Waiting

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

@Composable
fun SignInScreen(
    state: SignInUiState,
    onSignIn: () -> Unit,
    onCancel: () -> Unit,
) {
    Scaffold { padding ->
        Column(
            modifier =
                Modifier
                    .fillMaxSize()
                    .padding(padding)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 24.dp, vertical = 32.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Text(stringResource(R.string.app_name), style = MaterialTheme.typography.displaySmall)
            Text(stringResource(R.string.signin_title), style = MaterialTheme.typography.titleLarge)

            if (state.rejection != null) {
                Column {
                    val message =
                        if (state.rejection.deviceRevoked) R.string.signin_device_revoked else R.string.signin_rejected
                    Text(
                        stringResource(message),
                        color = MaterialTheme.colorScheme.error,
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.testTag(SignInTags.REJECTION),
                    )
                    state.rejection.detail?.takeIf { it.isNotBlank() && !state.rejection.deviceRevoked }?.let {
                        Text(it, style = MaterialTheme.typography.bodySmall)
                    }
                }
            }

            if (!state.waiting.isEmpty) {
                Text(
                    stringResource(R.string.signin_kept, keptSummary(state.waiting)),
                    style = MaterialTheme.typography.bodyMedium,
                    modifier = Modifier.testTag(SignInTags.KEPT),
                )
            }

            Button(
                onClick = onSignIn,
                enabled = !state.busy && !state.waitingForBrowser,
                modifier = Modifier.fillMaxWidth().testTag(SignInTags.SIGN_IN),
            ) {
                Text(stringResource(R.string.signin_button))
            }
            Status(state, onCancel)
            Text(stringResource(R.string.signin_footer), style = MaterialTheme.typography.bodySmall)
            if (state.fixtureMode) {
                Text(stringResource(R.string.fixture_mode_label), style = MaterialTheme.typography.labelSmall)
            }
            Spacer(Modifier.height(8.dp))
        }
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

@Composable
private fun Status(
    state: SignInUiState,
    onCancel: () -> Unit,
) {
    when (val status = state.status) {
        SignInStatus.Idle -> Unit
        SignInStatus.Working -> Progress(R.string.signin_working, onCancel = null)
        SignInStatus.Exchanging -> Progress(R.string.signin_exchanging, onCancel = null)
        SignInStatus.WaitingForBrowser -> Progress(R.string.signin_waiting, onCancel)
        is SignInStatus.Failed ->
            Text(
                status.message,
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.testTag(SignInTags.STATUS),
            )
    }
}

@Composable
private fun Progress(
    label: Int,
    onCancel: (() -> Unit)?,
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.testTag(SignInTags.STATUS),
    ) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        Text(stringResource(label), style = MaterialTheme.typography.bodyMedium)
        if (onCancel != null) TextButton(onClick = onCancel) { Text(stringResource(R.string.signin_cancel)) }
    }
}
