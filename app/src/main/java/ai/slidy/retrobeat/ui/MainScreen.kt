package ai.slidy.retrobeat.ui

import ai.slidy.retrobeat.audio.AudioEngine
import ai.slidy.retrobeat.model.Project
import android.content.Context
import android.graphics.Color
import android.text.Editable
import android.text.InputFilter
import android.text.InputType
import android.text.TextWatcher
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView

/** Главное окно: BPM, переходы, паттерны, осциллограф и плейлист. */
class MainScreen(
    context: Context,
    private val project: Project,
    private val engine: AudioEngine,
    onPlay: () -> Unit,
    onOpenPianoRoll: () -> Unit,
    onOpenMixer: () -> Unit,
    onOpenSamples: () -> Unit,
    onAddPattern: () -> Unit,
    private val onSelectPattern: (Int) -> Unit,
    private val onPlaylistChanged: () -> Unit
) : LinearLayout(context) {

    val scopeView = ScopeView(context)
    val playlistView = PlaylistView(context)

    private val patternList = LinearLayout(context)
    private lateinit var bpmField: EditText

    init {
        orientation = VERTICAL
        setBackgroundColor(Retro.BG)
        setPadding(
            Retro.dpInt(context, 4f),
            Retro.dpInt(context, 4f),
            Retro.dpInt(context, 4f),
            Retro.dpInt(context, 4f)
        )

        addView(
            buildHeader(onPlay, onOpenPianoRoll, onOpenMixer, onOpenSamples),
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Retro.dpInt(context, 40f)
            )
        )

        val divider = View(context)
        divider.setBackgroundColor(Retro.BLACK)
        addView(
            divider,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Retro.dpInt(context, 2f)
            ).apply {
                topMargin = Retro.dpInt(context, 2f)
            }
        )

        val body = LinearLayout(context)
        body.orientation = HORIZONTAL
        addView(
            body,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = Retro.dpInt(context, 4f)
            }
        )

        body.addView(
            buildLeftPanel(onAddPattern, onSelectPattern),
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.27f).apply {
                rightMargin = Retro.dpInt(context, 4f)
            }
        )

        val playlistColumn = LinearLayout(context)
        playlistColumn.orientation = VERTICAL

        val playlistTitle = Retro.textView(context, "ПЛЕЙЛИСТ — КЛИК: ПОСТАВИТЬ / УБРАТЬ", 8f, Retro.WHITE)
        playlistTitle.setBackgroundColor(Retro.TITLE)
        playlistTitle.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        playlistTitle.setPadding(
            Retro.dpInt(context, 5f), 0, 0, 0
        )
        playlistColumn.addView(
            playlistTitle,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Retro.dpInt(context, 18f)
            )
        )

        playlistView.project = project
        playlistView.onChanged = onPlaylistChanged
        playlistView.isPlayingProvider = { engine.isArrangementPlaying }
        playlistView.currentColumnProvider = { engine.currentColumn }
        playlistColumn.addView(
            playlistView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            )
        )

        body.addView(
            playlistColumn,
            LinearLayout.LayoutParams(0, ViewGroup.LayoutParams.MATCH_PARENT, 0.73f)
        )

        bpmField = findViewWithTag<View>("bpm") as EditText
        bpmField.setText(project.bpm.toString())
        bpmField.addTextChangedListener(object : TextWatcher {
            override fun beforeTextChanged(s: CharSequence?, start: Int, count: Int, after: Int) {}
            override fun onTextChanged(s: CharSequence?, start: Int, before: Int, count: Int) {}
            override fun afterTextChanged(s: Editable?) {
                val value = s?.toString()?.toIntOrNull() ?: return
                if (value in 40..300) {
                    project.bpm = value
                    engine.setBpm(value)
                }
            }
        })

        refreshPatterns()
    }

    private fun buildHeader(
        onPlay: () -> Unit,
        onOpenPianoRoll: () -> Unit,
        onOpenMixer: () -> Unit,
        onOpenSamples: () -> Unit
    ): View {
        val header = LinearLayout(context)
        header.orientation = HORIZONTAL
        header.gravity = Gravity.CENTER_VERTICAL
        header.setBackgroundColor(Retro.TITLE)
        header.setPadding(
            Retro.dpInt(context, 4f), 0, Retro.dpInt(context, 3f), 0
        )

        val appTitle = Retro.textView(context, "RETROBEAT", 9f, Retro.WHITE)
        appTitle.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        header.addView(
            appTitle,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                rightMargin = Retro.dpInt(context, 6f)
            }
        )

        val play = GlyphButton(context, GlyphButton.Glyph.PLAY)
        play.setOnClickListener { onPlay() }
        header.addView(
            play,
            LinearLayout.LayoutParams(
                Retro.dpInt(context, 34f),
                Retro.dpInt(context, 34f)
            )
        )

        val bpmLabel = Retro.textView(context, "BPM", 9f, Retro.WHITE)
        header.addView(
            bpmLabel,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            ).apply {
                leftMargin = Retro.dpInt(context, 6f)
                rightMargin = Retro.dpInt(context, 3f)
            }
        )

        val field = EditText(context)
        field.tag = "bpm"
        field.setTextColor(Retro.BLACK)
        field.typeface = Retro.typeface()
        field.setTextSize(13f)
        field.gravity = Gravity.CENTER
        field.background = BevelDrawable(Color.WHITE, true, Retro.dp(context, 2f))
        field.inputType = InputType.TYPE_CLASS_NUMBER
        field.isSingleLine = true
        field.imeOptions = EditorInfo.IME_ACTION_DONE
        field.includeFontPadding = false
        field.setPadding(0, 0, 0, 0)
        field.filters = arrayOf<InputFilter>(InputFilter.LengthFilter(3))
        header.addView(
            field,
            LinearLayout.LayoutParams(
                Retro.dpInt(context, 48f),
                Retro.dpInt(context, 30f)
            ).apply {
                rightMargin = Retro.dpInt(context, 4f)
            }
        )

        val spacer = View(context)
        header.addView(
            spacer,
            LinearLayout.LayoutParams(0, 1, 1f)
        )

        val piano = Retro.button(context, "ПИАНОРОЛ", 8.2f) { onOpenPianoRoll() }
        header.addView(
            piano,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Retro.dpInt(context, 30f)
            ).apply {
                rightMargin = Retro.dpInt(context, 2f)
            }
        )

        val mixer = Retro.button(context, "МИКШЕР", 8.2f) { onOpenMixer() }
        header.addView(
            mixer,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Retro.dpInt(context, 30f)
            ).apply {
                rightMargin = Retro.dpInt(context, 2f)
            }
        )

        val samples = Retro.button(context, "СЭМПЛЫ", 8.2f) { onOpenSamples() }
        header.addView(
            samples,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT,
                Retro.dpInt(context, 30f)
            )
        )

        return header
    }

    private fun buildLeftPanel(
        onAddPattern: () -> Unit,
        onSelectPattern: (Int) -> Unit
    ): View {
        val left = LinearLayout(context)
        left.orientation = VERTICAL

        val title = Retro.textView(context, "ПАТЕРНЫ", 9f, Retro.WHITE)
        title.setBackgroundColor(Retro.TITLE)
        title.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        title.setPadding(
            Retro.dpInt(context, 5f), 0, 0, 0
        )
        left.addView(
            title,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Retro.dpInt(context, 18f)
            )
        )

        val scroll = ScrollView(context)
        scroll.background = BevelDrawable(Color.WHITE, true, Retro.dp(context, 2f))
        scroll.isFillViewport = true
        scroll.isVerticalScrollBarEnabled = false

        patternList.orientation = VERTICAL
        scroll.addView(
            patternList,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        left.addView(
            scroll,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f).apply {
                topMargin = Retro.dpInt(context, 2f)
            }
        )

        val plus = GlyphButton(context, GlyphButton.Glyph.PLUS)
        plus.setOnClickListener { onAddPattern() }
        left.addView(
            plus,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Retro.dpInt(context, 32f)
            ).apply {
                topMargin = Retro.dpInt(context, 3f)
            }
        )

        val scopeLabel = Retro.textView(context, "ВОЛНЫ ОСЦИЛЛОГРАФА", 7.5f, Retro.WHITE)
        scopeLabel.setBackgroundColor(Retro.TITLE)
        scopeLabel.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        scopeLabel.setPadding(
            Retro.dpInt(context, 5f), 0, 0, 0
        )
        left.addView(
            scopeLabel,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Retro.dpInt(context, 17f)
            ).apply {
                topMargin = Retro.dpInt(context, 5f)
            }
        )

        left.addView(
            scopeView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Retro.dpInt(context, 74f)
            )
        )

        return left
    }

    private fun refreshPatterns() {
        patternList.removeAllViews()

        if (project.patterns.isEmpty()) {
            val hint = Retro.textView(context, "ПУСТО", 9f, Retro.MID)
            patternList.addView(
                hint,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Retro.dpInt(context, 34f)
                )
            )
            return
        }

        project.patterns.forEachIndexed { index, pattern ->
            val selected = index == project.selectedPattern
            val row = TextView(context)
            row.text = pattern.name
            row.typeface = Retro.typeface()
            row.setTextSize(10.5f)
            row.setTextColor(if (selected) Color.WHITE else Retro.BLACK)
            row.gravity = Gravity.START or Gravity.CENTER_VERTICAL
            row.includeFontPadding = false
            row.setPadding(
                Retro.dpInt(context, 5f), 0,
                Retro.dpInt(context, 3f), 0
            )
            row.background = RowDrawable(if (selected) Retro.TITLE else Color.WHITE)
            row.isClickable = true
            row.setOnClickListener { onSelectPattern(index) }
            patternList.addView(
                row,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Retro.dpInt(context, 38f)
                )
            )
        }
    }
}
