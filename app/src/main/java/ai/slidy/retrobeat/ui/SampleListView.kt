package ai.slidy.retrobeat.ui

import ai.slidy.retrobeat.model.Sample
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.max

/** Список семплов окна «СЭМПЛЫ» с самодельной полосой прокрутки. */
class SampleListView(context: Context) : View(context) {

    var samples: List<Sample> = emptyList()

    private val rowHeight = Retro.dp(context, 54f)
    private val barSize = Retro.dp(context, 18f)

    private val whitePaint = Retro.fill(Retro.WHITE)
    private val linePaint = Retro.stroke(Retro.BLACK, Retro.dp(context, 1f))
    private val borderPaint = Retro.stroke(Retro.BLACK, Retro.dp(context, 2f))
    private val textPaint = TextPaint(
        Retro.text(context, 15f, Retro.BLACK)
    )
    private val hintPaint = Retro.text(context, 11f, Retro.MID, Paint.Align.CENTER)

    private var offsetY = 0f
    private var downY = 0f
    private var lastY = 0f
    private var dragging = false
    private var barDragging = false
    private val slop = Retro.dp(context, 6f)

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val listWidth = w - barSize
        val viewport = h
        val contentHeight = samples.size * rowHeight
        val maxOffset = max(0f, contentHeight - viewport)
        offsetY = offsetY.coerceIn(0f, maxOffset)

        canvas.drawColor(Retro.BG)
        canvas.save()
        canvas.clipRect(0f, 0f, listWidth, h)
        canvas.drawRect(0f, 0f, listWidth, h, whitePaint)

        if (samples.isEmpty()) {
            val baseline = h / 2f - (hintPaint.ascent() + hintPaint.descent()) / 2f
            canvas.drawText("СПИСОК ПУСТ", listWidth / 2f, baseline, hintPaint)
        } else {
            samples.forEachIndexed { index, sample ->
                val top = index * rowHeight - offsetY
                if (top + rowHeight < 0f || top > h) return@forEachIndexed

                val label = TextUtils.ellipsize(
                    sample.name.uppercase(),
                    textPaint,
                    listWidth - Retro.dp(context, 16f),
                    TextUtils.TruncateAt.END
                ).toString()

                val baseline = top + rowHeight / 2f - (textPaint.ascent() + textPaint.descent()) / 2f
                canvas.drawText(label, Retro.dp(context, 10f), baseline, textPaint)
                canvas.drawLine(0f, top, listWidth, top, linePaint)
            }
        }

        canvas.restore()
        canvas.drawRect(0f, 0f, listWidth, h, borderPaint)
        canvas.drawLine(listWidth, 0f, listWidth, h, borderPaint)

        drawScrollbar(canvas, listWidth, w, h, contentHeight, viewport)
    }

    private fun drawScrollbar(
        canvas: Canvas,
        left: Float,
        right: Float,
        bottom: Float,
        contentHeight: Float,
        viewport: Float
    ) {
        val size = right - left
        canvas.drawRect(left, 0f, right, bottom, Retro.fill(Retro.BG))

        Retro.drawBevel(canvas, left, 0f, right, size)
        Retro.drawArrow(canvas, (left + right) / 2f, size / 2f, size * 0.26f, 2)

        Retro.drawBevel(canvas, left, bottom - size, right, bottom)
        Retro.drawArrow(canvas, (left + right) / 2f, bottom - size / 2f, size * 0.26f, 3)

        val trackTop = size
        val trackBottom = bottom - size
        if (trackBottom <= trackTop) return

        canvas.drawRect(left, trackTop, right, trackBottom, whitePaint)
        canvas.drawRect(left, trackTop, right, trackBottom, linePaint)

        val maxOffset = max(0f, contentHeight - viewport)
        val thumbHeight = if (maxOffset <= 0f) {
            trackBottom - trackTop
        } else {
            max(size, (viewport / contentHeight) * (trackBottom - trackTop))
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

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val h = height.toFloat()
        val w = width.toFloat()
        val listWidth = w - barSize
        val size = barSize

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (event.x >= listWidth) {
                    barDragging = true
                    when {
                        event.y < size -> offsetY -= rowHeight
                        event.y > h - size -> offsetY += rowHeight
                        else -> scrollFromBar(event.y, h)
                    }
                    invalidate()
                    return true
                }
                downY = event.y
                lastY = event.y
                dragging = false
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (barDragging) {
                    scrollFromBar(event.y, h)
                } else {
                    if (!dragging && abs(event.y - downY) > slop) dragging = true
                    if (dragging) {
                        offsetY -= event.y - lastY
                        lastY = event.y
                        invalidate()
                    }
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                dragging = false
                barDragging = false
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                dragging = false
                barDragging = false
                return true
            }
        }
        return true
    }

    private fun scrollFromBar(y: Float, h: Float) {
        val trackTop = barSize
        val trackBottom = h - barSize
        if (trackBottom <= trackTop) return

        val contentHeight = samples.size * rowHeight
        val maxOffset = max(0f, contentHeight - h)
        val thumbHeight = if (maxOffset <= 0f) {
            trackBottom - trackTop
        } else {
            max(barSize, (h / contentHeight) * (trackBottom - trackTop))
        }
        val travel = (trackBottom - trackTop - thumbHeight).coerceAtLeast(1f)
        val position = (y - trackTop - thumbHeight / 2f).coerceIn(0f, travel)
        offsetY = (position / travel) * maxOffset
        invalidate()
    }
}
