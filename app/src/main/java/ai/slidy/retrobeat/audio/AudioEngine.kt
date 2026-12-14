package ai.slidy.retrobeat.audio

import ai.slidy.retrobeat.model.Note
import ai.slidy.retrobeat.model.Project
import android.media.AudioAttributes
import android.media.AudioFormat
import android.media.AudioTrack
import android.util.Log
import java.io.File
import java.util.concurrent.ConcurrentHashMap

/**
 * Программный микшер: один AudioTrack, голоса с ресемплингом по высоте тона,
 * 16-шаговый секвенсор и осциллограф.
 */
class AudioEngine(
    private val project: Project,
    private val samplesDir: File
) {
    companion object {
        const val SAMPLE_RATE = 44100
        const val STEPS = 16
        private const val TAG = "AudioEngine"
    }

    private val samples = ConcurrentHashMap<String, FloatArray>()
    private val voices = ArrayList<Voice>()
    private val lock = Any()

    @Volatile private var playing = false
    @Volatile private var paused = false
    @Volatile private var running = true

    @Volatile var isPlaying: Boolean = false
        private set
    @Volatile var isArrangementPlaying: Boolean = false
        private set
    @Volatile var currentStep: Int = 0
        private set
    @Volatile var currentColumn: Int = 0
        private set
    @Volatile var scope: FloatArray = FloatArray(192)
        private set

    @Volatile private var stepFrames: Double = 60.0 * SAMPLE_RATE / 120.0 / 4.0
    private var framePos: Double = 0.0
    private var nextStepFrame: Double = 0.0
    private var playStep: Int = 0
    private var arrangementMode = false
    private var arrangementColumn = 0
    private var lastArrangementColumn = 0

    private var track: AudioTrack? = null
    private var thread: Thread? = null

    init {
        setBpm(project.bpm)
        thread = Thread { audioLoop() }.apply {
            priority = Thread.MAX_PRIORITY
            start()
        }
    }

    fun setBpm(bpm: Int) {
        val safe = bpm.coerceIn(40, 300)
        stepFrames = 60.0 * SAMPLE_RATE / safe / 4.0
    }

    fun putSample(id: String, data: FloatArray) {
        samples[id] = data
    }

    fun hasSample(id: String): Boolean = samples.containsKey(id)

    fun preloadAsync(onDone: () -> Unit = {}) {
        Thread {
            for (sample in project.samples) {
                if (!samples.containsKey(sample.id)) {
                    val file = File(samplesDir, sample.file)
                    if (file.exists()) {
                        AudioDecoder.decodeFile(file.absolutePath)?.let {
                            samples[sample.id] = it
                        }
                    }
                }
            }
            onDone()
        }.start()
    }

    /**
     * Включает воспроизведение. arrangement = true — играть клипы плейлиста
     * по колонкам; иначе — текущий паттерн по кругу.
     */
    fun togglePlay(arrangement: Boolean = false): Boolean {
        val clips = synchronized(project.clips) { project.clips.toList() }
        if (project.currentPattern() == null && clips.isEmpty()) return false
        synchronized(lock) {
            if (playing) {
                playing = false
                isPlaying = false
                isArrangementPlaying = false
                voices.clear()
                currentStep = 0
                currentColumn = 0
            } else {
                voices.clear()
                playStep = 0
                currentStep = 0
                arrangementColumn = 0
                currentColumn = 0
                lastArrangementColumn = clips.maxOfOrNull { it.column } ?: 0
                arrangementMode = arrangement && clips.isNotEmpty()
                nextStepFrame = framePos
                playing = true
                isPlaying = true
                isArrangementPlaying = arrangementMode
            }
        }
        return true
    }

    fun stop() {
        synchronized(lock) {
            playing = false
            isPlaying = false
            isArrangementPlaying = false
            voices.clear()
            currentStep = 0
            currentColumn = 0
        }
    }

    /** Короткое прослушивание ноты (нажатие на клавишу пианорола). */
    fun noteOn(sampleId: String, pitch: Int) {
        val data = samples[sampleId] ?: return
        val sample = project.samples.firstOrNull { it.id == sampleId } ?: return
        synchronized(lock) {
            voices.add(
                Voice(
                    data = data,
                    rate = Math.pow(2.0, (pitch - 60) / 12.0),
                    gain = sample.volume,
                    framesLeft = SAMPLE_RATE.toLong()
                )
            )
        }
    }

    fun pause() {
        paused = true
    }

    fun resume() {
        paused = false
    }

    fun release() {
        running = false
        try {
            track?.pause()
        } catch (_: Throwable) {
        }
        try {
            track?.flush()
        } catch (_: Throwable) {
        }
        thread?.interrupt()
    }

    // ------------------------------------------------------------- Sequencer
    private fun triggerStep(step: Int) {
        val pattern = project.currentPattern() ?: return
        val notes = synchronized(pattern.notes) { pattern.notes.toList() }
        for (note in notes) {
            if (note.step == step) addVoice(note)
        }
    }

    private fun triggerArrangementStep(step: Int) {
        val clips = synchronized(project.clips) { project.clips.toList() }
        for (clip in clips) {
            if (clip.column != arrangementColumn) continue
            val pattern = project.patternById(clip.patternId) ?: continue
            val notes = synchronized(pattern.notes) { pattern.notes.toList() }
            for (note in notes) {
                if (note.step == step) addVoice(note)
            }
        }
    }

    private fun addVoice(note: Note) {
        val data = samples[note.sampleId] ?: return
        val sample = project.samples.firstOrNull { it.id == note.sampleId } ?: return
        val gate = (note.length.coerceAtLeast(1) * stepFrames).toLong()
        voices.add(
            Voice(
                data = data,
                rate = Math.pow(2.0, (note.pitch - 60) / 12.0),
                gain = sample.volume,
                framesLeft = gate
            )
        )
    }

    // ------------------------------------------------------------- Audio loop
    private fun audioLoop() {
        val bufferFrames = 1024
        val minBuffer = AudioTrack.getMinBufferSize(
            SAMPLE_RATE,
            AudioFormat.CHANNEL_OUT_STEREO,
            AudioFormat.ENCODING_PCM_16BIT
        )
        val bufferSize = maxOf(minBuffer, bufferFrames * 4)

        val audioTrack = try {
            AudioTrack.Builder()
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setAudioFormat(
                    AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(SAMPLE_RATE)
                        .setChannelMask(AudioFormat.CHANNEL_OUT_STEREO)
                        .build()
                )
                .setBufferSizeInBytes(bufferSize)
                .setTransferMode(AudioTrack.MODE_STREAM)
                .build()
        } catch (t: Throwable) {
            Log.e(TAG, "AudioTrack create failed", t)
            null
        }
        track = audioTrack
        try {
            audioTrack?.play()
        } catch (_: Throwable) {
        }
        if (audioTrack != null) {
            Log.d(TAG, "AudioTrack started, state=${audioTrack.playState}")
        }

        val mix = FloatArray(bufferFrames * 2)
        val out = ShortArray(bufferFrames * 2)

        while (running) {
            if (paused || audioTrack == null) {
                try {
                    Thread.sleep(30)
                } catch (_: InterruptedException) {
                    break
                }
                continue
            }

            java.util.Arrays.fill(mix, 0f)
            synchronized(lock) {
                if (playing) {
                    for (i in 0 until bufferFrames) {
                        if (framePos >= nextStepFrame) {
                            if (arrangementMode) {
                                triggerArrangementStep(playStep)
                                currentStep = playStep
                                currentColumn = arrangementColumn
                                playStep++
                                if (playStep >= STEPS) {
                                    playStep = 0
                                    arrangementColumn++
                                    if (arrangementColumn > lastArrangementColumn) {
                                        arrangementColumn = 0
                                    }
                                }
                            } else {
                                triggerStep(playStep)
                                currentStep = playStep
                                playStep = (playStep + 1) % STEPS
                            }
                            nextStepFrame += stepFrames
                        }
                        framePos += 1.0
                    }
                } else {
                    framePos += bufferFrames
                }
                mixVoices(mix, bufferFrames)
            }

            val master = project.masterVolume
            for (i in mix.indices) {
                val value = (mix[i] * master).coerceIn(-1f, 1f)
                out[i] = (value * 32767f).toInt().toShort()
            }
            try {
                audioTrack.write(out, 0, out.size)
            } catch (_: Throwable) {
                break
            }
            updateScope(mix)
        }

        try {
            audioTrack?.stop()
        } catch (_: Throwable) {
        }
        try {
            audioTrack?.release()
        } catch (_: Throwable) {
        }
        track = null
    }

    private fun mixVoices(out: FloatArray, frames: Int) {
        val iterator = voices.iterator()
        while (iterator.hasNext()) {
            val voice = iterator.next()
            if (!voice.mix(out, frames)) {
                iterator.remove()
            }
        }
    }

    private fun updateScope(mix: FloatArray) {
        val points = 192
        val data = FloatArray(points)
        val step = maxOf(1, (mix.size / 2) / points)
        for (i in 0 until points) {
            val index = (i * step) * 2
            data[i] = if (index < mix.size) mix[index] else 0f
        }
        scope = data
    }

    private class Voice(
        private val data: FloatArray,
        private val rate: Double,
        private val gain: Float,
        private var framesLeft: Long
    ) {
        private var position: Double = 0.0

        fun mix(out: FloatArray, frames: Int): Boolean {
            var i = 0
            while (i < frames && framesLeft > 0) {
                val index = position.toInt()
                if (index >= data.size - 1) return false
                val fraction = (position - index).toFloat()
                val sample = data[index] +
                        (data[index + 1] - data[index]) * fraction
                val value = sample * gain
                out[i * 2] += value
                out[i * 2 + 1] += value
                position += rate
                framesLeft--
                i++
            }
            return framesLeft > 0
        }
    }
}