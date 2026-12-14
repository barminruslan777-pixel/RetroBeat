package ai.slidy.retrobeat.ui

import ai.slidy.retrobeat.audio.AudioEngine
import ai.slidy.retrobeat.model.Pattern
import ai.slidy.retrobeat.model.Project
import android.content.Context
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.PopupWindow
import android.widget.ScrollView
import android.widget.TextView
import kotlin.math.min

/** Окно пианорола с плашкой выбора семпла сверху. */
class PianoRollScreen(
    context: Context,
    private val project: Project,
    private val engine: AudioEngine,
    private val pattern: Pattern,
    onPlay: () -> Unit,
    onClose: () -> Unit,
    private val onChanged: () -> Unit
) : LinearLayout(context) {

    val rollView = PianoRollView(context)
    private val sampleButton: TextView
    private var selectedSampleId: String?

    init {
        orientation = VERTICAL
        setBackgroundColor(Retro.BG)
        setPadding(
            Retro.dpInt(context, 5f),
            Retro.dpInt(context, 5f),
            Retro.dpInt(context, 5f),
            Retro.dpInt(context, 5f)
        )

        addView(
            Headers.window(context, "ПИАНОРОЛ", true, onPlay, onClose),
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Retro.dpInt(context, 42f)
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
                topMargin = Retro.dpInt(context, 3f)
            }
        )

        selectedSampleId = project.selectedSampleId
            ?: project.samples.firstOrNull()?.id

        sampleButton = TextView(context)
        sampleButton.typeface = Retro.typeface()
        sampleButton.setTextSize(11f)
        sampleButton.setTextColor(Retro.BLACK)
        sampleButton.gravity = Gravity.START or Gravity.CENTER_VERTICAL
        sampleButton.includeFontPadding = false
        sampleButton.setPadding(
            Retro.dpInt(context, 8f), 0,
            Retro.dpInt(context, 8f), 0
        )
        sampleButton.background = BevelDrawable(Color.WHITE, true, Retro.dp(context, 2f))
        sampleButton.setOnClickListener { showSampleMenu(sampleButton) }

        val bar = LinearLayout(context)
        bar.orientation = HORIZONTAL
        bar.gravity = Gravity.CENTER_VERTICAL
        bar.setPadding(0, Retro.dpInt(context, 4f), 0, Retro.dpInt(context, 2f))

        val keyboardSpacer = View(context)
        bar.addView(
            keyboardSpacer,
            LinearLayout.LayoutParams(Retro.dpInt(context, 64f), 1)
        )
        bar.addView(
            sampleButton,
            LinearLayout.LayoutParams(
                Retro.dpInt(context, 220f),
                Retro.dpInt(context, 30f)
            )
        )

        addView(
            bar,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Retro.dpInt(context, 38f)
            )
        )

        rollView.pattern = pattern
        rollView.selectedSampleId = selectedSampleId
        rollView.isPlayingProvider = { engine.isPlaying }
        rollView.currentStepProvider = { engine.currentStep }
        rollView.onChanged = { onChanged() }
        rollView.onPreview = { pitch ->
            val id = selectedSampleId
            if (id != null) engine.noteOn(id, pitch)
        }

        addView(
            rollView,
            LinearLayout.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, 0, 1f)
        )

        updateSampleLabel()
    }

    private fun updateSampleLabel() {
        val name = project.samples
            .firstOrNull { it.id == selectedSampleId }
            ?.name
            ?.uppercase()
            ?: "НЕТ СЕМПЛА"
        sampleButton.text = "$name  ▼"
    }

    private fun showSampleMenu(anchor: View) {
        val samples = project.samples
        if (samples.isEmpty()) {
            showRetroDialog(
                context,
                "В ПРОЕКТЕ НЕТ СЕМПЛОВ.\nДОБАВЬТЕ ИХ В ОКНЕ «СЭМПЛЫ»."
            )
            return
        }

        val list = LinearLayout(context)
        list.orientation = VERTICAL

        var popup: PopupWindow? = null

        samples.forEach { sample ->
            val row = TextView(context)
            row.text = sample.name.uppercase()
            row.typeface = Retro.typeface()
            row.setTextSize(11f)
            row.setTextColor(Retro.BLACK)
            row.includeFontPadding = false
            row.gravity = Gravity.START or Gravity.CENTER_VERTICAL
            row.setPadding(
                Retro.dpInt(context, 8f), 0,
                Retro.dpInt(context, 4f), 0
            )
            row.background = RowDrawable(
                if (sample.id == selectedSampleId) Color.rgb(205, 205, 205) else Color.WHITE
            )
            row.isClickable = true
            row.setOnClickListener {
                selectedSampleId = sample.id
                project.selectedSampleId = sample.id
                rollView.selectedSampleId = sample.id
                updateSampleLabel()
                onChanged()
                popup?.dismiss()
            }
            list.addView(
                row,
                LinearLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT,
                    Retro.dpInt(context, 36f)
                )
            )
        }

        val scroll = ScrollView(context)
        scroll.background = BevelDrawable(Retro.BG, false, Retro.dp(context, 2f))
        scroll.addView(
            list,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.WRAP_CONTENT
            )
        )

        val rowHeight = Retro.dpInt(context, 36f)
        val height = min(
            samples.size * rowHeight + Retro.dpInt(context, 4f),
            Retro.dpInt(context, 240f)
        )

        popup = PopupWindow(
            scroll,
            Retro.dpInt(context, 220f),
            height,
            true
        )
        popup.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
        popup.isOutsideTouchable = true
        popup.showAsDropDown(anchor, 0, 0)
    }
}
