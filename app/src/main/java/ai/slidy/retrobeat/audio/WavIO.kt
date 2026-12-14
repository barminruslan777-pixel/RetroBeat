package ai.slidy.retrobeat.audio

import java.io.ByteArrayOutputStream
import java.io.File

/** Запись и чтение простого PCM WAV (16 бит, моно). */
object WavIO {

    fun write(file: File, data: FloatArray, sampleRate: Int) {
        val out = ByteArrayOutputStream(44 + data.size * 2)

        fun le16(value: Int) {
            out.write(value and 0xFF)
            out.write((value ushr 8) and 0xFF)
        }

        fun le32(value: Int) {
            le16(value and 0xFFFF)
            le16((value ushr 16) and 0xFFFF)
        }

        out.write("RIFF".toByteArray(Charsets.US_ASCII))
        le32(36 + data.size * 2)
        out.write("WAVE".toByteArray(Charsets.US_ASCII))
        out.write("fmt ".toByteArray(Charsets.US_ASCII))
        le32(16)
        le16(1)                              // PCM
        le16(1)                              // моно
        le32(sampleRate)
        le32(sampleRate * 2)                 // байт в секунду
        le16(2)                              // выравнивание блока
        le16(16)                             // бит на сэмпл
        out.write("data".toByteArray(Charsets.US_ASCII))
        le32(data.size * 2)

        for (value in data) {
            val s = (value.coerceIn(-1f, 1f) * 32767f).toInt()
            le16(s and 0xFFFF)
        }

        file.writeBytes(out.toByteArray())
    }
}

/**
 * Единственный встроенный семпл для проверки программы.
 * Короткий синтезированный щипок на ноте C4 — его можно растягивать по нотам.
 */
object DemoSample {

    fun generate(sampleRate: Int = 44100): FloatArray {
        val frames = (sampleRate * 1.1).toInt()
        val result = FloatArray(frames)
        val f0 = 261.6256

        for (i in 0 until frames) {
            val t = i.toDouble() / sampleRate
            val attack = 1.0 - Math.exp(-t * 500.0)
            val envelope = Math.exp(-t * 3.4) * attack

            var s = Math.sin(2.0 * Math.PI * f0 * t) * 0.55
            s += Math.sin(2.0 * Math.PI * f0 * 2.0 * t) * 0.22 * Math.exp(-t * 1.8)
            s += Math.sin(2.0 * Math.PI * f0 * 3.0 * t) * 0.10 * Math.exp(-t * 2.4)

            result[i] = (s * envelope * 0.75).toFloat()
        }
        return result
    }
}
