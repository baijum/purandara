package com.baijum.purandara.audio

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File
import java.io.RandomAccessFile
import kotlin.io.path.createTempDirectory

class WavExporterTest {

    @Test
    fun truncatesPreviousContent() {
        val dir = createTempDirectory("wav-test").toFile()
        try {
            val wav = File(dir, "test.wav")
            val longPcm = ByteArray(176_400) { (it % 256).toByte() }
            writeRawWav(wav, 44100, longPcm)
            assertEquals(44L + longPcm.size, wav.length())

            val shortPcm = ByteArray(88_200) { 0x7F }
            writeRawWav(wav, 44100, shortPcm)

            assertEquals(
                "File must be exactly header + short PCM, with no trailing bytes",
                44L + shortPcm.size,
                wav.length(),
            )
        } finally {
            dir.deleteRecursively()
        }
    }

    private fun writeRawWav(wav: File, sampleRate: Int, pcm: ByteArray) {
        RandomAccessFile(wav, "rw").use { out ->
            out.setLength(0)
            out.write(ByteArray(HEADER_SIZE))
            out.write(pcm)
            out.seek(0)
            out.write(wavHeader(sampleRate, pcm.size.toLong()))
        }
    }

    @Suppress("MagicNumber")
    private fun wavHeader(sampleRate: Int, dataSize: Long): ByteArray {
        val header = ByteArray(HEADER_SIZE)
        fun le32(offset: Int, value: Int) {
            header[offset] = (value and 0xFF).toByte()
            header[offset + 1] = (value shr 8 and 0xFF).toByte()
            header[offset + 2] = (value shr 16 and 0xFF).toByte()
            header[offset + 3] = (value shr 24 and 0xFF).toByte()
        }
        fun le16(offset: Int, value: Int) {
            header[offset] = (value and 0xFF).toByte()
            header[offset + 1] = (value shr 8 and 0xFF).toByte()
        }
        "RIFF".toByteArray().copyInto(header, 0)
        le32(4, (dataSize + HEADER_SIZE - 8).toInt())
        "WAVE".toByteArray().copyInto(header, 8)
        "fmt ".toByteArray().copyInto(header, 12)
        le32(16, 16)
        le16(20, 1)
        le16(22, 1)
        le32(24, sampleRate)
        le32(28, sampleRate * 2)
        le16(32, 2)
        le16(34, 16)
        "data".toByteArray().copyInto(header, 36)
        le32(40, dataSize.toInt())
        return header
    }

    companion object {
        private const val HEADER_SIZE = 44
    }
}
