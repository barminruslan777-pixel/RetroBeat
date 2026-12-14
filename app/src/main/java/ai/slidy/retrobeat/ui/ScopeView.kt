package ai.slidy.retrobeat.ui

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.view.View

/** Осциллограф в левой панели главного окна. */
class ScopeView(context: Context) : View(context) {

    var data: FloatArray = FloatArray(0)

    private val backgroundPaint = Retro.fill(Retro.SCOPE_BG)
    private val middlePaint = Retro.stroke(Retro.SCOPE_GRID, 1f)
    private val borderPaint = Retro.stroke(Retro.BLACK, Retro.dp(context, 2f))
    private val wavePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Retro.SCOPE_WAVE
        style = Paint.Style.STROKE
        strokeWidth = Retro.dp(context, 1.6f)
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        canvas.drawRect(0f, 0f, w, h, backgroundPaint)

        var gridX = w / 8f
        while (gridX < w) {
            canvas.drawLine(gridX, 0f, gridX, h, middlePaint)
            gridX += w / 8f
        }
        var gridY = h / 4f
        while (gridY < h) {
            canvas.drawLine(0f, gridY, w, gridY, middlePaint)
            gridY += h / 4f
        }

        val values = data
        val path = Path()

        if (values.size > 1) {
            val pad = Retro.dp(context, 4f)
            val usableWidth = w - pad * 2f
            val amplitude = h / 2f - pad

            for (i in values.indices) {
                val x = pad + usableWidth * i / (values.size - 1).toFloat()
                val y = h / 2f - values[i].coerceIn(-1f, 1f) * amplitude
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
        } else {
            path.moveTo(0f, h / 2f)
            path.lineTo(w, h / 2f)
        }

        canvas.drawPath(path, wavePaint)
        canvas.drawRect(0.5f, 0.5f, w - 0.5f, h - 0.5f, borderPaint)
    }
}
