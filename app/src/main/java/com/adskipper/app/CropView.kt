package com.adskipper.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import android.util.AttributeSet
import android.view.MotionEvent
import android.view.View
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * يعرض لقطة الشاشة مع إطار تحديد قابل للتحكم:
 *  - سحب داخل الإطار = تحريك
 *  - سحب أي حافة أو زاوية = تغيير الحجم
 *  - الضغط خارج الإطار = نقل الإطار إلى مكان الضغط
 *  - setSelectionSize = تحديد العرض والارتفاع بدقة (من الأزرار/المنزلقات)
 * كل القيم بإحداثيات الصورة الأصلية (بكسل).
 */
class CropView @JvmOverloads constructor(
    context: Context,
    attrs: AttributeSet? = null,
    defStyleAttr: Int = 0
) : View(context, attrs, defStyleAttr) {

    interface Listener {
        fun onSelectionChanged()
    }

    var listener: Listener? = null

    private var bitmap: Bitmap? = null

    /** الإطار بإحداثيات الصورة. */
    private val selection = RectF()

    /** مكان الصورة على الشاشة. */
    private val imageBounds = RectF()
    private var scale = 1f

    private val density = resources.displayMetrics.density
    private val touchSlop = 28f * density
    private val handleRadius = 6f * density

    private val bitmapPaint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dimPaint = Paint().apply { color = Color.argb(150, 0, 0, 0) }
    private val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.STROKE
        strokeWidth = 2f * density
        color = Color.rgb(0, 230, 118)
    }
    private val handlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        style = Paint.Style.FILL
        color = Color.rgb(0, 230, 118)
    }

    private var dragLeft = false
    private var dragTop = false
    private var dragRight = false
    private var dragBottom = false
    private var dragMove = false
    private var lastX = 0f
    private var lastY = 0f

    // ------------------------------------------------------------------ واجهة عامة

    fun setBitmap(b: Bitmap) {
        bitmap = b
        val side = (min(b.width, b.height) * 0.2f).coerceAtLeast(MIN_SIZE.toFloat())
        val w = min(side, b.width.toFloat())
        val h = min(side, b.height.toFloat())
        val left = ((b.width - w) / 2f).roundToInt().toFloat()
        val top = ((b.height - h) / 2f).roundToInt().toFloat()
        selection.set(left, top, left + w.roundToInt(), top + h.roundToInt())
        computeImageBounds()
        invalidate()
        listener?.onSelectionChanged()
    }

    /** الإطار الحالي بإحداثيات الصورة (أعداد صحيحة داخل حدود الصورة). */
    fun getCropRect(): Rect {
        val bw = bitmap?.width ?: 0
        val bh = bitmap?.height ?: 0
        val l = selection.left.roundToInt().coerceIn(0, bw)
        val t = selection.top.roundToInt().coerceIn(0, bh)
        val r = selection.right.roundToInt().coerceIn(l, bw)
        val b = selection.bottom.roundToInt().coerceIn(t, bh)
        return Rect(l, t, r, b)
    }

    /** يضبط عرض وارتفاع الإطار بدقة مع تثبيت الزاوية العلوية اليسرى. */
    fun setSelectionSize(width: Int, height: Int) {
        val b = bitmap ?: return
        val current = getCropRect()
        val newW = width.coerceIn(MIN_SIZE, b.width)
        val newH = height.coerceIn(MIN_SIZE, b.height)
        val left = if (current.left + newW > b.width) b.width - newW else current.left
        val top = if (current.top + newH > b.height) b.height - newH else current.top
        selection.set(
            left.toFloat(),
            top.toFloat(),
            (left + newW).toFloat(),
            (top + newH).toFloat()
        )
        invalidate()
        listener?.onSelectionChanged()
    }

    // ------------------------------------------------------------------ الرسم

    override fun onSizeChanged(w: Int, h: Int, oldw: Int, oldh: Int) {
        super.onSizeChanged(w, h, oldw, oldh)
        computeImageBounds()
    }

    private fun computeImageBounds() {
        val b = bitmap ?: return
        if (width == 0 || height == 0) return
        scale = min(width.toFloat() / b.width, height.toFloat() / b.height)
        val w = b.width * scale
        val h = b.height * scale
        val left = (width - w) / 2f
        val top = (height - h) / 2f
        imageBounds.set(left, top, left + w, top + h)
    }

    private fun viewX(imageX: Float): Float = imageBounds.left + imageX * scale
    private fun viewY(imageY: Float): Float = imageBounds.top + imageY * scale
    private fun imageX(viewX: Float): Float = (viewX - imageBounds.left) / scale
    private fun imageY(viewY: Float): Float = (viewY - imageBounds.top) / scale

    override fun onDraw(canvas: Canvas) {
        super.onDraw(canvas)
        val b = bitmap ?: return
        canvas.drawBitmap(b, null, imageBounds, bitmapPaint)

        val l = viewX(selection.left)
        val t = viewY(selection.top)
        val r = viewX(selection.right)
        val btm = viewY(selection.bottom)

        // تعتيم خارج الإطار
        canvas.drawRect(imageBounds.left, imageBounds.top, imageBounds.right, t, dimPaint)
        canvas.drawRect(imageBounds.left, btm, imageBounds.right, imageBounds.bottom, dimPaint)
        canvas.drawRect(imageBounds.left, t, l, btm, dimPaint)
        canvas.drawRect(r, t, imageBounds.right, btm, dimPaint)

        canvas.drawRect(l, t, r, btm, borderPaint)

        val cx = (l + r) / 2f
        val cy = (t + btm) / 2f
        canvas.drawCircle(l, t, handleRadius, handlePaint)
        canvas.drawCircle(r, t, handleRadius, handlePaint)
        canvas.drawCircle(l, btm, handleRadius, handlePaint)
        canvas.drawCircle(r, btm, handleRadius, handlePaint)
        canvas.drawCircle(cx, t, handleRadius, handlePaint)
        canvas.drawCircle(cx, btm, handleRadius, handlePaint)
        canvas.drawCircle(l, cy, handleRadius, handlePaint)
        canvas.drawCircle(r, cy, handleRadius, handlePaint)
    }

    // ------------------------------------------------------------------ اللمس

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (bitmap == null) return false
        when (event.actionMasked) {
            MotionEvent.ACTION_DOWN -> {
                parent?.requestDisallowInterceptTouchEvent(true)
                lastX = event.x
                lastY = event.y
                pickDragMode(event.x, event.y)
            }
            MotionEvent.ACTION_MOVE -> {
                applyDrag(event.x, event.y)
                lastX = event.x
                lastY = event.y
            }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> {
                clearDragMode()
            }
        }
        return true
    }

    private fun clearDragMode() {
        dragLeft = false
        dragTop = false
        dragRight = false
        dragBottom = false
        dragMove = false
    }

    private fun pickDragMode(x: Float, y: Float) {
        clearDragMode()

        val l = viewX(selection.left)
        val t = viewY(selection.top)
        val r = viewX(selection.right)
        val btm = viewY(selection.bottom)

        // منطقة الإمساك الداخلية تصغر مع صغر الإطار ليبقى ثلثه الأوسط للتحريك
        val inX = min(touchSlop, (r - l) / 3f)
        val inY = min(touchSlop, (btm - t) / 3f)

        val withinY = y >= t - touchSlop && y <= btm + touchSlop
        val withinX = x >= l - touchSlop && x <= r + touchSlop

        var nearLeft = withinY && x >= l - touchSlop && x <= l + inX
        var nearRight = withinY && x >= r - inX && x <= r + touchSlop
        var nearTop = withinX && y >= t - touchSlop && y <= t + inY
        var nearBottom = withinX && y >= btm - inY && y <= btm + touchSlop

        if (nearLeft && nearRight) {
            if (abs(x - l) <= abs(x - r)) nearRight = false else nearLeft = false
        }
        if (nearTop && nearBottom) {
            if (abs(y - t) <= abs(y - btm)) nearBottom = false else nearTop = false
        }

        if (nearLeft || nearRight || nearTop || nearBottom) {
            dragLeft = nearLeft
            dragRight = nearRight
            dragTop = nearTop
            dragBottom = nearBottom
            return
        }

        if (x >= l && x <= r && y >= t && y <= btm) {
            dragMove = true
            return
        }

        // ضغطة بعيدة عن الإطار: انقل الإطار إلى هذا المكان ثم تابع السحب
        moveCenterTo(imageX(x), imageY(y))
        dragMove = true
    }

    private fun moveCenterTo(cxImage: Float, cyImage: Float) {
        val b = bitmap ?: return
        val w = selection.width()
        val h = selection.height()
        val left = (cxImage - w / 2f).coerceIn(0f, b.width - w)
        val top = (cyImage - h / 2f).coerceIn(0f, b.height - h)
        selection.set(left, top, left + w, top + h)
        invalidate()
        listener?.onSelectionChanged()
    }

    private fun applyDrag(x: Float, y: Float) {
        val b = bitmap ?: return
        if (scale <= 0f) return
        val dx = (x - lastX) / scale
        val dy = (y - lastY) / scale
        val minSize = MIN_SIZE.toFloat()

        if (dragMove) {
            val w = selection.width()
            val h = selection.height()
            val left = (selection.left + dx).coerceIn(0f, b.width - w)
            val top = (selection.top + dy).coerceIn(0f, b.height - h)
            selection.set(left, top, left + w, top + h)
        } else {
            if (dragLeft) {
                selection.left = (selection.left + dx).coerceIn(0f, selection.right - minSize)
            }
            if (dragRight) {
                selection.right = (selection.right + dx).coerceIn(selection.left + minSize, b.width.toFloat())
            }
            if (dragTop) {
                selection.top = (selection.top + dy).coerceIn(0f, selection.bottom - minSize)
            }
            if (dragBottom) {
                selection.bottom = (selection.bottom + dy).coerceIn(selection.top + minSize, b.height.toFloat())
            }
        }
        invalidate()
        listener?.onSelectionChanged()
    }

    companion object {
        /** أصغر حجم مسموح للإطار بالبكسل. */
        const val MIN_SIZE = 8
    }
}
