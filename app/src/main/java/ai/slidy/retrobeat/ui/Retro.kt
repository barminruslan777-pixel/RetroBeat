package ai.slidy.retrobeat.ui

import android.app.Dialog
import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.drawable.ColorDrawable
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PixelFormat
import android.graphics.Typeface
import android.graphics.drawable.Drawable
import android.graphics.drawable.StateListDrawable
import android.util.TypedValue
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import android.widget.TextView

/**
 * Вся графика приложения построена на этой палитре:
 * серые панели, чёрные контуры и фаски в духе Windows 95/98.
 */
object Retro {
    val BG = Color.rgb(192, 192, 192)
    val LIGHT = Color.rgb(255, 255, 255)
    val DARK = Color.rgb(64, 64, 64)
    val MID = Color.rgb(128, 128, 128)
    val BLACK = Color.rgb(0, 0, 0)
    val WHITE = Color.rgb(255, 255, 255)
    val SHADE = Color.rgb(222, 222, 222)
    val BLOCK = Color.rgb(186, 186, 186)
    val BLOCK_SEL = Color.rgb(158, 158, 158)
    val ROW_SHARP = Color.rgb(228, 228, 228)

    // Цветовая схема в духе Windows 98: бирюзовый рабочий стол и синие заголовки.
    val DESKTOP = Color.rgb(0, 128, 128)
    val TITLE = Color.rgb(0, 0, 128)
    val SCOPE_BG = Color.rgb(0, 0, 0)
    val SCOPE_GRID = Color.rgb(0, 96, 0)
    val SCOPE_WAVE = Color.rgb(0, 255, 0)

    val CLIP_COLORS = intArrayOf(
        Color.rgb(198, 90, 86),
        Color.rgb(224, 145, 70),
        Color.rgb(214, 194, 86),
        Color.rgb(120, 168, 96),
        Color.rgb(86, 158, 158),
        Color.rgb(96, 126, 176),
        Color.rgb(138, 114, 174),
        Color.rgb(196, 110, 142),
        Color.rgb(168, 132, 104),
        Color.rgb(138, 138, 82)
    )

    fun dp(context: Context, value: Float): Float =
        TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_DIP,
            value,
            context.resources.displayMetrics
        )

    fun dpInt(context: Context, value: Float): Int = dp(context, value).toInt()

    fun typeface(): Typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)

    fun fill(color: Int): Paint = Paint().apply {
        isAntiAlias = false
        style = Paint.Style.FILL
        this.color = color
    }

    fun stroke(color: Int, width: Float = 1f): Paint = Paint().apply {
        isAntiAlias = false
        style = Paint.Style.STROKE
        this.color = color
        strokeWidth = width
    }

    fun text(
        context: Context,
        sizeSp: Float,
        color: Int = BLACK,
        align: Paint.Align = Paint.Align.LEFT
    ): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        typeface = Retro.typeface()
        textSize = TypedValue.applyDimension(
            TypedValue.COMPLEX_UNIT_SP,
            sizeSp,
            context.resources.displayMetrics
        )
        this.color = color
        textAlign = align
    }

    fun textView(context: Context, text: String, sizeSp: Float, color: Int = BLACK): TextView =
        TextView(context).apply {
            this.text = text
            typeface = Retro.typeface()
            setTextSize(sizeSp)
            setTextColor(color)
            includeFontPadding = false
            gravity = Gravity.CENTER
            letterSpacing = 0.04f
        }

    fun buttonBackground(context: Context): Drawable {
        val t = dp(context, 2f)
        val normal = BevelDrawable(BG, false, t)
        val pressed = BevelDrawable(BG, true, t)
        return StateListDrawable().apply {
            addState(intArrayOf(android.R.attr.state_pressed), pressed)
            addState(intArrayOf(), normal)
        }
    }

    fun button(context: Context, text: String, sizeSp: Float = 11f, onClick: () -> Unit): TextView =
        textView(context, text, sizeSp).apply {
            background = buttonBackground(context)
            isClickable = true
            isFocusable = true
            setPadding(
                dpInt(context, 6f),
                dpInt(context, 4f),
                dpInt(context, 6f),
                dpInt(context, 4f)
            )
            setOnClickListener { onClick() }
        }

    /** Рисует объёмную серую панель / кнопку прямо на холсте. */
    fun drawBevel(
        canvas: Canvas,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
        pressed: Boolean = false,
        fillColor: Int = BG,
        thickness: Float = 2f
    ) {
        if (right <= left || bottom <= top) return
        val t = thickness.coerceAtMost(minOf(right - left, bottom - top) / 3f)
        val light = if (pressed) DARK else LIGHT
        val dark = if (pressed) LIGHT else DARK

        val p = fill(fillColor)
        canvas.drawRect(left, top, right, bottom, p)

        p.color = light
        canvas.drawRect(left, top, right, top + t, p)
        canvas.drawRect(left, top, left + t, bottom, p)

        p.color = dark
        canvas.drawRect(left, bottom - t, right, bottom, p)
        canvas.drawRect(right - t, top, right, bottom, p)

        val border = stroke(BLACK, 1f)
        canvas.drawRect(left + 0.5f, top + 0.5f, right - 0.5f, bottom - 0.5f, border)
    }

    fun drawArrow(canvas: Canvas, cx: Float, cy: Float, size: Float, direction: Int) {
        val p = fill(BLACK)
        val path = Path()
        when (direction) {
            0 -> { // влево
                path.moveTo(cx - size * 0.6f, cy)
                path.lineTo(cx + size * 0.5f, cy - size * 0.7f)
                path.lineTo(cx + size * 0.5f, cy + size * 0.7f)
            }
            1 -> { // вправо
                path.moveTo(cx + size * 0.6f, cy)
                path.lineTo(cx - size * 0.5f, cy - size * 0.7f)
                path.lineTo(cx - size * 0.5f, cy + size * 0.7f)
            }
            2 -> { // вверх
                path.moveTo(cx, cy - size * 0.6f)
                path.lineTo(cx - size * 0.7f, cy + size * 0.5f)
                path.lineTo(cx + size * 0.7f, cy + size * 0.5f)
            }
            else -> { // вниз
                path.moveTo(cx, cy + size * 0.6f)
                path.lineTo(cx - size * 0.7f, cy - size * 0.5f)
                path.lineTo(cx + size * 0.7f, cy - size * 0.5f)
            }
        }
        path.close()
        canvas.drawPath(path, p)
    }
}

/** Фон с фаской: выпуклый для кнопок, вдавленный для полей. */
class BevelDrawable(
    private val fillColor: Int,
    private val pressed: Boolean = false,
    private val thickness: Float = 2f
) : Drawable() {

    private val paint = Paint()

    override fun draw(canvas: Canvas) {
        val b = bounds
        if (b.width() <= 0 || b.height() <= 0) return

        paint.isAntiAlias = false
        paint.style = Paint.Style.FILL
        paint.color = fillColor
        canvas.drawRect(
            b.left.toFloat(), b.top.toFloat(),
            b.right.toFloat(), b.bottom.toFloat(), paint
        )

        val t = thickness.coerceAtMost(minOf(b.width(), b.height()) / 3f)
        val light = if (pressed) Retro.DARK else Retro.LIGHT
        val dark = if (pressed) Retro.LIGHT else Retro.DARK

        paint.color = light
        canvas.drawRect(b.left.toFloat(), b.top.toFloat(), b.right.toFloat(), b.top + t, paint)
        canvas.drawRect(b.left.toFloat(), b.top.toFloat(), b.left + t, b.bottom.toFloat(), paint)

        paint.color = dark
        canvas.drawRect(b.left.toFloat(), b.bottom - t, b.right.toFloat(), b.bottom.toFloat(), paint)
        canvas.drawRect(b.right - t, b.top.toFloat(), b.right.toFloat(), b.bottom.toFloat(), paint)

        paint.style = Paint.Style.STROKE
        paint.strokeWidth = 1f
        paint.color = Retro.BLACK
        canvas.drawRect(
            b.left + 0.5f, b.top + 0.5f,
            b.right - 0.5f, b.bottom - 0.5f, paint
        )
    }

    override fun setAlpha(alpha: Int) {}

    override fun setColorFilter(colorFilter: android.graphics.ColorFilter?) {}

    override fun getOpacity(): Int = PixelFormat.OPAQUE
}

/** Кнопка с нарисованным символом: треугольник, крестик, плюс, стрелка. */
class GlyphButton(context: Context, private val glyph: Glyph) : View(context) {

    enum class Glyph { PLAY, CLOSE, PLUS, DOWN }

    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Retro.BLACK
        style = Paint.Style.FILL
    }
    private val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Retro.BLACK
        style = Paint.Style.STROKE
        strokeWidth = Retro.dp(context, 2.5f)
        strokeCap = Paint.Cap.SQUARE
    }

    init {
        background = Retro.buttonBackground(context)
        isClickable = true
        isFocusable = true
    }

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val cx = width / 2f
        val cy = height / 2f
        val s = minOf(width, height) * 0.24f

        when (glyph) {
            Glyph.PLAY -> {
                val path = Path()
                path.moveTo(cx - s * 0.8f, cy - s)
                path.lineTo(cx + s, cy)
                path.lineTo(cx - s * 0.8f, cy + s)
                path.close()
                canvas.drawPath(path, fillPaint)
            }
            Glyph.CLOSE -> {
                canvas.drawLine(cx - s, cy - s, cx + s, cy + s, strokePaint)
                canvas.drawLine(cx + s, cy - s, cx - s, cy + s, strokePaint)
            }
            Glyph.PLUS -> {
                canvas.drawLine(cx - s, cy, cx + s, cy, strokePaint)
                canvas.drawLine(cx, cy - s, cx, cy + s, strokePaint)
            }
            Glyph.DOWN -> {
                val path = Path()
                path.moveTo(cx - s, cy - s * 0.7f)
                path.lineTo(cx + s, cy - s * 0.7f)
                path.lineTo(cx, cy + s * 0.8f)
                path.close()
                canvas.drawPath(path, fillPaint)
            }
        }
    }
}

/** Модальное окно в стиле 90-х. */
fun showRetroDialog(context: Context, message: String, onClose: (() -> Unit)? = null) {
    val dialog = Dialog(context)
    dialog.requestWindowFeature(android.view.Window.FEATURE_NO_TITLE)

    val panel = LinearLayout(context).apply {
        orientation = LinearLayout.VERTICAL
        setPadding(
            Retro.dpInt(context, 14f),
            Retro.dpInt(context, 10f),
            Retro.dpInt(context, 14f),
            Retro.dpInt(context, 12f)
        )
        background = BevelDrawable(Retro.BG, false, Retro.dp(context, 2f))
    }

    val title = Retro.textView(context, "СООБЩЕНИЕ", 11f, Retro.WHITE)
    title.setBackgroundColor(Retro.TITLE)
    title.gravity = Gravity.START or Gravity.CENTER_VERTICAL
    title.setPadding(
        Retro.dpInt(context, 6f),
        Retro.dpInt(context, 3f),
        Retro.dpInt(context, 6f),
        Retro.dpInt(context, 3f)
    )
    panel.addView(
        title,
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    )

    val text = Retro.textView(context, message, 13f).apply {
        gravity = Gravity.CENTER
        setPadding(0, Retro.dpInt(context, 12f), 0, Retro.dpInt(context, 14f))
    }
    panel.addView(
        text,
        LinearLayout.LayoutParams(
            ViewGroup.LayoutParams.MATCH_PARENT,
            ViewGroup.LayoutParams.WRAP_CONTENT
        )
    )

    val ok = Retro.button(context, "OK", 12f) {
        dialog.dismiss()
        onClose?.invoke()
    }
    panel.addView(
        ok,
        LinearLayout.LayoutParams(
            Retro.dpInt(context, 90f),
            Retro.dpInt(context, 34f)
        ).apply { gravity = Gravity.CENTER_HORIZONTAL }
    )

    dialog.setContentView(panel)
    dialog.window?.setBackgroundDrawable(ColorDrawable(Color.TRANSPARENT))
    dialog.setCanceledOnTouchOutside(true)
    dialog.show()
    dialog.window?.setLayout(
        Retro.dpInt(context, 282f),
        ViewGroup.LayoutParams.WRAP_CONTENT
    )
}
