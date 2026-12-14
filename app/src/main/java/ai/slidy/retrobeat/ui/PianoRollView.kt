package ai.slidy.retrobeat.ui

import ai.slidy.retrobeat.model.Note
import ai.slidy.retrobeat.model.Pattern
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/**
 * Пианорол: клавиатура слева, сетка 16 шагов, ноты, бегунок и
 * самодельные полосы прокрутки в стиле 90-х.
 */
class PianoRollView(context: Context) : View(context) {

    var pattern: Pattern? = null
    var selectedSampleId: String? = null
    var onChanged: (() -> Unit)? = null
    var onPreview: ((Int) -> Unit)? = null
    var isPlayingProvider: () -> Boolean = { false }
    var currentStepProvider: () -> Int = { 0 }

    private val keyWidth = Retro.dp(context, 64f)
    private val barSize = Retro.dp(context, 18f)
    private val rowHeight = Retro.dp(context, 25f)
    private val cellWidth = Retro.dp(context, 32f)

    private val steps = 16
    private val lowPitch = 36      // C2
    private val highPitch = 83     // B5

    private val whitePaint = Retro.fill(Color.WHITE)
    private val sharpPaint = Retro.fill(Retro.ROW_SHARP)
    private val blackPaint = Retro.fill(Retro.BLACK)
    private val notePaint = Retro.fill(Retro.BLACK)
    private val linePaint = Retro.stroke(Retro.BLACK, Retro.dp(context, 0.8f))
    private val barPaint = Retro.stroke(Retro.BLACK, Retro.dp(context, 1.8f))
    private val borderPaint = Retro.stroke(Retro.BLACK, Retro.dp(context, 2f))
    private val playheadPaint = Retro.fill(Retro.BLACK)

    private val keyBlackText = Retro.text(context, 8f, Color.WHITE)
    private val keyWhiteText = Retro.text(context, 8f, Retro.BLACK)

    private var offsetX = 0f
    private var offsetY = 0f
    private var downX = 0f
    private var downY = 0f
    private var lastX = 0f
    private var lastY = 0f

    private var mode = MODE_NONE
    private val slop = Retro.dp(context, 6f)
    private var initialized = false

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        if (!initialized) {
            initialized = true
            offsetY = (highPitch - 67) * rowHeight
        }
    }

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= keyWidth + barSize || h <= barSize) return

        val gridLeft = keyWidth
        val gridRight = w - barSize
        val gridBottom = h - barSize
        val gridWidth = gridRight - gridLeft
        val gridHeight = gridBottom
        val rows = highPitch - lowPitch + 1

        clampOffsets(gridWidth, gridHeight)

        canvas.drawColor(Retro.BG)
        canvas.save()
        canvas.clipRect(gridLeft, 0f, gridRight, gridBottom)
        canvas.drawRect(gridLeft, 0f, gridRight, gridBottom, whitePaint)

        val firstRow = max(0, (offsetY / rowHeight).toInt())
        val lastRow = min(rows - 1, ((offsetY + gridHeight) / rowHeight).toInt())

        for (row in firstRow..lastRow) {
            val pitch = highPitch - row
            if (isSharp(pitch)) {
                val y = row * rowHeight - offsetY
                canvas.drawRect(gridLeft, y, gridRight, y + rowHeight, sharpPaint)
            }
        }

        var row = firstRow
        while (row <= lastRow + 1) {
            val y = row * rowHeight - offsetY
            if (y >= 0f && y <= gridBottom) {
                canvas.drawLine(gridLeft, y, gridRight, y, linePaint)
            }
            row++
        }

        for (step in 0..steps) {
            val x = gridLeft + step * cellWidth - offsetX
            if (x < gridLeft - 1f || x > gridRight + 1f) continue
            canvas.drawLine(
                x, 0f, x, gridBottom,
                if (step % 4 == 0) barPaint else linePaint
            )
        }

        pattern?.let { pat ->
            val notes = synchronized(pat.notes) { pat.notes.toList() }
            for (note in notes) {
                if (note.pitch < lowPitch || note.pitch > highPitch) continue

                val noteRow = highPitch - note.pitch
                val top = noteRow * rowHeight - offsetY + 1.5f
                val left = gridLeft + note.step * cellWidth - offsetX + 1f
                val right = left + note.length.coerceAtLeast(1) * cellWidth - 2f
                val bottom = top + rowHeight - 3f

                if (right < gridLeft || left > gridRight || bottom < 0f || top > gridBottom) continue
                canvas.drawRect(left, top, right, bottom, notePaint)
            }
        }

        if (isPlayingProvider()) {
            val step = currentStepProvider().coerceIn(0, steps - 1)
            val x = gridLeft + step * cellWidth - offsetX
            if (x in gridLeft..gridRight) {
                canvas.drawRect(x, 0f, x + Retro.dp(context, 2f), gridBottom, playheadPaint)
            }
        }

        canvas.restore()

        drawKeyboard(canvas, gridBottom, firstRow, lastRow, rows)

        canvas.drawLine(gridLeft, 0f, gridRight, 0f, borderPaint)
        canvas.drawLine(gridLeft, gridBottom, gridRight, gridBottom, borderPaint)
        canvas.drawLine(gridRight, 0f, gridRight, gridBottom, borderPaint)

        drawHorizontalBar(canvas, gridLeft, h - barSize, gridRight, h, gridWidth)
        drawVerticalBar(canvas, w - barSize, 0f, w, gridBottom, gridHeight)
        canvas.drawRect(w - barSize, h - barSize, w, h, Retro.fill(Retro.BG))
    }

    private fun drawKeyboard(
        canvas: Canvas,
        gridBottom: Float,
        firstRow: Int,
        lastRow: Int,
        rows: Int
    ) {
        canvas.save()
        canvas.clipRect(0f, 0f, keyWidth, gridBottom)
        canvas.drawRect(0f, 0f, keyWidth, gridBottom, whitePaint)

        for (row in firstRow..min(lastRow + 1, rows - 1)) {
            val pitch = highPitch - row
            val y = row * rowHeight - offsetY
            val sharp = isSharp(pitch)

            if (sharp) {
                canvas.drawRect(0f, y, keyWidth, y + rowHeight, blackPaint)
            } else {
                canvas.drawRect(0f, y, keyWidth, y + rowHeight, whitePaint)
            }

            val labelPaint = if (sharp) keyBlackText else keyWhiteText
            val baseline = y + rowHeight / 2f - (labelPaint.ascent() + labelPaint.descent()) / 2f
            canvas.drawText(noteName(pitch), Retro.dp(context, 5f), baseline, labelPaint)
            canvas.drawLine(0f, y, keyWidth, y, linePaint)
        }

        canvas.restore()
        canvas.drawRect(0f, 0f, keyWidth, gridBottom, borderPaint)
    }

    private fun drawHorizontalBar(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        viewportWidth: Float
    ) {
        val size = bottom - top
        canvas.drawRect(left, top, right, bottom, Retro.fill(Retro.BG))

        Retro.drawBevel(canvas, left, top, left + size, bottom)
        Retro.drawArrow(canvas, left + size / 2f, (top + bottom) / 2f, size * 0.26f, 0)

        Retro.drawBevel(canvas, right - size, top, right, bottom)
        Retro.drawArrow(canvas, right - size / 2f, (top + bottom) / 2f, size * 0.26f, 1)

        val trackLeft = left + size
        val trackRight = right - size
        if (trackRight <= trackLeft) return

        canvas.drawRect(trackLeft, top, trackRight, bottom, whitePaint)
        canvas.drawRect(trackLeft, top, trackRight, bottom, linePaint)

        val total = steps * cellWidth
        val maxOffset = max(0f, total - viewportWidth)
        val thumbWidth = if (maxOffset <= 0f) {
            trackRight - trackLeft
        } else {
            max(size, (viewportWidth / total) * (trackRight - trackLeft))
        }
        val travel = (trackRight - trackLeft - thumbWidth).coerceAtLeast(0f)
        val thumbLeft = trackLeft + if (maxOffset <= 0f) 0f else (offsetX / maxOffset) * travel

        Retro.drawBevel(
            canvas,
            thumbLeft + 1f, top + 2f,
            thumbLeft + thumbWidth - 1f, bottom - 2f,
            false, Retro.BG, 2f
        )
    }

    private fun drawVerticalBar(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        viewportHeight: Float
    ) {
        val size = right - left
        canvas.drawRect(left, top, right, bottom, Retro.fill(Retro.BG))

        Retro.drawBevel(canvas, left, top, right, top + size)
        Retro.drawArrow(canvas, (left + right) / 2f, top + size / 2f, size * 0.26f, 2)

        Retro.drawBevel(canvas, left, bottom - size, right, bottom)
        Retro.drawArrow(canvas, (left + right) / 2f, bottom - size / 2f, size * 0.26f, 3)

        val trackTop = top + size
        val trackBottom = bottom - size
        if (trackBottom <= trackTop) return

        canvas.drawRect(left, trackTop, right, trackBottom, whitePaint)
        canvas.drawRect(left, trackTop, right, trackBottom, linePaint)

        val total = (highPitch - lowPitch + 1) * rowHeight
        val maxOffset = max(0f, total - viewportHeight)
        val thumbHeight = if (maxOffset <= 0f) {
            trackBottom - trackTop
        } else {
            max(size, (viewportHeight / total) * (trackBottom - trackTop))
        }
        val travel = (trackBottom - trackTop - thumbHeight).coerceAtLeast(0f)
        val thumbTop = trackTop + if (maxOffset <= 0f) 0f else (offsetY / maxOffset) * travel

        Retro.drawBevel(
            canvas,
            left + 2f, thumbTop + 1f,
            right - 2f, thumbTop + thumbHeight - 1f,
            false, Retro.BG, 2f
        )
    }

    private fun clampOffsets(gridWidth: Float, gridHeight: Float) {
        val maxX = max(0f, steps * cellWidth - gridWidth)
        val maxY = max(0f, (highPitch - lowPitch + 1) * rowHeight - gridHeight)
        offsetX = offsetX.coerceIn(0f, maxX)
        offsetY = offsetY.coerceIn(0f, maxY)
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val w = width.toFloat()
        val h = height.toFloat()
        val gridBottom = h - barSize
        val barTop = h - barSize

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (event.y >= barTop && event.x >= keyWidth) {
                    val barLeft = keyWidth
                    val barRight = w - barSize
                    when {
                        event.x < barLeft + barSize -> {
                            offsetX -= cellWidth
                            invalidate()
                        }
                        event.x > barRight - barSize -> {
                            offsetX += cellWidth
                            invalidate()
                        }
                        else -> {
                            mode = MODE_HBAR
                            scrollFromHorizontal(event.x)
                        }
                    }
                    return true
                }

                if (event.x >= w - barSize && event.y < gridBottom) {
                    when {
                        event.y < barSize -> {
                            offsetY -= rowHeight
                            invalidate()
                        }
                        event.y > gridBottom - barSize -> {
                            offsetY += rowHeight
                            invalidate()
                        }
                        else -> {
                            mode = MODE_VBAR
                            scrollFromVertical(event.y)
                        }
                    }
                    return true
                }

                downX = event.x
                downY = event.y
                lastX = event.x
                lastY = event.y
                mode = MODE_PENDING
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                when (mode) {
                    MODE_HBAR -> scrollFromHorizontal(event.x)
                    MODE_VBAR -> scrollFromVertical(event.y)
                    MODE_PENDING -> {
                        if (abs(event.x - downX) + abs(event.y - downY) > slop) {
                            mode = MODE_DRAG
                        }
                    }
                    MODE_DRAG -> {
                        offsetX -= event.x - lastX
                        offsetY -= event.y - lastY
                        invalidate()
                    }
                }
                lastX = event.x
                lastY = event.y
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (mode == MODE_PENDING) {
                    performClick()
                    handleTap(event.x, event.y)
                }
                mode = MODE_NONE
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                mode = MODE_NONE
                return true
            }
        }
        return true
    }

    override fun performClick(): Boolean {
        super.performClick()
        return true
    }

    private fun scrollFromHorizontal(x: Float) {
        val w = width.toFloat()
        val gridWidth = w - keyWidth - barSize
        val trackLeft = keyWidth + barSize
        val trackRight = w - barSize - barSize
        if (trackRight <= trackLeft) return

        val total = steps * cellWidth
        val maxOffset = max(0f, total - gridWidth)
        val thumbWidth = if (maxOffset <= 0f) {
            trackRight - trackLeft
        } else {
            max(barSize, (gridWidth / total) * (trackRight - trackLeft))
        }
        val travel = (trackRight - trackLeft - thumbWidth).coerceAtLeast(1f)
        val position = (x - trackLeft - thumbWidth / 2f).coerceIn(0f, travel)
        offsetX = (position / travel) * maxOffset
        invalidate()
    }

    private fun scrollFromVertical(y: Float) {
        val h = height.toFloat()
        val gridHeight = h - barSize
        val trackTop = barSize
        val trackBottom = h - barSize - barSize
        if (trackBottom <= trackTop) return

        val total = (highPitch - lowPitch + 1) * rowHeight
        val maxOffset = max(0f, total - gridHeight)
        val thumbHeight = if (maxOffset <= 0f) {
            trackBottom - trackTop
        } else {
            max(barSize, (gridHeight / total) * (trackBottom - trackTop))
        }
        val travel = (trackBottom - trackTop - thumbHeight).coerceAtLeast(1f)
        val position = (y - trackTop - thumbHeight / 2f).coerceIn(0f, travel)
        offsetY = (position / travel) * maxOffset
        invalidate()
    }

    private fun handleTap(x: Float, y: Float) {
        if (y < 0f) return

        val row = ((y + offsetY) / rowHeight).toInt()
        val pitch = highPitch - row
        if (pitch < lowPitch || pitch > highPitch) return

        if (x < keyWidth) {
            onPreview?.invoke(pitch)
            return
        }

        val step = ((x - keyWidth + offsetX) / cellWidth).toInt()
        if (step < 0 || step >= steps) return

        val pat = pattern ?: return
        synchronized(pat.notes) {
            val existing = pat.notes.indexOfFirst { it.pitch == pitch && it.step == step }
            if (existing >= 0) {
                pat.notes.removeAt(existing)
            } else {
                val sampleId = selectedSampleId ?: return
                pat.notes.add(Note(step, pitch, 1, sampleId))
            }
        }
        onChanged?.invoke()
        invalidate()
    }

    private fun isSharp(pitch: Int): Boolean {
        return when (pitch % 12) {
            1, 3, 6, 8, 10 -> true
            else -> false
        }
    }

    private fun noteName(pitch: Int): String {
        val names = arrayOf("C", "C#", "D", "D#", "E", "F", "F#", "G", "G#", "A", "A#", "B")
        return names[pitch % 12]
    }

    companion object {
        private const val MODE_NONE = 0
        private const val MODE_PENDING = 1
        private const val MODE_DRAG = 2
        private const val MODE_HBAR = 3
        private const val MODE_VBAR = 4
    }
}
