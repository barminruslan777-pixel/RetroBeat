package ai.slidy.retrobeat.audio

import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.util.Log
import java.io.ByteArrayOutputStream
import java.io.File

/**
 * Декодирует mp3 / wav / ogg / flac и другие форматы, которые умеет Android,
 * в моно PCM 44100 Гц.
 *
 * Числовые константы PCM-encoding используются вместо AudioFormat.ENCODING_*,
 * чтобы не зависеть от minSdk и не ссылаться на несуществующие имена:
 *   2 = PCM_16BIT, 3 = PCM_8BIT, 4 = PCM_FLOAT, 5 = PCM_24BIT_PACKED, 6 = PCM_32BIT
 */
object AudioDecoder {
    const val TARGET_RATE = 44100
    private const val TAG = "AudioDecoder"

    private const val ENC_16BIT = 2
    private const val ENC_8BIT = 3
    private const val ENC_FLOAT = 4
    private const val ENC_24BIT = 5
    private const val ENC_32BIT = 6

    fun decodeFile(path: String): FloatArray? {
        return try {
            val result = if (path.lowercase().endsWith(".wav")) {
                val wav = runCatching { parseWav(File(path).readBytes()) }.getOrNull()
                if (wav != null && wav.isNotEmpty()) wav
                else decodeWithMediaCodec(path)
            } else {
                decodeWithMediaCodec(path)
            }

            if (result != null && result.isNotEmpty()) {
                val peak = maxAmp(result)
                Log.d(TAG, "Decoded OK: ${result.size} frames, peak=$peak")
                normalize(result)
                result
            } else {
                Log.w(TAG, "Decode returned null/empty: $path")
                null
            }
        } catch (t: Throwable) {
            Log.e(TAG, "Decode failed: $path", t)
            null
        }
    }

    private fun maxAmp(data: FloatArray): Float {
        var m = 0f
        for (v in data) {
            val a = if (v < 0f) -v else v
            if (a > m) m = a
        }
        return m
    }

    /** Поднимает тихие записи, чтобы они были слышны. */
    private fun normalize(data: FloatArray) {
        val peak = maxAmp(data)
        if (peak < 1e-4f) return
        if (peak > 0.95f) return
        val scale = 0.9f / peak
        for (i in data.indices) data[i] *= scale
    }

    // ---------------------------------------------------------------- WAV
    private fun parseWav(bytes: ByteArray): FloatArray? {
        if (bytes.size < 44) return null
        if (String(bytes, 0, 4, Charsets.US_ASCII) != "RIFF") return null

        var pos = 12
        var format = 1
        var channels = 1
        var sampleRate = 44100
        var bits = 16
        var dataOffset = -1
        var dataSize = 0

        while (pos + 8 <= bytes.size) {
            val id = String(bytes, pos, 4, Charsets.US_ASCII)
            val size = leInt(bytes, pos + 4)
            if (size < 0) break
            val body = pos + 8
            when (id) {
                "fmt " -> if (body + 16 <= bytes.size) {
                    format = leShort(bytes, body)
                    channels = leShort(bytes, body + 2).coerceAtLeast(1)
                    sampleRate = leInt(bytes, body + 4).coerceAtLeast(8000)
                    bits = leShort(bytes, body + 14)
                }
                "data" -> {
                    dataOffset = body
                    dataSize = minOf(size, bytes.size - body)
                }
            }
            pos = body + size + (size and 1)
            if (id == "data") break
        }

        if (dataOffset < 0 || dataSize <= 0) return null
        val bytesPerSample = bits / 8
        if (bytesPerSample <= 0) return null
        val frames = dataSize / (bytesPerSample * channels)
        if (frames <= 0) return null

        Log.d(TAG, "WAV: fmt=$format ch=$channels sr=$sampleRate bits=$bits frames=$frames")

        val mono = FloatArray(frames)
        var p = dataOffset
        for (i in 0 until frames) {
            var sum = 0f
            for (ch in 0 until channels) {
                val value = when {
                    bits == 8 -> ((bytes[p].toInt() and 0xFF) - 128) / 128f
                    bits == 16 -> leShortSigned(bytes, p) / 32768f
                    bits == 24 -> {
                        val b0 = bytes[p].toInt() and 0xFF
                        val b1 = bytes[p + 1].toInt() and 0xFF
                        val b2 = bytes[p + 2].toInt()
                        val v = (b2 shl 16) or (b1 shl 8) or b0
                        // знаковое расширение — без него отрицательные сэмплы дают мусор
                        val signed = if (v >= 0x800000) v - 0x1000000 else v
                        signed / 8388608f
                    }
                    bits == 32 && format == 3 ->
                        java.lang.Float.intBitsToFloat(leInt(bytes, p))
                    bits == 32 ->
                        leInt(bytes, p) / 2147483648f
                    bits == 64 && format == 3 ->
                        java.lang.Double.longBitsToDouble(leLong(bytes, p)).toFloat()
                    else -> 0f
                }
                sum += value
                p += bytesPerSample
            }
            mono[i] = sum / channels
        }
        return resample(mono, sampleRate)
    }

    private fun leShort(b: ByteArray, offset: Int): Int =
        (b[offset].toInt() and 0xFF) or ((b[offset + 1].toInt() and 0xFF) shl 8)

    private fun leShortSigned(b: ByteArray, offset: Int): Int {
        val v = leShort(b, offset)
        return if (v >= 0x8000) v - 0x10000 else v
    }

    private fun leInt(b: ByteArray, offset: Int): Int =
        (b[offset].toInt() and 0xFF) or
                ((b[offset + 1].toInt() and 0xFF) shl 8) or
                ((b[offset + 2].toInt() and 0xFF) shl 16) or
                ((b[offset + 3].toInt() and 0xFF) shl 24)

    private fun leLong(b: ByteArray, offset: Int): Long {
        var v = 0L
        for (i in 0 until 8) v = v or ((b[offset + i].toLong() and 0xFF) shl (i * 8))
        return v
    }

    // ------------------------------------------------------------ MediaCodec
    private fun decodeWithMediaCodec(path: String): FloatArray? {
        val extractor = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            extractor.setDataSource(path)
            var trackIndex = -1
            var trackFormat: MediaFormat? = null
            for (i in 0 until extractor.trackCount) {
                val f = extractor.getTrackFormat(i)
                val mime = f.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("audio/")) {
                    trackIndex = i
                    trackFormat = f
                    break
                }
            }
            if (trackIndex < 0) return null
            val format = trackFormat ?: return null
            extractor.selectTrack(trackIndex)
            val mime = format.getString(MediaFormat.KEY_MIME) ?: return null

            val srcRate = if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE))
                format.getInteger(MediaFormat.KEY_SAMPLE_RATE) else TARGET_RATE
            val srcChannels = if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT))
                format.getInteger(MediaFormat.KEY_CHANNEL_COUNT).coerceAtLeast(1) else 1

            val decoder = MediaCodec.createDecoderByType(mime)
            codec = decoder
            decoder.configure(format, null, null, 0)
            decoder.start()

            val pcm = ByteArrayOutputStream()
            val info = MediaCodec.BufferInfo()
            var inputDone = false
            var outputDone = false
            var guard = 0

            // Реальные параметры выхода декодера — могут отличаться от входа!
            var outEncoding = ENC_16BIT
            var outChannels = srcChannels
            var outRate = srcRate

            while (!outputDone && guard < 200000) {
                guard++
                if (!inputDone) {
                    val inIndex = decoder.dequeueInputBuffer(10000)
                    if (inIndex >= 0) {
                        val buffer = decoder.getInputBuffer(inIndex)
                        if (buffer != null) {
                            val size = extractor.readSampleData(buffer, 0)
                            if (size < 0) {
                                decoder.queueInputBuffer(
                                    inIndex, 0, 0, 0,
                                    MediaCodec.BUFFER_FLAG_END_OF_STREAM
                                )
                                inputDone = true
                            } else {
                                decoder.queueInputBuffer(
                                    inIndex, 0, size, extractor.sampleTime, 0
                                )
                                extractor.advance()
                            }
                        }
                    }
                }
                val outIndex = decoder.dequeueOutputBuffer(info, 10000)
                if (outIndex == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) {
                    val outFmt = decoder.outputFormat
                    if (outFmt.containsKey(MediaFormat.KEY_PCM_ENCODING)) {
                        outEncoding = outFmt.getInteger(MediaFormat.KEY_PCM_ENCODING)
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        outChannels = outFmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                            .coerceAtLeast(1)
                    }
                    if (outFmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        outRate = outFmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    Log.d(TAG, "Codec out: enc=$outEncoding ch=$outChannels sr=$outRate")
                } else if (outIndex >= 0) {
                    val buffer = decoder.getOutputBuffer(outIndex)
                    if (buffer != null && info.size > 0) {
                        val chunk = ByteArray(info.size)
                        buffer.position(info.offset)
                        buffer.limit(info.offset + info.size)
                        buffer.get(chunk)
                        pcm.write(chunk)
                    }
                    decoder.releaseOutputBuffer(outIndex, false)
                    if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) {
                        outputDone = true
                    }
                }
            }

            val raw = pcm.toByteArray()
            if (raw.size < 2) return null

            val bytesPerSample = when (outEncoding) {
                ENC_8BIT -> 1
                ENC_16BIT -> 2
                ENC_24BIT -> 3
                ENC_32BIT, ENC_FLOAT -> 4
                else -> 2
            }
            val frameCount = raw.size / (bytesPerSample * outChannels)
            if (frameCount <= 0) return null

            val mono = FloatArray(frameCount)
            var bytePos = 0
            for (frame in 0 until frameCount) {
                var sum = 0f
                for (ch in 0 until outChannels) {
                    val sample = when (outEncoding) {
                        ENC_8BIT ->
                            ((raw[bytePos].toInt() and 0xFF) - 128) / 128f
                        ENC_16BIT -> {
                            val lo = raw[bytePos].toInt() and 0xFF
                            val hi = raw[bytePos + 1].toInt()
                            (((hi shl 8) or lo).toShort().toInt()) / 32768f
                        }
                        ENC_24BIT -> {
                            val b0 = raw[bytePos].toInt() and 0xFF
                            val b1 = raw[bytePos + 1].toInt() and 0xFF
                            val b2 = raw[bytePos + 2].toInt()
                            val v = (b2 shl 16) or (b1 shl 8) or b0
                            val signed = if (v >= 0x800000) v - 0x1000000 else v
                            signed / 8388608f
                        }
                        ENC_32BIT ->
                            leInt(raw, bytePos) / 2147483648f
                        ENC_FLOAT ->
                            java.lang.Float.intBitsToFloat(leInt(raw, bytePos))
                        else -> 0f
                    }
                    sum += sample
                    bytePos += bytesPerSample
                }
                mono[frame] = sum / outChannels
            }
            return resample(mono, outRate)
        } finally {
            try { codec?.stop() } catch (_: Throwable) {}
            try { codec?.release() } catch (_: Throwable) {}
            extractor.release()
        }
    }

    // ------------------------------------------------------------- Resample
    private fun resample(mono: FloatArray, sourceRate: Int): FloatArray {
        if (sourceRate == TARGET_RATE || mono.isEmpty()) return mono
        val outLength = (mono.size.toDouble() * TARGET_RATE / sourceRate)
            .toInt().coerceAtLeast(1)
        val out = FloatArray(outLength)
        val ratio = sourceRate.toDouble() / TARGET_RATE
        for (i in 0 until outLength) {
            val position = i * ratio
            val index = position.toInt()
            if (index >= mono.size - 1) {
                out[i] = mono.last()
                continue
            }
            val fraction = (position - index).toFloat()
            out[i] = mono[index] * (1f - fraction) + mono[index + 1] * fraction
        }
        return out
    }
}