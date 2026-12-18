package com.frederikberg.pai.attachments

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.util.LruCache
import android.webkit.MimeTypeMap
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import com.frederikberg.pai.R
import com.frederikberg.pai.kit.net.RawBody
import com.frederikberg.pai.kit.transcript.AttachmentPaths
import com.frederikberg.pai.kit.transcript.RowBounds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException

object AttachmentTags {
    const val PICTURE = "attachment-picture"
    const val CHIP = "attachment-chip"
}

/** Reads a file a session's machine holds; the transcript's own fetch, with the bearer. */
fun interface AttachmentSource {
    suspend fun read(path: String): RawBody
}

/**
 * Pictures decoded for the screen, shared by every row and the viewer so scrolling back to a picture
 * draws it at once. Decoding is scaled to [maxSide] so a camera photo costs a phone screen's worth of
 * memory, not its own.
 */
object PictureCache {
    private val cache =
        object : LruCache<String, ImageBitmap>(48 * 1024 * 1024) {
            override fun sizeOf(
                key: String,
                value: ImageBitmap,
            ): Int = value.width * value.height * 4
        }

    /** Where a picture of [path] at [version] is kept: the same path at a newer version is another entry. */
    fun key(
        sessionId: String,
        path: String,
        version: Long?,
    ): String = "$sessionId|$path|${version ?: ""}"

    fun cached(key: String): ImageBitmap? = cache.get(key)

    suspend fun load(
        key: String,
        source: AttachmentSource,
        path: String,
        maxSide: Int = 2048,
    ): ImageBitmap? {
        cache.get(key)?.let { return it }
        val bytes = source.read(path).data
        val bitmap =
            withContext(Dispatchers.Default) {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
                var sample = 1
                while (maxOf(bounds.outWidth, bounds.outHeight) / (sample * 2) >= maxSide) sample *= 2
                BitmapFactory.decodeByteArray(
                    bytes,
                    0,
                    bytes.size,
                    BitmapFactory.Options().apply {
                        inSampleSize =
                            sample
                    },
                )
            } ?: return null
        return bitmap.asImageBitmap().also { cache.put(key, it) }
    }
}

private sealed interface PictureLoad {
    data object Loading : PictureLoad

    data class Ready(
        val image: ImageBitmap,
    ) : PictureLoad

    data object Failed : PictureLoad
}

/**
 * A picture inside a row: a box of one fixed height whether it is loading, drawn or failed, so a fetch
 * never changes the row's height under the reader. A tap opens the viewer. Cached under [version]
 * (`TranscriptPictures.versions`), so a file offered again under the same path is fetched anew.
 */
@Composable
fun AttachmentPicture(
    sessionId: String,
    path: String,
    source: AttachmentSource,
    version: Long?,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val key = PictureCache.key(sessionId, path, version)
    var load by remember(key) {
        mutableStateOf(
            PictureCache.cached(key)?.let { PictureLoad.Ready(it) } ?: PictureLoad.Loading,
        )
    }
    LaunchedEffect(key) {
        if (load is PictureLoad.Ready) return@LaunchedEffect
        load =
            try {
                PictureCache.load(key, source, path)?.let { PictureLoad.Ready(it) } ?: PictureLoad.Failed
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                PictureLoad.Failed
            }
    }
    val name = AttachmentPaths.filename(path)
    Box(
        modifier
            .fillMaxWidth()
            .height(RowBounds.PICTURE_HEIGHT_DP.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onOpen)
            .semantics { contentDescription = name }
            .testTag(AttachmentTags.PICTURE),
        contentAlignment = Alignment.Center,
    ) {
        when (val current = load) {
            is PictureLoad.Ready ->
                Image(
                    current.image,
                    contentDescription = null,
                    contentScale = ContentScale.Fit,
                    modifier = Modifier.fillMaxSize(),
                )
            PictureLoad.Loading ->
                Text(
                    name,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            PictureLoad.Failed ->
                Text(
                    stringResource(R.string.transcript_picture_failed, name),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(12.dp),
                )
        }
    }
}

/** A file that is not drawn in place: its name, tapped to open the viewer. */
@Composable
fun FileChip(
    path: String,
    onOpen: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier
            .widthIn(max = 320.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .clickable(onClick = onOpen)
            .padding(horizontal = 12.dp, vertical = 6.dp)
            .testTag(AttachmentTags.CHIP),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            AttachmentPaths.filename(path),
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSecondaryContainer,
            maxLines = 1,
            overflow = TextOverflow.MiddleEllipsis,
        )
    }
}

/** Writes a fetched file where the app's file provider serves it and hands it to another app: to open, or to send on. */
object AttachmentHandoff {
    /** Off the main thread, since a file can be large; null when the phone could not store it (full, say). */
    suspend fun write(
        context: Context,
        body: RawBody,
        fallbackName: String,
    ): File? =
        withContext(Dispatchers.IO) {
            val directory = File(context.cacheDir, "outgoing").apply { mkdirs() }
            // A name of dots alone would point at a directory, not a file in this one.
            val name =
                (body.suggestedFilename ?: fallbackName)
                    .replace(Regex("[^A-Za-z0-9._-]"), "_")
                    .takeUnless { it.all { c -> c == '.' } } ?: "file"
            try {
                File(directory, name).apply { writeBytes(body.data) }
            } catch (_: IOException) {
                null
            }
        }

    fun intent(
        context: Context,
        file: File,
        contentType: String?,
        send: Boolean,
    ): Intent {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.files", file)
        val type =
            contentType?.substringBefore(';')?.trim()?.takeIf { it.isNotEmpty() && it != "application/octet-stream" }
                ?: MimeTypeMap.getSingleton().getMimeTypeFromExtension(file.extension.lowercase())
                ?: "*/*"
        val intent =
            if (send) {
                Intent(Intent.ACTION_SEND).setType(type).putExtra(Intent.EXTRA_STREAM, uri)
            } else {
                Intent(Intent.ACTION_VIEW).setDataAndType(uri, type)
            }
        return Intent.createChooser(intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), null)
    }
}
