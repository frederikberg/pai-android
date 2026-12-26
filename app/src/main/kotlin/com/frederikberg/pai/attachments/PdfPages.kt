package com.frederikberg.pai.attachments

import android.graphics.Bitmap
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.rememberTransformableState
import androidx.compose.foundation.gestures.transformable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.frederikberg.pai.R
import com.frederikberg.pai.ui.kit.LoadingText
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.io.File

object PdfTags {
    const val PAGES = "pdf-pages"
}

/** An open document. The platform draws one page at a time, so every use waits for the one before. */
private class Pdf(
    private val renderer: PdfRenderer,
    /** Height over width of each page, read before anything is drawn: no page changes its height later. */
    val shapes: List<Float>,
) {
    private val lock = Mutex()
    private var closed = false

    suspend fun page(
        index: Int,
        width: Int,
    ): ImageBitmap? =
        withContext(Dispatchers.IO) {
            lock.withLock {
                if (closed) return@withLock null
                renderer.openPage(index).use { page ->
                    val bitmap =
                        Bitmap.createBitmap(
                            width,
                            (width * shapes[index]).toInt().coerceAtLeast(1),
                            Bitmap.Config.ARGB_8888,
                        )
                    bitmap.eraseColor(android.graphics.Color.WHITE)
                    page.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)
                    bitmap.asImageBitmap()
                }
            }
        }

    suspend fun close() = lock.withLock { closed = true.also { renderer.close() } }

    companion object {
        /** Null for a file that is no PDF this phone can open, a locked one included. */
        fun open(file: File): Pdf? =
            try {
                val renderer = PdfRenderer(ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY))
                val shapes =
                    List(renderer.pageCount) { i -> renderer.openPage(i).use { it.height.toFloat() / it.width } }
                Pdf(renderer, shapes)
            } catch (_: Exception) {
                null
            }
    }
}

private sealed interface PdfLoad {
    data object Loading : PdfLoad

    data object Failed : PdfLoad

    data class Ready(
        val pdf: Pdf,
    ) : PdfLoad
}

private const val MOST_ZOOM = 4f
private const val WIDEST_BITMAP = 2_400

/** The pages of a PDF under each other, two fingers or a double tap to enlarge; [failed] when it cannot be shown. */
@Composable
internal fun PdfPages(
    path: String,
    source: AttachmentSource,
    padding: PaddingValues,
    failed: @Composable () -> Unit,
) {
    val context = LocalContext.current
    var load by remember(path) { mutableStateOf<PdfLoad>(PdfLoad.Loading) }
    val scope = remember { CoroutineScope(Dispatchers.IO) }
    LaunchedEffect(path) {
        val file = File(context.cacheDir, "shown-${path.hashCode()}.pdf")
        load =
            try {
                val body = source.read(path)
                withContext(Dispatchers.IO) {
                    file.writeBytes(body.data)
                    // The open document keeps the file readable; nothing of it stays in the cache.
                    Pdf.open(file).also { file.delete() }
                }?.let { PdfLoad.Ready(it) } ?: PdfLoad.Failed
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                PdfLoad.Failed
            }
    }
    val shown = load
    DisposableEffect(shown) {
        onDispose { if (shown is PdfLoad.Ready) scope.launch { shown.pdf.close() } }
    }
    when (shown) {
        PdfLoad.Loading -> LoadingText()
        PdfLoad.Failed -> failed()
        is PdfLoad.Ready -> Pages(shown.pdf, padding)
    }
}

@Composable
private fun Pages(
    pdf: Pdf,
    padding: PaddingValues,
) {
    var zoom by remember { mutableFloatStateOf(1f) }
    val list = rememberLazyListState()
    val sideways = rememberScrollState()
    val pinch = rememberTransformableState { change, _, _ -> zoom = (zoom * change).coerceIn(1f, MOST_ZOOM) }
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .transformable(pinch, canPan = { false })
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { zoom = if (zoom > 1f) 1f else 2f }) }
            .testTag(PdfTags.PAGES),
    ) {
        val density = LocalDensity.current
        val width = maxWidth * zoom
        LazyColumn(
            state = list,
            modifier = Modifier.fillMaxSize().horizontalScroll(sideways, enabled = zoom > 1f).width(width),
            contentPadding = padding,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(pdf.shapes.size, key = { it }) { index ->
                val pixels = with(density) { width.roundToPx() }.coerceAtMost(WIDEST_BITMAP)
                val page by produceState<ImageBitmap?>(null, index, pixels) { value = pdf.page(index, pixels) }
                Box(Modifier.size(width, width * pdf.shapes[index]).background(Color.White)) {
                    page?.let {
                        Image(
                            it,
                            stringResource(R.string.transcript_pdf_page, index + 1, pdf.shapes.size),
                            Modifier.fillMaxSize(),
                            contentScale = ContentScale.FillBounds,
                        )
                    }
                }
            }
        }
    }
}
