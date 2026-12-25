package com.frederikberg.pai.kit.fixtures

import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.util.zip.CRC32
import java.util.zip.Deflater

/** The files of the sample data, made here so no binary is committed: a picture, a PDF. */
internal object FixtureFiles {
    private const val WIDTH = 640
    private const val HEIGHT = 420

    /** A PNG of mountains under an evening sky. */
    fun picture(): ByteArray = picture

    private val picture: ByteArray by lazy {
        val raw = ByteArrayOutputStream(HEIGHT * (WIDTH * 3 + 1))
        for (y in 0 until HEIGHT) {
            raw.write(0)
            for (x in 0 until WIDTH) {
                val rgb = colour(x, y)
                raw.write(rgb shr 16 and 0xFF)
                raw.write(rgb shr 8 and 0xFF)
                raw.write(rgb and 0xFF)
            }
        }
        val header =
            ByteBuffer
                .allocate(13)
                .putInt(WIDTH)
                .putInt(HEIGHT)
                .put(8)
                .put(2)
                .put(0)
                .put(0)
                .put(0)
                .array()
        byteArrayOf(-119, 80, 78, 71, 13, 10, 26, 10) +
            chunk("IHDR", header) +
            chunk("IDAT", deflate(raw.toByteArray())) +
            chunk("IEND", ByteArray(0))
    }

    private fun colour(
        x: Int,
        y: Int,
    ): Int {
        val far = 250 - triangle(x, 210, 150) - triangle(x, 520, 110)
        val near = 330 - triangle(x, 90, 130) - triangle(x, 380, 170)
        val sun = (x - 500) * (x - 500) + (y - 80) * (y - 80) < 38 * 38
        return when {
            y > 360 -> mix(0x4F7A3A, 0x2F4F28, y - 360, 60)
            y > near -> if (y < near + 26 && near < 210) 0xF2F4F8 else 0x46607A
            y > far -> if (y < far + 22 && far < 150) 0xE8ECF4 else 0x8296B0
            sun -> 0xFFE3A3
            else -> mix(0x5A86C5, 0xF4C69A, y, 300)
        }
    }

    private fun triangle(
        x: Int,
        peak: Int,
        height: Int,
    ): Int = (height - kotlin.math.abs(x - peak) * 3 / 4).coerceAtLeast(0)

    private fun mix(
        from: Int,
        to: Int,
        at: Int,
        of: Int,
    ): Int =
        listOf(16, 8, 0).fold(0) { colour, shift ->
            val a = from shr shift and 0xFF
            val b = to shr shift and 0xFF
            colour or ((a + (b - a) * at.coerceIn(0, of) / of) shl shift)
        }

    private fun deflate(data: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        deflater.setInput(data)
        deflater.finish()
        val out = ByteArrayOutputStream()
        val buffer = ByteArray(4096)
        while (!deflater.finished()) out.write(buffer, 0, deflater.deflate(buffer))
        deflater.end()
        return out.toByteArray()
    }

    private fun chunk(
        type: String,
        data: ByteArray,
    ): ByteArray {
        val name = type.toByteArray()
        val crc = CRC32()
        crc.update(name)
        crc.update(data)
        return ByteBuffer
            .allocate(data.size + 12)
            .putInt(data.size)
            .put(name)
            .put(data)
            .putInt(crc.value.toInt())
            .array()
    }

    /** A one-page PDF that says [title]; ASCII only. */
    fun pdf(title: String): ByteArray {
        val content = "BT /F1 24 Tf 72 760 Td ($title) Tj ET"
        val objects =
            listOf(
                "<< /Type /Catalog /Pages 2 0 R >>",
                "<< /Type /Pages /Kids [3 0 R] /Count 1 >>",
                "<< /Type /Page /Parent 2 0 R /MediaBox [0 0 595 842] /Contents 4 0 R " +
                    "/Resources << /Font << /F1 5 0 R >> >> >>",
                "<< /Length ${content.length} >>\nstream\n$content\nendstream",
                "<< /Type /Font /Subtype /Type1 /BaseFont /Helvetica >>",
            )
        val out = StringBuilder("%PDF-1.4\n")
        val offsets =
            objects.mapIndexed { index, body ->
                out.length.also { out.append("${index + 1} 0 obj\n$body\nendobj\n") }
            }
        val xref = out.length
        out.append("xref\n0 ${objects.size + 1}\n0000000000 65535 f \n")
        offsets.forEach { out.append("%010d 00000 n \n".format(it)) }
        out.append("trailer\n<< /Size ${objects.size + 1} /Root 1 0 R >>\nstartxref\n$xref\n%%EOF\n")
        return out.toString().toByteArray()
    }
}
