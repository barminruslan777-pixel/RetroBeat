package ai.slidy.retrobeat.storage

import ai.slidy.retrobeat.audio.AudioDecoder
import ai.slidy.retrobeat.audio.DemoSample
import ai.slidy.retrobeat.audio.WavIO
import ai.slidy.retrobeat.model.Clip
import ai.slidy.retrobeat.model.Note
import ai.slidy.retrobeat.model.Pattern
import ai.slidy.retrobeat.model.Project
import ai.slidy.retrobeat.model.Sample
import android.content.Context
import android.net.Uri
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.UUID

/**
 * Сохраняет проект в filesDir/retrobeat/project.json,
 * а звуки — в filesDir/retrobeat/samples.
 */
class ProjectStore(private val context: Context) {

    val root: File = File(context.filesDir, "retrobeat")
    val samplesDir: File = File(root, "samples")
    private val projectFile = File(root, "project.json")

    init {
        root.mkdirs()
        samplesDir.mkdirs()
    }

    fun load(): Project {
        var project: Project? = null
        if (projectFile.exists()) {
            project = runCatching {
                read(JSONObject(projectFile.readText()))
            }.getOrNull()
        }

        val result = project ?: Project()

        if (result.samples.isEmpty()) {
            addDemoSample(result)
        }
        if (result.selectedSampleId == null ||
            result.samples.none { it.id == result.selectedSampleId }
        ) {
            result.selectedSampleId = result.samples.firstOrNull()?.id
        }
        if (result.selectedPattern !in result.patterns.indices) {
            result.selectedPattern = 0
        }

        return result
    }

    fun save(project: Project) {
        runCatching {
            projectFile.writeText(write(project).toString())
        }
    }

    /**
     * Копирует выбранный файл в папку проекта и сразу декодирует его.
     * Возвращает описание семпла и готовые PCM-данные.
     */
    fun importAudio(uri: Uri, displayName: String): Pair<Sample, FloatArray>? {
        val extension = displayName
            .substringAfterLast('.', "wav")
            .lowercase()
            .filter { it.isLetterOrDigit() }
            .ifEmpty { "wav" }

        val fileName = "sample_${System.currentTimeMillis()}.$extension"
        val destination = File(samplesDir, fileName)

        try {
            val input = context.contentResolver.openInputStream(uri) ?: return null
            input.use { source ->
                destination.outputStream().use { target ->
                    source.copyTo(target)
                }
            }
        } catch (_: Throwable) {
            destination.delete()
            return null
        }

        val pcm = AudioDecoder.decodeFile(destination.absolutePath)
        if (pcm == null || pcm.isEmpty()) {
            destination.delete()
            return null
        }

        val baseName = displayName
            .substringBeforeLast('.')
            .ifBlank { "СЭМПЛ" }
            .uppercase()

        val sample = Sample(
            id = UUID.randomUUID().toString(),
            name = baseName,
            file = fileName,
            volume = 0.8f
        )
        return sample to pcm
    }

    // ------------------------------------------------------------- Demo sample

    private fun addDemoSample(project: Project) {
        val file = File(samplesDir, "demo_sample.wav")
        if (!file.exists()) {
            WavIO.write(file, DemoSample.generate(), AudioDecoder.TARGET_RATE)
        }
        project.samples.add(
            Sample(
                id = "demo-sample-1",
                name = "СЭМПЛ 1",
                file = file.name,
                volume = 0.8f
            )
        )
    }

    // ------------------------------------------------------------------- JSON

    private fun write(project: Project): JSONObject {
        val json = JSONObject()
        json.put("bpm", project.bpm)
        json.put("master", project.masterVolume.toDouble())
        json.put("selectedPattern", project.selectedPattern)
        json.put("selectedSample", project.selectedSampleId ?: "")

        val samples = JSONArray()
        for (sample in project.samples) {
            val item = JSONObject()
            item.put("id", sample.id)
            item.put("name", sample.name)
            item.put("file", sample.file)
            item.put("volume", sample.volume.toDouble())
            samples.put(item)
        }
        json.put("samples", samples)

        val patterns = JSONArray()
        for (pattern in project.patterns) {
            val item = JSONObject()
            item.put("id", pattern.id)
            item.put("name", pattern.name)

            val notes = JSONArray()
            synchronized(pattern.notes) {
                for (note in pattern.notes) {
                    val n = JSONObject()
                    n.put("step", note.step)
                    n.put("pitch", note.pitch)
                    n.put("length", note.length)
                    n.put("sample", note.sampleId)
                    notes.put(n)
                }
            }
            item.put("notes", notes)
            patterns.put(item)
        }
        json.put("patterns", patterns)

        val clips = JSONArray()
        synchronized(project.clips) {
            for (clip in project.clips) {
                val item = JSONObject()
                item.put("pattern", clip.patternId)
                item.put("column", clip.column)
                item.put("row", clip.row)
                clips.put(item)
            }
        }
        json.put("clips", clips)

        return json
    }

    private fun read(json: JSONObject): Project {
        val project = Project()
        project.bpm = json.optInt("bpm", 120).coerceIn(40, 300)
        project.masterVolume = json.optDouble("master", 0.8).toFloat().coerceIn(0f, 1f)
        project.selectedPattern = json.optInt("selectedPattern", 0)
        val storedSample = json.optString("selectedSample", "")
        project.selectedSampleId = if (storedSample.isBlank()) null else storedSample

        val samples = json.optJSONArray("samples") ?: JSONArray()
        for (i in 0 until samples.length()) {
            val item = samples.optJSONObject(i) ?: continue
            val id = item.optString("id").ifBlank { UUID.randomUUID().toString() }
            val name = item.optString("name", "СЭМПЛ")
            val file = item.optString("file")
            if (file.isBlank()) continue

            project.samples.add(
                Sample(
                    id = id,
                    name = name,
                    file = file,
                    volume = item.optDouble("volume", 0.8).toFloat().coerceIn(0f, 1f)
                )
            )
        }

        val patterns = json.optJSONArray("patterns") ?: JSONArray()
        for (i in 0 until patterns.length()) {
            val item = patterns.optJSONObject(i) ?: continue
            val pattern = Pattern(
                id = item.optInt("id", i + 1),
                name = item.optString("name", "ПАТЕРН ${i + 1}")
            )

            val notes = item.optJSONArray("notes") ?: JSONArray()
            for (j in 0 until notes.length()) {
                val n = notes.optJSONObject(j) ?: continue
                val sampleId = n.optString("sample")
                if (sampleId.isBlank()) continue
                pattern.notes.add(
                    Note(
                        step = n.optInt("step", 0).coerceIn(0, 15),
                        pitch = n.optInt("pitch", 60).coerceIn(0, 127),
                        length = n.optInt("length", 1).coerceIn(1, 16),
                        sampleId = sampleId
                    )
                )
            }
            project.patterns.add(pattern)
        }

        val clips = json.optJSONArray("clips") ?: JSONArray()
        for (i in 0 until clips.length()) {
            val item = clips.optJSONObject(i) ?: continue
            val patternId = item.optInt("pattern", -1)
            if (project.patternById(patternId) == null) continue
            val column = item.optInt("column", 0).coerceIn(0, Project.GRID_COLUMNS - 1)
            val row = item.optInt("row", 0).coerceIn(0, Project.GRID_ROWS - 1)
            if (project.clips.any { it.column == column && it.row == row }) continue
            project.clips.add(Clip(patternId, column, row))
        }

        return project
    }
}
