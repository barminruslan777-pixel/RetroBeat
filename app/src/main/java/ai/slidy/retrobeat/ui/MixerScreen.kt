package ai.slidy.retrobeat.ui

import ai.slidy.retrobeat.model.Project
import android.content.Context
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout

/** Окно микшера: мастер и автоматические каналы семплов. */
class MixerScreen(
    context: Context,
    project: Project,
    onPlay: () -> Unit,
    onClose: () -> Unit,
    onVolumeCommit: () -> Unit
) : LinearLayout(context) {

    private val mixerView = MixerView(context)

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
            Headers.window(context, "МИКШЕР", true, onPlay, onClose),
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

        mixerView.project = project
        mixerView.onVolumeChanged = { _, _, commit ->
            if (commit) onVolumeCommit()
        }

        addView(
            mixerView,
            LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                0,
                1f
            ).apply {
                topMargin = Retro.dpInt(context, 4f)
            }
        )
    }
}
