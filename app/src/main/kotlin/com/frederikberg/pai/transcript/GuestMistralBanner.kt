package com.frederikberg.pai.transcript

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.AppGraph
import com.frederikberg.pai.R
import com.frederikberg.pai.composer.modelCatalog
import com.frederikberg.pai.contract.Session
import com.frederikberg.pai.kit.api.setSessionModel
import com.frederikberg.pai.kit.composer.GuestMistral
import com.frederikberg.pai.kit.net.ApiError
import com.frederikberg.pai.kit.session.Connection
import com.frederikberg.pai.kit.transcript.ModelLabels
import com.frederikberg.pai.sessions.momentOf
import com.frederikberg.pai.sessions.sessionDirectory
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.NoticeCard
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiTime
import com.frederikberg.pai.ui.theme.PaiHue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Instant

object GuestMistralBannerTags {
    const val BANNER = "guest-mistral-banner"
}

/**
 * Above the message box of a guest's Mistral chat while the guests' share of the Mistral week is used up: sending is
 * refused until it refills, the text stays in the box, and the chat can be switched to Claude. What is on offer is
 * read when the chat opens and every minute while it is open (the Mistral share runs out between two messages), and
 * again after a refused send.
 */
@Composable
fun GuestMistralBanner(
    graph: AppGraph,
    connection: Connection,
    session: Session?,
    modifier: Modifier = Modifier,
) {
    val capabilities by connection.me.capabilities.collectAsState()
    val guest = capabilities.role != null && !capabilities.isOwner
    val store = remember(connection) { graph.modelCatalog(connection) }
    val catalog by store.catalog.collectAsState()
    // The model the next reply runs on: a switch on its way wins.
    val model = session?.pendingModel ?: session?.model
    val onMistral = guest && ModelLabels.isOtherEngine(model)
    LaunchedEffect(store, onMistral) {
        while (onMistral) {
            store.refresh()
            delay(OFFER_READ_MS)
        }
    }
    if (session == null || !onMistral || !GuestMistral.bannerShows(catalog, model)) return
    val resources = LocalResources.current
    val scope = rememberCoroutineScope()
    val directory = remember(connection) { graph.sessionDirectory(connection) }
    val target = GuestMistral.claudeToSwitchTo(catalog)
    UsedUpBanner(
        until = momentOf(catalog?.mistralOffer?.until),
        onSwitch =
            target?.let { claude ->
                {
                    scope.launch {
                        try {
                            connection.api.setSessionModel(session.id, claude)
                            store.refresh()
                            runCatching { directory.refresh(session.id) }
                        } catch (e: CancellationException) {
                            throw e
                        } catch (e: ApiError) {
                            graph.notices.show(resources.getString(R.string.mistral_switch_failed, e.userMessage))
                        }
                    }
                }
            },
        modifier = modifier,
    )
}

/** The notice itself: when the share refills, and the way over to Claude where there is one. */
@Composable
fun UsedUpBanner(
    until: Instant?,
    onSwitch: (() -> Unit)?,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    NoticeCard(
        text =
            if (until == null) {
                stringResource(R.string.mistral_banner_used_up)
            } else {
                stringResource(R.string.mistral_banner_used_up_until, PaiTime.inSentence(context, until))
            },
        modifier =
            modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 6.dp)
                .testTag(GuestMistralBannerTags.BANNER),
        hue = PaiHue.Amber,
        icon = PaiIcons.hourglassTop,
        action = onSwitch?.let { NoticeAction(stringResource(R.string.mistral_switch_to_claude), it) },
    )
}

private const val OFFER_READ_MS = 60_000L
