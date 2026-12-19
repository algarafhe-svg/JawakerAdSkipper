package com.adskipper.app

import android.app.Activity
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.graphics.Bitmap
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.Image
import android.media.ImageReader
import android.media.projection.MediaProjection
import android.media.projection.MediaProjectionManager
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Looper
import android.os.SystemClock
import android.util.DisplayMetrics
import android.util.Log
import android.view.WindowManager
import android.widget.Toast
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import org.opencv.android.OpenCVLoader
import java.io.FileOutputStream

/**
 * خدمة أمامية تلتقط الشاشة عبر MediaProjection وتفحصها دورياً بمطابقة القوالب.
 * عند العثور على زر مطابق تطلب من خدمة إمكانية الوصول الضغط على مركزه.
 *
 * كل العمل الثقيل يجري على خيط خاص واحد (handler)، لذلك لا حاجة لأقفال.
 */
class ScreenCaptureService : Service() {

    private lateinit var workThread: HandlerThread
    private lateinit var handler: Handler
    private val mainHandler = Handler(Looper.getMainLooper())
    private lateinit var prefs: Prefs
    private val matcher = Matcher()

    private var projection: MediaProjection? = null
    private var projectionCallback: MediaProjection.Callback? = null
    private var virtualDisplay: VirtualDisplay? = null
    private var imageReader: ImageReader? = null
    private var lastImage: Image? = null

    private var screenWidth = 0
    private var screenHeight = 0
    private var screenDpi = 0

    @Volatile
    private var running = false
    private var lastClickAt = 0L
    private var clickCount = 0

    private val scanRunnable = object : Runnable {
        override fun run() {
            if (!running) return
            try {
                scanOnce()
            } catch (t: Throwable) {
                Log.e(TAG, "scan failed", t)
            }
            handler.postDelayed(this, prefs.scanIntervalMs.toLong())
        }
    }

    override fun onCreate() {
        super.onCreate()
        prefs = Prefs(this)
        workThread = HandlerThread("AdSkipperScan").also { it.start() }
        handler = Handler(workThread.looper)
        createNotificationChannel()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent == null) {
            stopSelf()
            return START_NOT_STICKY
        }
        when (intent.action) {
            ACTION_START -> {
                // يجب استدعاء startForeground فوراً بعد startForegroundService
                enterForeground()
                handler.post { startCapture(intent) }
            }
            ACTION_CAPTURE -> handler.post { captureTemplateScreenshot() }
            ACTION_STOP -> shutdown()
            else -> if (!running) stopSelf()
        }
        return START_NOT_STICKY
    }

    override fun onDestroy() {
        running = false
        AppState.captureRunning = false
        handler.post {
            releaseResources()
            workThread.quitSafely()
        }
        super.onDestroy()
    }

    // ---------------------------------------------------------------- بدء الالتقاط

    private fun startCapture(intent: Intent) {
        if (running) return

        try {
            val resultCode = intent.getIntExtra(EXTRA_RESULT_CODE, Activity.RESULT_CANCELED)
            val data = readProjectionData(intent)
            if (resultCode != Activity.RESULT_OK || data == null) {
                toast(R.string.toast_projection_denied)
                shutdown()
                return
            }

            // OpenCV may throw LinkageError on unsupported emulator ABIs; do not let it crash
            // the whole application process.
            val openCvReady = try {
                OpenCVLoader.initLocal()
            } catch (t: Throwable) {
                Log.e(TAG, "OpenCV native initialization failed", t)
                false
            }
            if (!openCvReady) {
                toast(R.string.toast_opencv_failed)
                shutdown()
                return
            }

            val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
            val newProjection = manager.getMediaProjection(resultCode, data)
            projection = newProjection

            val callback = object : MediaProjection.Callback() {
                override fun onStop() {
                    shutdown()
                }
            }
            newProjection.registerCallback(callback, handler)
            projectionCallback = callback

            readDisplaySize()
            createVirtualDisplay()
            if (virtualDisplay == null) {
                throw IllegalStateException("MediaProjection did not create a virtual display")
            }

            lastClickAt = 0L
            clickCount = 0
            running = true
            AppState.captureRunning = true
            updateNotification()
            handler.post(scanRunnable)
        } catch (t: Throwable) {
            Log.e(TAG, "Screen capture startup failed", t)
            toast(R.string.toast_capture_failed)
            shutdown()
        }
    }

    @Suppress("DEPRECATION")
    private fun readProjectionData(intent: Intent): Intent? {
        return if (Build.VERSION.SDK_INT >= 33) {
            intent.getParcelableExtra(EXTRA_DATA, Intent::class.java)
        } else {
            intent.getParcelableExtra<Intent>(EXTRA_DATA)
        }
    }

    // ---------------------------------------------------------------- الشاشة

    /** يقرأ أبعاد الشاشة الحقيقية. يعيد true إذا تغيّرت عن القيم السابقة. */
    @Suppress("DEPRECATION")
    private fun readDisplaySize(): Boolean {
        val wm = getSystemService(Context.WINDOW_SERVICE) as WindowManager
        val metrics = DisplayMetrics()
        wm.defaultDisplay.getRealMetrics(metrics)
        val changed = metrics.widthPixels != screenWidth || metrics.heightPixels != screenHeight
        screenWidth = metrics.widthPixels
        screenHeight = metrics.heightPixels
        screenDpi = metrics.densityDpi
        return changed
    }

    private fun newImageReader(): ImageReader {
        val reader = ImageReader.newInstance(screenWidth, screenHeight, PixelFormat.RGBA_8888, 3)
        reader.setOnImageAvailableListener({ r -> onFrame(r) }, handler)
        return reader
    }

    private fun createVirtualDisplay() {
        val reader = newImageReader()
        imageReader = reader
        virtualDisplay = projection?.createVirtualDisplay(
            "AdSkipperCapture",
            screenWidth,
            screenHeight,
            screenDpi,
            DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR,
            reader.surface,
            null,
            handler
        )
    }

    /** عند تغيّر الاتجاه (طولي/عرضي) نعيد ضبط الشاشة الافتراضية بالأبعاد الجديدة. */
    private fun resizeVirtualDisplay() {
        lastImage?.close()
        lastImage = null
        val oldReader = imageReader
        val reader = newImageReader()
        virtualDisplay?.resize(screenWidth, screenHeight, screenDpi)
        virtualDisplay?.setSurface(reader.surface)
        imageReader = reader
        oldReader?.close()
    }

    /** نحتفظ دائماً بآخر إطار وصل، لأن الشاشة الثابتة لا ترسل إطارات جديدة. */
    private fun onFrame(reader: ImageReader) {
        val image: Image? = try {
            reader.acquireLatestImage()
        } catch (e: Exception) {
            Log.w(TAG, "acquireLatestImage failed", e)
            null
        }
        if (image == null) return
        lastImage?.close()
        lastImage = image
    }

    private fun imageToBitmap(image: Image): Bitmap {
        val plane = image.planes[0]
        val pixelStride = plane.pixelStride
        val rowStride = plane.rowStride
        val rowPadding = rowStride - pixelStride * image.width
        val padded = Bitmap.createBitmap(
            image.width + rowPadding / pixelStride,
            image.height,
            Bitmap.Config.ARGB_8888
        )
        val buffer = plane.buffer
        buffer.rewind()
        padded.copyPixelsFromBuffer(buffer)
        if (rowPadding == 0) return padded
        val cropped = Bitmap.createBitmap(padded, 0, 0, image.width, image.height)
        padded.recycle()
        return cropped
    }

    // ---------------------------------------------------------------- الفحص

    private fun scanOnce() {
        if (readDisplaySize()) {
            resizeVirtualDisplay()
            return
        }
        if (AppState.uiVisible) return

        val image = lastImage ?: return
        if (image.width != screenWidth || image.height != screenHeight) return

        // Publish a fresh screenshot before checking accessibility/cooldown. The crop overlay
        // needs the screen image even when auto-tapping is not currently available.
        val frame = imageToBitmap(image)
        FrameHolder.publish(Bitmap.createBitmap(frame, 0, 0, frame.width, frame.height))

        val now = SystemClock.elapsedRealtime()
        if (lastClickAt != 0L && now - lastClickAt < prefs.cooldownMs) {
            frame.recycle()
            return
        }

        val tapper = ClickAccessibilityService.instance
        if (tapper == null) {
            frame.recycle()
            updateNotification(noService = true)
            return
        }

        matcher.reload(this)
        val hit = try {
            matcher.find(frame, prefs.threshold / 100.0)
        } finally {
            frame.recycle()
        }

        if (hit != null) {
            lastClickAt = now
            clickCount++
            Log.i(TAG, "match ${hit.name} score=${hit.score} at (${hit.x}, ${hit.y})")
            mainHandler.post { tapper.tap(hit.x, hit.y) }
            updateNotification()
        }
    }

    // ---------------------------------------------------------------- التقاط قالب

    /**
     * يفتح نافذة التحديد العائمة أعلى اللعبة لعرض آخر لقطة تم مسحها وتحديد زر الإعلان وحفظه كقالب.
     * لا حاجة لشريط الإشعارات ولا لخلع Jawaker.
     */
    private fun captureTemplateScreenshot() {
        if (!running) {
            toast(R.string.toast_start_first)
            return
        }
        val intent = Intent(this, OverlayService::class.java).setAction(OverlayService.ACTION_SHOW)
        startService(intent)
    }

    // ---------------------------------------------------------------- الإيقاف

    private fun shutdown() {
        handler.post { releaseResources() }
        stopForeground(true)
        stopSelf()
    }

    private fun releaseResources() {
        running = false
        AppState.captureRunning = false
        handler.removeCallbacks(scanRunnable)
        lastImage?.close()
        lastImage = null
        virtualDisplay?.release()
        virtualDisplay = null
        imageReader?.close()
        imageReader = null
        val p = projection
        if (p != null) {
            projectionCallback?.let { p.unregisterCallback(it) }
            try {
                p.stop()
            } catch (e: Exception) {
                Log.w(TAG, "projection stop failed", e)
            }
        }
        projection = null
        projectionCallback = null
        matcher.release()
    }

    // ---------------------------------------------------------------- الإشعار

    private fun createNotificationChannel() {
        if (Build.VERSION.SDK_INT >= 26) {
            val channel = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_name),
                NotificationManager.IMPORTANCE_LOW
            )
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(channel)
        }
    }

    private fun buildNotification(noService: Boolean = false): Notification {
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        val captureIntent = PendingIntent.getService(
            this, 1,
            Intent(this, ScreenCaptureService::class.java).setAction(ACTION_CAPTURE),
            flags
        )
        val stopIntent = PendingIntent.getService(
            this, 2,
            Intent(this, ScreenCaptureService::class.java).setAction(ACTION_STOP),
            flags
        )
        val openIntent = PendingIntent.getActivity(
            this, 0,
            Intent(this, MainActivity::class.java),
            flags
        )
        val text = if (noService) {
            getString(R.string.notif_text_no_service)
        } else {
            getString(R.string.notif_text_fmt, clickCount)
        }
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(getString(R.string.notif_title))
            .setContentText(text)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.notif_action_capture), captureIntent)
            .addAction(0, getString(R.string.notif_action_stop), stopIntent)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setPriority(NotificationCompat.PRIORITY_LOW)
            .build()
    }

    private fun enterForeground() {
        val notification = buildNotification()
        if (Build.VERSION.SDK_INT >= 29) {
            startForeground(
                NOTIFICATION_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION
            )
        } else {
            startForeground(NOTIFICATION_ID, notification)
        }
    }

    private fun updateNotification(noService: Boolean = false) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(noService))
    }

    private fun toast(resId: Int) {
        mainHandler.post {
            Toast.makeText(applicationContext, resId, Toast.LENGTH_LONG).show()
        }
    }

    companion object {
        const val ACTION_START = "com.adskipper.app.action.START"
        const val ACTION_CAPTURE = "com.adskipper.app.action.CAPTURE"
        const val ACTION_STOP = "com.adskipper.app.action.STOP"
        const val EXTRA_RESULT_CODE = "extra_result_code"
        const val EXTRA_DATA = "extra_projection_data"

        private const val CHANNEL_ID = "adskipper_monitor"
        private const val NOTIFICATION_ID = 1001
        private const val CAPTURE_DELAY_MS = 1200L
        private const val TAG = "AdSkipper"
    }
}
