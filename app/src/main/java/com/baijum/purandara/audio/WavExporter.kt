package com.baijum.purandara.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import java.io.File
import java.io.IOException
import java.io.RandomAccessFile
import java.nio.ByteOrder

/**
 * Converts a recording's .m4a (AAC) to a 16-bit mono WAV file for export.
 * Blocking: call off the main thread.
 */
object WavExporter {
    @Throws(IOException::class)
    fun export(m4a: File, wav: File) {
        val extractor = MediaExtractor()
        var decoder: MediaCodec? = null
        try {
            extractor.setDataSource(m4a.path)
            val trackIndex = (0 until extractor.trackCount).firstOrNull {
                extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true
            } ?: throw IOException("no audio in ${m4a.name}")
            extractor.selectTrack(trackIndex)
            val format = extractor.getTrackFormat(trackIndex)
            val codec = MediaCodec.createDecoderByType(checkNotNull(format.getString(MediaFormat.KEY_MIME)))
            decoder = codec
            codec.configure(format, null, null, 0)
            codec.start()
            Session(extractor, codec, format).decode(wav)
        } catch (e: IllegalStateException) {
            throw IOException("could not decode ${m4a.name}", e)
        } finally {
            decoder?.let { runCatching { it.stop() }; it.release() }
            extractor.release()
        }
    }

    private class Session(
        private val extractor: MediaExtractor,
        private val codec: MediaCodec,
        format: MediaFormat,
    ) {
        private var sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
        private var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
        private val info = MediaCodec.BufferInfo()
        private var inputDone = false
        private var outputDone = false

        fun decode(wav: File) {
            RandomAccessFile(wav, "rw").use { out ->
                out.setLength(0)
                out.write(ByteArray(HEADER_SIZE))
                var totalSamples = 0L
                while (!outputDone) {
                    if (!inputDone) feedInput()
                    totalSamples += drainOutput(out)
                }
                out.seek(0)
                out.write(wavHeader(sampleRate, totalSamples * 2))
            }
        }

        private fun feedInput() {
            val index = codec.dequeueInputBuffer(TIMEOUT_MICROS)
            if (index < 0) return
            val size = extractor.readSampleData(checkNotNull(codec.getInputBuffer(index)), 0)
            if (size < 0) {
                codec.queueInputBuffer(index, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM)
                inputDone = true
            } else {
                codec.queueInputBuffer(index, 0, size, extractor.sampleTime, 0)
                extractor.advance()
            }
        }

        private fun drainOutput(out: RandomAccessFile): Long {
            val outIndex = codec.dequeueOutputBuffer(info, TIMEOUT_MICROS)
            if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                sampleRate = codec.outputFormat.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                channels = codec.outputFormat.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
            }
            if (outIndex < 0) return 0
            val frames = writeMono(outIndex, out)
            codec.releaseOutputBuffer(outIndex, false)
            outputDone = info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0
            return frames
        }

        private fun writeMono(index: Int, out: RandomAccessFile): Long {
            if (info.size <= 0) return 0
            val buffer = codec.getOutputBuffer(index)!!.duplicate()
                .apply { position(info.offset); limit(info.offset + info.size) }
            val shorts = buffer.slice().order(ByteOrder.nativeOrder()).asShortBuffer()
            val frames = shorts.remaining() / channels
            val bytes = ByteArray(frames * 2)
            for (f in 0 until frames) {
                var sum = 0
                for (c in 0 until channels) sum += shorts.get(f * channels + c)
                val mono = (sum / channels).toShort()
                bytes[f * 2] = (mono.toInt() and BYTE_MASK).toByte()
                bytes[f * 2 + 1] = (mono.toInt() shr 8 and BYTE_MASK).toByte()
            }
            out.write(bytes)
            return frames.toLong()
        }
    }

    @Suppress("MagicNumber")
    private fun wavHeader(sampleRate: Int, dataSize: Long): ByteArray {
        val header = ByteArray(HEADER_SIZE)
        fun le32(offset: Int, value: Int) {
            header[offset] = (value and BYTE_MASK).toByte()
            header[offset + 1] = (value shr 8 and BYTE_MASK).toByte()
            header[offset + 2] = (value shr 16 and BYTE_MASK).toByte()
            header[offset + 3] = (value shr 24 and BYTE_MASK).toByte()
        }
        fun le16(offset: Int, value: Int) {
            header[offset] = (value and BYTE_MASK).toByte()
            header[offset + 1] = (value shr 8 and BYTE_MASK).toByte()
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

    private const val HEADER_SIZE = 44
    private const val TIMEOUT_MICROS = 10_000L
    private const val BYTE_MASK = 0xFF
}
