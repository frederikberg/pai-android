package com.frederikberg.pai.kit.dictation

import java.io.File
import java.io.RandomAccessFile
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * A take's own copy of everything captured, 16 kHz PCM16, kept until the take's words are all in: a stretch
 * the connection never delivered is cut from it and transcribed over REST.
 */
interface TakeRecording {
    fun append(samples: ShortArray)

    /** The samples of [range]; shorter when the recording does not reach that far. */
    fun read(range: SampleRange): ShortArray

    fun delete()
}

/** Writes to [file] as it goes, so a long take costs disk rather than memory. */
class FileTakeRecording(
    private val file: File,
) : TakeRecording {
    private val out = RandomAccessFile(file.also { it.parentFile?.mkdirs() }, "rw").also { it.setLength(0) }

    override fun append(samples: ShortArray) {
        val bytes = ByteBuffer.allocate(samples.size * 2).order(ByteOrder.LITTLE_ENDIAN)
        samples.forEach { bytes.putShort(it) }
        out.seek(out.length())
        out.write(bytes.array())
    }

    override fun read(range: SampleRange): ShortArray {
        val available = (out.length() / 2).toInt()
        val end = minOf(range.end, available)
        if (end <= range.start) return ShortArray(0)
        val bytes = ByteArray((end - range.start) * 2)
        out.seek(range.start * 2L)
        out.readFully(bytes)
        val samples = ShortArray(bytes.size / 2)
        ByteBuffer
            .wrap(bytes)
            .order(ByteOrder.LITTLE_ENDIAN)
            .asShortBuffer()
            .get(samples)
        return samples
    }

    override fun delete() {
        runCatching { out.close() }
        file.delete()
    }
}

/** For tests and fixture runs. */
class InMemoryTakeRecording : TakeRecording {
    private var samples = ShortArray(0)
    var deleted = false
        private set

    override fun append(samples: ShortArray) {
        this.samples += samples
    }

    override fun read(range: SampleRange): ShortArray =
        samples.copyOfRange(minOf(range.start, samples.size), minOf(range.end, samples.size))

    override fun delete() {
        deleted = true
    }
}

/** A mono PCM16 WAV file of [samples] at the uplink rate: what the transcription route takes. */
fun wavOf(samples: ShortArray): ByteArray {
    val rate = VoiceFrames.UPLINK_HZ
    val data = samples.size * 2
    val buffer = ByteBuffer.allocate(44 + data).order(ByteOrder.LITTLE_ENDIAN)
    buffer.put("RIFF".toByteArray()).putInt(36 + data).put("WAVE".toByteArray())
    buffer
        .put("fmt ".toByteArray())
        .putInt(16)
        .putShort(1)
        .putShort(1)
        .putInt(rate)
        .putInt(rate * 2)
    buffer.putShort(2).putShort(16)
    buffer.put("data".toByteArray()).putInt(data)
    samples.forEach { buffer.putShort(it) }
    return buffer.array()
}
