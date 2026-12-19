package com.adskipper.app

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.ContextThemeWrapper
import android.view.LayoutInflater
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.Toast

/**
 * نافذة تحديد عائمة فوق اللعبة.
 * النافذة صغيرة ولا تستحوذ على اللمس خارج حدودها؛ شريط العنوان يحركها.
 */
class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var root: View
    private lateinit var cropView: CropView
    private lateinit var btnSave: Button
    private lateinit var btnCancel: Button

    private var params: WindowManager.LayoutParams? = null
    private var viewAdded = false
    private var pinnedBitmap: Bitmap? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SHOW -> showOverlay()
            ACTION_HIDE -> {
                hideOverlay()
                stopSelf()
            }
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        hideOverlay()
        super.onDestroy()
    }

    private fun showOverlay() {
        if (viewAdded) return
        if (!canDrawOverlays()) {
            toast("اسمح للتطبيق بالظهور فوق التطبيقات أولاً.")
            stopSelf()
            return
        }

        try {
            windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
            root = LayoutInflater.from(ContextThemeWrapper(this, R.style.Theme_AdSkipper))
                .inflate(R.layout.overlay_crop, null, false)
            cropView = root.findViewById(R.id.crop_view)
            btnSave = root.findViewById(R.id.btn_save)
            btnCancel = root.findViewById(R.id.btn_cancel)

            val current = FrameHolder.pinCurrent()
            if (current != null) {
                pinnedBitmap = current
                cropView.setBitmap(current)
            } else {
                toast("لا توجد لقطة شاشة حديثة. ابدأ المراقبة واترك اللعبة مفتوحة لثوانٍ ثم أعد المحاولة.")
            }

            btnSave.setOnClickListener { saveTemplate() }
            btnCancel.setOnClickListener { cancelOverlay() }

            val header = root.findViewById<View>(R.id.overlay_drag_handle)
            header.setOnTouchListener(createDragListener())

            val metrics = resources.displayMetrics
            val width = (metrics.widthPixels * WINDOW_WIDTH_RATIO).toInt()
                .coerceAtLeast((260 * metrics.density).toInt())
                .coerceAtMost(metrics.widthPixels)
            val height = (metrics.heightPixels * WINDOW_HEIGHT_RATIO).toInt()
                .coerceAtLeast((320 * metrics.density).toInt())
                .coerceAtMost(metrics.heightPixels)

            val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
            } else {
                @Suppress("DEPRECATION")
                WindowManager.LayoutParams.TYPE_PHONE
            }

            val layoutParams = WindowManager.LayoutParams(
                width,
                height,
                type,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                    WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                    WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN,
                PixelFormat.TRANSLUCENT
            ).apply {
                gravity = Gravity.TOP or Gravity.START
                x = (metrics.widthPixels - width) / 2
                y = (metrics.heightPixels - height) / 2
                windowAnimations = 0
            }

            // لا نعدّ النافذة مضافة إلا بعد نجاح addView؛ هذا يمنع removeView على نافذة غير مضافة.
            windowManager.addView(root, layoutParams)
            params = layoutParams
            viewAdded = true
        } catch (t: Throwable) {
            Log.e(TAG, "Unable to show floating crop window", t)
            safelyRemoveView()
            FrameHolder.unpin()
            pinnedBitmap = null
            params = null
            stopSelf()
            val rootCause = generateSequence(t) { it.cause }.last()
            val reason = rootCause.message?.take(160) ?: "بدون تفاصيل"
            toast("فشل فتح نافذة التحديد: ${rootCause.javaClass.simpleName} — $reason")
        }
    }

    private fun createDragListener(): View.OnTouchListener {
        var downRawX = 0f
        var downRawY = 0f
        var startX = 0
        var startY = 0

        return View.OnTouchListener { _, event ->
            val lp = params ?: return@OnTouchListener false
            when (event.actionMasked) {
                MotionEvent.ACTION_DOWN -> {
                    downRawX = event.rawX
                    downRawY = event.rawY
                    startX = lp.x
                    startY = lp.y
                    true
                }
                MotionEvent.ACTION_MOVE -> {
                    lp.x = startX + (event.rawX - downRawX).toInt()
                    lp.y = startY + (event.rawY - downRawY).toInt()
                    try {
                        if (viewAdded) windowManager.updateViewLayout(root, lp)
                    } catch (t: Throwable) {
                        Log.w(TAG, "Unable to move floating window", t)
                    }
                    true
                }
                MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> true
                else -> false
            }
        }
    }

    private fun cancelOverlay() {
        FrameHolder.unpin()
        pinnedBitmap = null
        stopSelf()
    }

    private fun saveTemplate() {
        val src = pinnedBitmap ?: FrameHolder.current()
        if (src == null || src.isRecycled) {
            toast("لا توجد لقطة شاشة بعد. ابدأ المراقبة وانتظر ظهور الصورة.")
            return
        }

        val rect = cropView.getCropRect()
        if (rect.width() < 1 || rect.height() < 1) {
            toast("حدد مساحة صالحة أولاً.")
            return
        }

        try {
            val cropped = Bitmap.createBitmap(src, rect.left, rect.top, rect.width(), rect.height())
            try {
                TemplateStore.save(this, cropped)
            } finally {
                cropped.recycle()
            }
            toast("تم حفظ القالب.")
            FrameHolder.unpin()
            pinnedBitmap = null
            stopSelf()
        } catch (t: Throwable) {
            Log.e(TAG, "Unable to save crop template", t)
            toast("تعذّر حفظ القالب.")
        }
    }

    private fun hideOverlay() {
        safelyRemoveView()
        params = null
        FrameHolder.unpin()
        pinnedBitmap = null
    }

    private fun safelyRemoveView() {
        if (!viewAdded) return
        try {
            windowManager.removeView(root)
        } catch (t: Throwable) {
            Log.w(TAG, "Unable to remove floating window", t)
        } finally {
            viewAdded = false
        }
    }

    private fun canDrawOverlays(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else {
            true
        }

    private fun toast(message: String) {
        Toast.makeText(applicationContext, message, Toast.LENGTH_LONG).show()
    }

    companion object {
        const val ACTION_SHOW = "com.adskipper.app.action.OVERLAY_SHOW"
        const val ACTION_HIDE = "com.adskipper.app.action.OVERLAY_HIDE"
        private const val WINDOW_WIDTH_RATIO = 0.88f
        private const val WINDOW_HEIGHT_RATIO = 0.72f
        private const val TAG = "AdSkipperOverlay"
    }
}
