package ai.slidy.retrobeat.ui

import ai.slidy.retrobeat.model.Project
import android.content.Context
import android.graphics.Canvas
import android.graphics.Paint
import android.text.TextPaint
import android.text.TextUtils
import android.view.MotionEvent
import android.view.View
import kotlin.math.max

/**
 * Микшер: мастер-канал слева, дальше по каналу на каждый семпл.
 * Каналы появляются автоматически при добавлении семпла.
 */
class MixerView(context: Context) : View(context) {

    var project: Project? = null
    var onVolumeChanged: ((String?, Float, Boolean) -> Unit)? = null

    private val stripWidth = Retro.dp(context, 84f)
    private val barSize = Retro.dp(context, 18f)
    private val thumbHeight = Retro.dp(context, 18f)

    private val whitePaint = Retro.fill(Retro.WHITE)
    private val linePaint = Retro.stroke(Retro.BLACK, Retro.dp(context, 1f))
    private val dividerPaint = Retro.stroke(Retro.BLACK, Retro.dp(context, 1.2f))
    private val labelPaint = TextPaint(
        Retro.text(context, 8.5f, Retro.BLACK, Paint.Align.CENTER)
    )
    private val thumbPaint = Retro.fill(Retro.TITLE)

    private var offsetX = 0f
    private var dragIndex = -1
    private var barDragging = false
    private var downX = 0f
    private var lastX = 0f

    override fun onDraw(canvas: Canvas) {
        val w = width.toFloat()
        val h = height.toFloat()
        if (w <= 0f || h <= 0f) return

        val samples = project?.samples ?: emptyList()
        val count = samples.size + 1
        val contentWidth = count * stripWidth
        val maxOffset = max(0f, contentWidth - w)
        offsetX = offsetX.coerceIn(0f, maxOffset)

        canvas.drawColor(Retro.BG)

        val faderTop = Retro.dp(context, 22f)
        val faderBottom = h - barSize - Retro.dp(context, 54f)

        for (index in 0 until count) {
            val left = index * stripWidth - offsetX
            if (left > w || left + stripWidth < 0f) continue

            val centerX = left + stripWidth / 2f
            val name = if (index == 0) "MASTER" else samples[index - 1].name.uppercase()
            val volume = if (index == 0) {
                project?.masterVolume ?: 0.8f
            } else {
                samples[index - 1].volume
            }

            canvas.drawLine(left, 0f, left, h - barSize, dividerPaint)

            Retro.drawBevel(
                canvas,
                centerX - Retro.dp(context, 7f), faderTop,
                centerX + Retro.dp(context, 7f), faderBottom,
                true, Retro.BG, 2f
            )

            val usable = faderBottom - faderTop - thumbHeight
            val thumbTop = faderTop + (1f - volume.coerceIn(0f, 1f)) * usable
            canvas.drawRect(
                centerX - Retro.dp(context, 22f), thumbTop,
                centerX + Retro.dp(context, 22f), thumbTop + thumbHeight,
                thumbPaint
            )
            canvas.drawRect(
                centerX - Retro.dp(context, 22f), thumbTop,
                centerX + Retro.dp(context, 22f), thumbTop + thumbHeight,
                linePaint
            )
            Retro.drawBevel(
                canvas,
                centerX - Retro.dp(context, 22f), thumbTop,
                centerX + Retro.dp(context, 22f), thumbTop + thumbHeight,
                false, Retro.TITLE, 2f
            )

            val shown = TextUtils.ellipsize(
                name,
                labelPaint,
                stripWidth - Retro.dp(context, 8f),
                TextUtils.TruncateAt.END
            ).toString()
            val baseline = h - barSize - Retro.dp(context, 18f)
            canvas.drawText(shown, centerX, baseline, labelPaint)
        }

        canvas.drawLine(w - 0.5f, 0f, w - 0.5f, h - barSize, dividerPaint)
        drawScrollbar(canvas, w, h, contentWidth, w)
    }

    private fun drawScrollbar(canvas: Canvas, w: Float, h: Float, contentWidth: Float, viewport: Float) {
        val top = h - barSize
        val bottom = h
        canvas.drawRect(0f, top, w, bottom, Retro.fill(Retro.BG))

        Retro.drawBevel(canvas, 0f, top, barSize, bottom)
        Retro.drawArrow(canvas, barSize / 2f, (top + bottom) / 2f, barSize * 0.26f, 0)

        Retro.drawBevel(canvas, w - barSize, top, w, bottom)
        Retro.drawArrow(canvas, w - barSize / 2f, (top + bottom) / 2f, barSize * 0.26f, 1)

        val trackLeft = barSize
        val trackRight = w - barSize
        if (trackRight <= trackLeft) return

        canvas.drawRect(trackLeft, top, trackRight, bottom, whitePaint)
        canvas.drawRect(trackLeft, top, trackRight, bottom, linePaint)

        val maxOffset = max(0f, contentWidth - viewport)
        val thumbWidth = if (maxOffset <= 0f) {
            trackRight - trackLeft
        } else {
            max(barSize, (viewport / contentWidth) * (trackRight - trackLeft))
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

    override fun onTouchEvent(event: MotionEvent): Boolean {
        val h = height.toFloat()
        val w = width.toFloat()
        val barTop = h - barSize

        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                if (event.y >= barTop) {
                    barDragging = true
                    when {
                        event.x < barSize -> offsetX -= stripWidth
                        event.x > w - barSize -> offsetX += stripWidth
                        else -> scrollFromBar(event.x)
                    }
                    invalidate()
                    return true
                }

                dragIndex = ((event.x + offsetX) / stripWidth).toInt()
                applyVolume(dragIndex, event.y)
                return true
            }

            MotionEvent.ACTION_MOVE -> {
                if (barDragging) {
                    scrollFromBar(event.x)
                } else if (dragIndex >= 0) {
                    applyVolume(dragIndex, event.y)
                }
                return true
            }

            MotionEvent.ACTION_UP -> {
                if (dragIndex >= 0) {
                    commitVolume(dragIndex)
                }
                dragIndex = -1
                barDragging = false
                return true
            }

            MotionEvent.ACTION_CANCEL -> {
                dragIndex = -1
                barDragging = false
                return true
            }
        }
        return true
    }

    private fun applyVolume(index: Int, y: Float) {
        val currentProject = project ?: return
        val count = currentProject.samples.size + 1
        if (index < 0 || index >= count) return

        val faderTop = Retro.dp(context, 22f)
        val faderBottom = height - barSize - Retro.dp(context, 54f)
        val usable = (faderBottom - faderTop - thumbHeight).coerceAtLeast(1f)
        val volume = (1f - (y - faderTop - thumbHeight / 2f) / usable).coerceIn(0f, 1f)

        if (index == 0) {
            currentProject.masterVolume = volume
            onVolumeChanged?.invoke(null, volume, false)
        } else {
            val sample = currentProject.samples[index - 1]
            sample.volume = volume
            onVolumeChanged?.invoke(sample.id, volume, false)
        }
        dragIndex = index
        invalidate()
    }

    private fun commitVolume(index: Int) {
        val currentProject = project ?: return
        if (index == 0) {
            onVolumeChanged?.invoke(null, currentProject.masterVolume, true)
        } else {
            val sample = currentProject.samples.getOrNull(index - 1) ?: return
            onVolumeChanged?.invoke(sample.id, sample.volume, true)
        }
    }

    private fun scrollFromBar(x: Float) {
        val w = width.toFloat()
        val trackLeft = barSize
        val trackRight = w - barSize
        if (trackRight <= trackLeft) return

        val contentWidth = ((project?.samples?.size ?: 0) + 1) * stripWidth
        val maxOffset = max(0f, contentWidth - w)
        val thumbWidth = if (maxOffset <= 0f) {
            trackRight - trackLeft
        } else {
            max(barSize, (w / contentWidth) * (trackRight - trackLeft))
        }
        val travel = (trackRight - trackLeft - thumbWidth).coerceAtLeast(1f)
        val position = (x - trackLeft - thumbWidth / 2f).coerceIn(0f, travel)
        offsetX = (position / travel) * maxOffset
        invalidate()
    }
}
