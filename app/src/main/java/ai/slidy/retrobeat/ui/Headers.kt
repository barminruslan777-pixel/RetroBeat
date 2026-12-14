package ai.slidy.retrobeat.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.PixelFormat
import android.graphics.drawable.Drawable
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout

/** Заголовок окна: play слева, название по центру, крестик справа. */
object Headers {

    fun window(
        context: Context,
        title: String,
        withPlay: Boolean,
        onPlay: () -> Unit,
        onClose: () -> Unit
    ): View {
        val header = FrameLayout(context)
        header.setBackgroundColor(Retro.TITLE)

        if (withPlay) {
            val play = GlyphButton(context, GlyphButton.Glyph.PLAY)
            play.setOnClickListener { onPlay() }
            header.addView(
                play,
                FrameLayout.LayoutParams(
                    Retro.dpInt(context, 42f),
                    Retro.dpInt(context, 42f)
                ).apply {
                    gravity = Gravity.START or Gravity.CENTER_VERTICAL
                    leftMargin = Retro.dpInt(context, 6f)
                }
            )
        }

        val titleView = Retro.textView(context, title, 20f, Retro.WHITE)
        header.addView(
            titleView,
            FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT
            ).apply {
                leftMargin = Retro.dpInt(context, 54f)
                rightMargin = Retro.dpInt(context, 54f)
            }
        )

        val close = GlyphButton(context, GlyphButton.Glyph.CLOSE)
        close.setOnClickListener { onClose() }
        header.addView(
            close,
            FrameLayout.LayoutParams(
                Retro.dpInt(context, 42f),
                Retro.dpInt(context, 42f)
            ).apply {
                gravity = Gravity.END or Gravity.CENTER_VERTICAL
                rightMargin = Retro.dpInt(context, 6f)
            }
        )

        return header
    }
}

/** Белая строка списка с чёрной линией снизу (или инвертированная выбранная). */
class RowDrawable(private val fillColor: Int) : Drawable() {

    private val paint = Paint()

    override fun draw(canvas: Canvas) {
        val b = bounds
        paint.isAntiAlias = false
        paint.style = Paint.Style.FILL
        paint.color = fillColor
        canvas.drawRect(
            b.left.toFloat(), b.top.toFloat(),
            b.right.toFloat(), b.bottom.toFloat(), paint
        )

        paint.color = Color.BLACK
        canvas.drawRect(
            b.left.toFloat(), b.bottom - 1f,
            b.right.toFloat(), b.bottom.toFloat(), paint
        )
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}

    override fun getOpacity(): Int = PixelFormat.OPAQUE
}
