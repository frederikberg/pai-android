package com.frederikberg.pai.attachments

import androidx.compose.foundation.Image
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.drafts.PictureReading
import com.frederikberg.pai.kit.transcript.AttachmentPaths
import com.frederikberg.pai.kit.transcript.TranscriptPicture
import com.frederikberg.pai.kit.transcript.TranscriptPictures
import com.frederikberg.pai.ui.kit.EmptyState
import com.frederikberg.pai.ui.kit.NoticeAction
import com.frederikberg.pai.ui.kit.PaiIconButton
import com.frederikberg.pai.ui.kit.PaiIcons
import com.frederikberg.pai.ui.kit.PaiScaffold
import com.frederikberg.pai.ui.kit.PushedBar
import com.frederikberg.pai.ui.theme.PaiColors
import com.frederikberg.pai.ui.theme.PaiType
import com.frederikberg.pai.ui.theme.written
import kotlinx.coroutines.CancellationException

object FileViewerTags {
    const val PAGER = "file-viewer-pager"
    const val OPEN = "file-viewer-open"
    const val SHARE = "file-viewer-share"
}

/**
 * One file a session's transcript names. A picture is shown whole, pinch to zoom, and swiping steps
 * through every picture the transcript holds in its order, starting at the one tapped in message
 * [messageId]; a PDF is shown page under page; any other file is offered to the apps that can open or receive it.
 */
@Composable
fun FileViewerScreen(
    sessionId: String,
    path: String,
    messageId: Long?,
    pictures: List<TranscriptPicture>,
    source: AttachmentSource,
    onOpenWith: (String) -> Unit,
    onShare: (String) -> Unit,
    onBack: () -> Unit,
    /** What the viewer says of a picture's text; null leaves the pictures as they are. */
    texts: PictureTexts? = null,
) {
    val isPicture = AttachmentPaths.isPicture(path)
    val start = TranscriptPictures.indexOf(pictures, messageId, path)
    val steps =
        when {
            !isPicture -> emptyList()
            start >= 0 -> pictures
            else -> listOf(TranscriptPicture(messageId, path))
        }
    val versions = remember(pictures) { TranscriptPictures.versions(pictures) }
    val pager = rememberPagerState(initialPage = start.coerceAtLeast(0)) { steps.size }
    val shown = if (isPicture) steps.getOrNull(pager.currentPage)?.path ?: path else path
    val step =
        if (steps.size >
            1
        ) {
            stringResource(R.string.transcript_picture_step, pager.currentPage + 1, steps.size)
        } else {
            null
        }
    PaiScaffold(
        topBar = {
            PushedBar(
                onBack,
                actions = {
                    if (!isPicture) {
                        PaiIconButton(
                            PaiIcons.openInNew,
                            stringResource(R.string.transcript_file_open),
                            { onOpenWith(shown) },
                            Modifier.testTag(FileViewerTags.OPEN),
                        )
                    }
                    PaiIconButton(
                        PaiIcons.iosShare,
                        stringResource(R.string.transcript_file_share),
                        { onShare(shown) },
                        Modifier.testTag(FileViewerTags.SHARE),
                    )
                },
            ) {
                Column {
                    // The end of a file's name says what it is: a long one is shortened in the middle.
                    Text(
                        AttachmentPaths.filename(shown),
                        style = PaiType.title.written,
                        color = PaiColors.current.on,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                    )
                    step?.let { Text(it, style = PaiType.meta, color = PaiColors.current.on2) }
                }
            }
        },
    ) { padding ->
        if (isPicture) {
            Column(Modifier.fillMaxSize().padding(padding)) {
                HorizontalPager(pager, Modifier.weight(1f).fillMaxWidth().testTag(FileViewerTags.PAGER)) { page ->
                    ZoomablePicture(sessionId, steps[page].path, versions[steps[page].path], source)
                }
                if (texts != null && PictureReading.isReadable(shown)) {
                    val shownMessage = steps.getOrNull(pager.currentPage)?.messageId ?: messageId
                    key(pager.currentPage) { SentPictureText(texts, shownMessage, shown) }
                }
            }
        } else if (isPdf(path)) {
            PdfPages(path, source, padding) { FileCard(path, onOpenWith, R.string.transcript_pdf_failed) }
        } else {
            FileCard(path, onOpenWith, R.string.transcript_file_elsewhere)
        }
    }
}

/** A file this app does not show itself: what it is, and the way to one that does. */
@Composable
private fun FileCard(
    path: String,
    onOpenWith: (String) -> Unit,
    text: Int,
) = EmptyState(
    fileIcon(path),
    AttachmentPaths.filename(path),
    stringResource(text),
    action = NoticeAction(stringResource(R.string.transcript_file_open)) { onOpenWith(path) },
)

@Composable
private fun ZoomablePicture(
    sessionId: String,
    path: String,
    version: Long?,
    source: AttachmentSource,
) {
    val key = PictureCache.key(sessionId, path, version)
    var image by remember(key) { mutableStateOf<ImageBitmap?>(PictureCache.cached(key)) }
    var failed by remember(key) { mutableStateOf(false) }
    LaunchedEffect(key) {
        if (image != null) return@LaunchedEffect
        try {
            image = PictureCache.load(key, source, path)
            failed = image == null
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            failed = true
        }
    }
    var scale by remember(key) { mutableFloatStateOf(1f) }
    var offset by remember(key) { mutableStateOf(Offset.Zero) }
    val zoom =
        rememberTransformableState { change, pan, _ ->
            scale = (scale * change).coerceIn(1f, 6f)
            offset = if (scale == 1f) Offset.Zero else offset + pan
        }
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        val current = image
        when {
            current != null ->
                Image(
                    current,
                    contentDescription = AttachmentPaths.filename(path),
                    contentScale = ContentScale.Fit,
                    modifier =
                        Modifier
                            .fillMaxSize()
                            .pointerInput(key) {
                                detectTapGestures(onDoubleTap = {
                                    scale = if (scale > 1f) 1f else 2.5f
                                    offset = Offset.Zero
                                })
                            }
                            // Zooming only once zoomed in or pinching leaves a plain swipe to the pager.
                            .transformable(zoom, canPan = { scale > 1f })
                            .graphicsLayer(
                                scaleX = scale,
                                scaleY = scale,
                                translationX = offset.x,
                                translationY = offset.y,
                            ),
                )
            failed -> Text(stringResource(R.string.transcript_picture_failed, AttachmentPaths.filename(path)))
            else -> Text(AttachmentPaths.filename(path), color = PaiColors.current.on2)
        }
    }
}

/** Fetches [path] for handing to another app; null when it could not be read. */
suspend fun fetchForHandoff(
    source: AttachmentSource,
    path: String,
) = try {
    source.read(path)
} catch (e: CancellationException) {
    throw e
} catch (_: Exception) {
    null
}
