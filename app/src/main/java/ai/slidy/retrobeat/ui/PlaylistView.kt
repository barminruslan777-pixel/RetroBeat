package ai.slidy.retrobeat.ui

import ai.slidy.retrobeat.model.Clip
import ai.slidy.retrobeat.model.Project
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max

/**
 * Плейлист: сетка 16 x 10. Пользователь выбирает паттерн слева и ставит
 * его клипы в любые свободные клетки; повторное нажатие убирает клип.
 */
class PlaylistView(context: Context) : View(context) {

    var project: Project? = null
    var onChanged: (() -> Unit)? = null
    var isPlayingProvider: () -> Boolean = { false }
    var currentColumnProvider: () -> Int = { -1 }

    private val columns = Project.GRID_COLUMNS
    private val rows = Project.GRID_ROWS
    private val cellWidth = Retro.dp(context, 52f)
    private val rowHeight = Retro.dp(context, 28f)

    private val whitePaint = Retro.fill(Color.rgb(250, 250, 250))
    private val evenRowPaint = Retro.fill(Color.rgb(238, 238, 238))
    private val oddRowPaint = Retro.fill(Color.rgb(226, 226, 226))
    private val linePaint = Retro.stroke(Color.rgb(128, 128, 128), Retro.dp(context, 0.8f))
    private val barLinePaint = Retro.stroke(Color.rgb(70, 70, 70), Retro.dp(context, 1.6f))
    private val borderPaint = Retro.stroke(Retro.BLACK, Retro.dp(context, 2f))
    private val clipBorder = Retro.stroke(Retro.BLACK, Retro.dp(context, 1f))
    private val selectedBorder = Retro.stroke(Retro.TITLE, Retro.dp(context, 2.5f))
    private val playheadPaint = Retro.fill(Retro.TITLE)
    private val labelPaint = TextPaint(
        Retro.text(context, 8f, Retro.BLACK, Paint.Align.CENTER)
    )

    private var offsetX = 0f
    private var offsetY = 0f
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f
    private var dragging = false
    private val slop = Retro.dp(context, 6f)

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val maxX = max(0f, columns * cellWidth - w)
        val maxY = max(0f, rows * rowHeight - h)
        offsetX = offsetX.coerceIn(0f, maxX)
        offsetY = offsetY.coerceIn(0f, maxY)

        canvas.drawColor(Color.WHITE)
        canvas.save()
        canvas.clipRect(0f, 0f, w, h)

        for (row in 0 until rows) {
            val y = row * rowHeight - offsetY
            if (y + rowHeight < 0f || y > h) continue
            canvas.drawRect(
                0f, y, w, y + rowHeight,
                if (row % 2 == 0) evenRowPaint else oddRowPaint
            )
        }

        val p = project
        if (p != null) {
            val clips = synchronized(p.clips) { p.clips.toList() }
            val selectedId = p.patterns.getOrNull(p.selectedPattern)?.id

            for (clip in clips) {
                val pattern = p.patternById(clip.patternId) ?: continue
                val x = clip.column * cellWidth - offsetX
                val y = clip.row * rowHeight - offsetY
                if (x + cellWidth < 0f || x > w || y + rowHeight < 0f || y > h) continue

                canvas.drawRect(
                    x + 1f, y + 1f,
                    x + cellWidth - 1f, y + rowHeight - 1f,
                    Retro.fill(clipColor(p, clip.patternId))
                )

                val name = TextUtils.ellipsize(
                    pattern.name,
                    labelPaint,
                    cellWidth - Retro.dp(context, 6f),
                    TextUtils.TruncateAt.END
                ).toString()
                val baseline = y + rowHeight / 2f -
                    (labelPaint.ascent() + labelPaint.descent()) / 2f
                canvas.drawText(name, x + cellWidth / 2f, baseline, labelPaint)

                canvas.drawRect(
                    x + 1f, y + 1f,
                    x + cellWidth - 1f, y + rowHeight - 1f,
                    if (pattern.id == selectedId) selectedBorder else clipBorder
                )
            }
        }

        for (col in 0..columns) {
            val x = col * cellWidth - offsetX
            if (x < 0f || x > w) continue
            canvas.drawLine(
                x, 0f, x, h,
                if (col % 4 == 0) barLinePaint else linePaint
            )
        }

        for (row in 0..rows) {
            val y = row * rowHeight - offsetY
            if (y < 0f || y > h) continue
            canvas.drawLine(0f, y, w, y, linePaint)
        }

        if (isPlayingProvider()) {
            val column = currentColumnProvider()
            if (column in 0 until columns) {
                val x = column * cellWidth - offsetX
                if (x >= 0f && x <= w) {
                    canvas.drawRect(x, 0f, x + Retro.dp(context, 3f), h, playheadPaint)
                }
            }
        }

        canvas.restore()
        canvas.drawRect(0.5f, 0.5f, w - 0.5f, h - 0.5f, borderPaint)
    }

    private fun clipColor(project: Project, patternId: Int): Int {
        val index = project.patterns.indexOfFirst { it.id == patternId }
        val colors = Retro.CLIP_COLORS
        if (index < 0) return Retro.BLOCK
        return colors[((index % colors.size) + colors.size) % colors.size]
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                downX = event.x
                downY = event.y
                lastX = event.x
                lastY = event.y
                dragging = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (!dragging &&
                    abs(event.x - downX) + abs(event.y - downY) > slop
                ) {
                    dragging = true
                }
                if (dragging) {
                    offsetX -= event.x - lastX
                    offsetY -= event.y - lastY
                    lastX = event.x
                    lastY = event.y
                    invalidate()
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (!dragging) {
                    performClick()
                    handleTap(event.x, event.y)
                }
                dragging = false
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun handleTap(x: Float, y: Float) {
        val p = project ?: return

        val column = ((x + offsetX) / cellWidth).toInt()
        val row = ((y + offsetY) / rowHeight).toInt()
        if (column !in 0 until columns || row !in 0 until rows) return

        synchronized(p.clips) {
            val existing = p.clips.indexOfFirst {
                it.column == column && it.row == row
            }
            if (existing >= 0) {
                p.clips.removeAt(existing)
            } else {
                val pattern = p.patterns.getOrNull(p.selectedPattern)
                if (pattern != null) {
                    p.clips.add(Clip(pattern.id, column, row))
                }
            }
        }

        onChanged?.invoke()
        invalidate()
    }
}
