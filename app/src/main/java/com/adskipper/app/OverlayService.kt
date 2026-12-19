package com.adskipper.app

import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.WindowManager
import android.widget.Button

/**
 * نافذة عائمة حقيقية (SYSTEM_ALERT_WINDOW) تُOverlay أعلى اللعبة مباشرة.
 * تعرض آخر لقطة تم مسحها مع إطار تحديد يُسحب ويغيّر حجمه، ثم يُحفظ القالب عند الضغط على حفظ.
 * لا تُستخدَم أي Activity ولا شريط الإشعارات.
 */
class OverlayService : Service() {

    private lateinit var windowManager: WindowManager
    private lateinit var root: View
    private lateinit var cropView: CropView
    private lateinit var btnSave: Button
    private lateinit var btnCancel: Button
    private var params: WindowManager.LayoutParams? = null
    private var pinnedBitmap: Bitmap? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_SHOW -> showOverlay()
            ACTION_HIDE -> hideOverlay()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        hideOverlay()
        super.onDestroy()
    }

    private fun showOverlay() {
        if (params != null) return
        if (!canDrawOverlays()) {
            stopSelf()
            return
        }

        windowManager = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        root = LayoutInflater.from(this).inflate(R.layout.overlay_crop, null, false)
        cropView = root.findViewById(R.id.crop_view)
        btnSave = root.findViewById(R.id.btn_save)
        btnCancel = root.findViewById(R.id.btn_cancel)

        // عيّن آخر لقطة تم مسحها وثبتها حتى لا تُعاد تدويرها أثناء العرض.
        val current = FrameHolder.current()
        if (current != null) {
            FrameHolder.pin(current)
            pinnedBitmap = current
            cropView.setBitmap(current)
        }

        btnSave.setOnClickListener { saveTemplate() }
        btnCancel.setOnClickListener { cancelOverlay() }

        val type = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY
        } else {
            WindowManager.LayoutParams.TYPE_PHONE
        }
        params = WindowManager.LayoutParams().apply {
            this.type = type
            this.flags = WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or
                WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL or
                WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
            this.format = PixelFormat.TRANSLUCENT
            this.width = WindowManager.LayoutParams.MATCH_PARENT
            this.height = WindowManager.LayoutParams.MATCH_PARENT
            this.gravity = Gravity.TOP or Gravity.START
            this.windowAnimations = 0
        }

        windowManager.addView(root, params)
    }

    private fun cancelOverlay() {
        FrameHolder.unpin()
        pinnedBitmap = null
        stopSelf()
    }

    private fun saveTemplate() {
        val src = pinnedBitmap ?: FrameHolder.current() ?: return
        val r = cropView.getCropRect()
        if (r.width() < 1 || r.height() < 1) return

        val cropped = Bitmap.createBitmap(src, r.left, r.top, r.width(), r.height())
        try {
            TemplateStore.save(this, cropped)
        } finally {
            cropped.recycle()
        }

        FrameHolder.unpin()
        pinnedBitmap = null
        stopSelf()
    }

    private fun hideOverlay() {
        params?.let { windowManager.removeView(root) }
        params = null
        FrameHolder.unpin()
        pinnedBitmap = null
    }

    private fun canDrawOverlays(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
            Settings.canDrawOverlays(this)
        } else {
            true
        }

    companion object {
        const val ACTION_SHOW = "com.adskipper.app.action.OVERLAY_SHOW"
        const val ACTION_HIDE = "com.adskipper.app.action.OVERLAY_HIDE"
    }
}
