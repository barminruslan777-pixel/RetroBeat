package ai.slidy.retrobeat.model

/** Загруженный звук. PCM хранится в AudioEngine, здесь — только описание. */
data class Sample(
    val id: String,
    var name: String,
    var file: String,
    var volume: Float = 0.8f
)

/** Нота внутри паттерна: шаг сетки, высота, длина и семпл. */
data class Note(
    var step: Int,
    var pitch: Int,
    var length: Int = 1,
    var sampleId: String
)

/** Паттерн — контейнер дорожек пианорола. */
class Pattern(
    val id: Int,
    var name: String
) {
    val notes = mutableListOf<Note>()
}

/** Размещённый в плейлисте клип паттерна. */
data class Clip(
    var patternId: Int,
    var column: Int,
    var row: Int
)

/**
 * Состояние проекта. Встроенных паттернов нет: пользователь создаёт их сам.
 * Встроен только один тестовый семпл.
 */
class Project {
    companion object {
        // Сетка плейлиста: 16 долей в ширину и 10 дорожек.
        const val GRID_COLUMNS = 16
        const val GRID_ROWS = 10
    }

    var bpm: Int = 120
    var masterVolume: Float = 0.8f
    var selectedPattern: Int = 0
    var selectedSampleId: String? = null

    val samples = mutableListOf<Sample>()
    val patterns = mutableListOf<Pattern>()
    val clips = mutableListOf<Clip>()

    fun currentPattern(): Pattern? = patterns.getOrNull(selectedPattern)

    fun newPattern(): Pattern {
        val nextId = (patterns.maxOfOrNull { it.id } ?: 0) + 1
        val pattern = Pattern(nextId, "ПАТЕРН ${patterns.size + 1}")
        patterns.add(pattern)
        selectedPattern = patterns.size - 1
        return pattern
    }

    fun patternById(id: Int): Pattern? = patterns.firstOrNull { it.id == id }
}
