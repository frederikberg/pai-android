package com.frederikberg.pai.composer

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Matrix
import android.media.ExifInterface
import android.net.Uri
import android.provider.OpenableColumns
import androidx.core.content.FileProvider
import com.frederikberg.pai.kit.drafts.PickedFile
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.File
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Turns what a picker, the camera, a paste or another app hands over into files a draft can carry. */
object PickedFiles {
    /** The name a person reads on the photo they took. */
    private val TAKEN = DateTimeFormatter.ofPattern("yyyy-MM-dd-HH-mm-ss", Locale.ROOT)

    /** The longest edge a picture is sent at; a phone photo at full size is several megabytes the session does not need. */
    private const val MAX_EDGE = 2560
    private const val JPEG_QUALITY = 85

    /** Pictures above this size are scaled down and re-encoded; smaller ones go as they are. */
    private const val KEEP_AS_IS_BYTES = 1_500_000

    /** Reads every uri it can; one that cannot be opened is left out rather than failing the rest. */
    suspend fun read(
        context: Context,
        uris: List<Uri>,
        names: List<String?> = emptyList(),
    ): List<PickedFile> =
        withContext(Dispatchers.IO) {
            uris.mapIndexedNotNull { index, uri ->
                runCatching { readOne(context.contentResolver, uri, names.getOrNull(index)) }.getOrNull()
            }
        }

    private fun readOne(
        resolver: ContentResolver,
        uri: Uri,
        name: String?,
    ): PickedFile? {
        val type = resolver.getType(uri) ?: "application/octet-stream"
        val filename = name ?: displayName(resolver, uri) ?: "file"
        val bytes = resolver.openInputStream(uri)?.use { it.readBytes() } ?: return null
        if (type.startsWith("image/") && type != "image/gif" && bytes.size > KEEP_AS_IS_BYTES) {
            shrink(bytes)?.let { return PickedFile(filename.substringBeforeLast('.') + ".jpg", "image/jpeg", it) }
        }
        return PickedFile(filename, type, bytes)
    }

    private fun displayName(
        resolver: ContentResolver,
        uri: Uri,
    ): String? =
        resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            if (cursor.moveToFirst()) cursor.getString(0) else null
        }

    private fun shrink(bytes: ByteArray): ByteArray? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
        val edge = maxOf(bounds.outWidth, bounds.outHeight)
        if (edge <= 0) return null
        var sample = 1
        while (edge / (sample * 2) >= MAX_EDGE) sample *= 2
        val decoded =
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, BitmapFactory.Options().apply { inSampleSize = sample })
                ?: return null
        val scale = minOf(1f, MAX_EDGE.toFloat() / maxOf(decoded.width, decoded.height))
        // Re-encoding drops the EXIF orientation a camera photo relies on, so the turn goes into the pixels.
        val matrix =
            Matrix().apply {
                postScale(scale, scale)
                postRotate(rotationOf(bytes))
            }
        val bitmap = Bitmap.createBitmap(decoded, 0, 0, decoded.width, decoded.height, matrix, true)
        return ByteArrayOutputStream().use { out ->
            bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            out.toByteArray()
        }
    }

    private fun rotationOf(bytes: ByteArray): Float =
        when (ExifInterface(bytes.inputStream()).getAttributeInt(ExifInterface.TAG_ORIENTATION, 0)) {
            ExifInterface.ORIENTATION_ROTATE_90 -> 90f
            ExifInterface.ORIENTATION_ROTATE_180 -> 180f
            ExifInterface.ORIENTATION_ROTATE_270 -> 270f
            else -> 0f
        }

    /** A fresh file the camera writes into, shared through the app's file provider. */
    fun cameraTarget(context: Context): Uri {
        val directory = File(context.cacheDir, "camera").apply { mkdirs() }
        val file = File(directory, "Photo-${LocalDateTime.now().format(TAKEN)}.jpg")
        return FileProvider.getUriForFile(context, "${context.packageName}.files", file)
    }
}
