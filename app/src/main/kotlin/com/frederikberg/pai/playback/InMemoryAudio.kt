package com.frederikberg.pai.playback

import androidx.annotation.OptIn
import androidx.core.net.toUri
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.ByteArrayDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource

/** An mp3 held in memory as something a player can open: replies are fetched whole, never streamed from a URL. */
@OptIn(UnstableApi::class)
internal fun mp3Source(audio: ByteArray): MediaSource {
    val item =
        MediaItem
            .Builder()
            .setUri("pai-audio://reply".toUri())
            .setMimeType(MimeTypes.AUDIO_MPEG)
            .build()
    return ProgressiveMediaSource.Factory(DataSource.Factory { ByteArrayDataSource(audio) }).createMediaSource(item)
}
