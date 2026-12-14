package ai.slidy.retrobeat.ui

import ai.slidy.retrobeat.model.Project
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout

/** Окно «СЭМПЛЫ»: список звуков и большая кнопка добавления. */
class SamplesScreen(
    context: Context,
    project: Project,
    onClose: () -> Unit,
    onAdd: () -> Unit
) : LinearLayout(context) {

    private val listView = SampleListView(context)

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
            Headers.window(context, "СЭМПЛЫ", false, {}, onClose),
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

        listView.samples = project.samples
        addView(
            listView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = Retro.dpInt(context, 4f)
            }
        )

        val plus = GlyphButton(context, GlyphButton.Glyph.PLUS)
        plus.setOnClickListener { onAdd() }
        addView(
            plus,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                Retro.dpInt(context, 54f)
            ).apply {
                topMargin = Retro.dpInt(context, 5f)
            }
        )
    }
}
