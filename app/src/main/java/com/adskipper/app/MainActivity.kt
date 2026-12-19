package com.adskipper.app

import android.app.Activity
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.Build
import android.provider.Settings
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import com.google.android.material.dialog.MaterialAlertDialogBuilder
import com.google.android.material.slider.Slider
import java.io.File

class MainActivity : AppCompatActivity() {

    private lateinit var prefs: Prefs

    private lateinit var accessibilityStatus: TextView
    private lateinit var captureStatus: TextView
    private lateinit var btnToggle: MaterialButton
    private lateinit var templatesContainer: LinearLayout
    private lateinit var templatesEmpty: TextView

    private val uiHandler = Handler(Looper.getMainLooper())
    private val statusTicker = object : Runnable {
        override fun run() {
            refreshStatus()
            uiHandler.postDelayed(this, STATUS_REFRESH_MS)
        }
    }

    private var showHintAfterStart = false

    private val projectionLauncher =
        registerForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
            val data = result.data
            if (result.resultCode == Activity.RESULT_OK && data != null) {
                val intent = Intent(this, ScreenCaptureService::class.java)
                    .setAction(ScreenCaptureService.ACTION_START)
                    .putExtra(ScreenCaptureService.EXTRA_RESULT_CODE, result.resultCode)
                    .putExtra(ScreenCaptureService.EXTRA_DATA, data)
                ContextCompat.startForegroundService(this, intent)
                if (showHintAfterStart) {
                    showHintAfterStart = false
                    requestOverlay()
                }
            } else {
                showHintAfterStart = false
                Toast.makeText(this, R.string.toast_projection_denied, Toast.LENGTH_LONG).show()
            }
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)

        prefs = Prefs(this)

        accessibilityStatus = findViewById(R.id.accessibility_status)
        captureStatus = findViewById(R.id.capture_status)
        btnToggle = findViewById(R.id.btn_toggle)
        templatesContainer = findViewById(R.id.templates_container)
        templatesEmpty = findViewById(R.id.templates_empty)

        findViewById<MaterialButton>(R.id.btn_accessibility).setOnClickListener {
            startActivity(Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS))
        }

        btnToggle.setOnClickListener {
            if (AppState.captureRunning) {
                stopService(Intent(this, ScreenCaptureService::class.java))
                AppState.captureRunning = false
                refreshStatus()
            } else {
                requestProjection(showHint = false)
            }
        }

        findViewById<MaterialButton>(R.id.btn_capture_template).setOnClickListener {
            if (AppState.captureRunning) {
                requestOverlay()
            } else {
                requestProjection(showHint = true)
            }
        }

        bindSlider(
            slider = findViewById(R.id.slider_threshold),
            label = findViewById(R.id.label_threshold),
            formatRes = R.string.setting_threshold_fmt,
            current = prefs.threshold
        ) { prefs.threshold = it }

        bindSlider(
            slider = findViewById(R.id.slider_interval),
            label = findViewById(R.id.label_interval),
            formatRes = R.string.setting_interval_fmt,
            current = prefs.scanIntervalMs
        ) { prefs.scanIntervalMs = it }

        bindSlider(
            slider = findViewById(R.id.slider_cooldown),
            label = findViewById(R.id.label_cooldown),
            formatRes = R.string.setting_cooldown_fmt,
            current = prefs.cooldownMs
        ) { prefs.cooldownMs = it }
    }

    override fun onStart() {
        super.onStart()
        uiHandler.post(statusTicker)
    }

    override fun onResume() {
        super.onResume()
        refreshStatus()
        refreshTemplates()
    }

    override fun onStop() {
        uiHandler.removeCallbacks(statusTicker)
        super.onStop()
    }

    // ------------------------------------------------------------------ الحالة

    private fun refreshStatus() {
        accessibilityStatus.setText(
            if (isAccessibilityEnabled()) R.string.status_accessibility_on
            else R.string.status_accessibility_off
        )
        val running = AppState.captureRunning
        captureStatus.setText(if (running) R.string.status_capture_on else R.string.status_capture_off)
        btnToggle.setText(if (running) R.string.btn_stop else R.string.btn_start)
    }

    private fun isAccessibilityEnabled(): Boolean {
        if (ClickAccessibilityService.instance != null) return true
        val component = ComponentName(this, ClickAccessibilityService::class.java)
        val enabled = Settings.Secure.getString(
            contentResolver,
            Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES
        ) ?: return false
        return enabled.split(':').any {
            it.equals(component.flattenToString(), ignoreCase = true) ||
                it.equals(component.flattenToShortString(), ignoreCase = true)
        }
    }

    private fun requestProjection(showHint: Boolean) {
        if (!isAccessibilityEnabled()) {
            Toast.makeText(this, R.string.toast_enable_accessibility_first, Toast.LENGTH_LONG).show()
            return
        }
        showHintAfterStart = showHint
        val manager = getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
        projectionLauncher.launch(manager.createScreenCaptureIntent())
    }

    /** يفتح نافذة التحديد العائمة فوق اللعبة. */
    private fun requestOverlay() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M && !Settings.canDrawOverlays(this)) {
            startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                android.net.Uri.parse("package:$packageName")))
            return
        }
        val intent = Intent(this, OverlayService::class.java).setAction(OverlayService.ACTION_SHOW)
        startService(intent)
    }

    // ------------------------------------------------------------------ القوالب

    private fun refreshTemplates() {
        templatesContainer.removeAllViews()
        val files = TemplateStore.list(this)
        templatesEmpty.visibility = if (files.isEmpty()) View.VISIBLE else View.GONE

        files.forEachIndexed { index, file ->
            val row = layoutInflater.inflate(R.layout.item_template, templatesContainer, false)
            val image = row.findViewById<ImageView>(R.id.template_image)
            val info = row.findViewById<TextView>(R.id.template_info)
            val delete = row.findViewById<View>(R.id.template_delete)

            val bitmap = BitmapFactory.decodeFile(file.absolutePath)
            if (bitmap != null) {
                image.setImageBitmap(bitmap)
                info.text = getString(R.string.template_info_fmt, index + 1, bitmap.width, bitmap.height)
            } else {
                info.text = file.name
            }
            delete.setOnClickListener { confirmDelete(file) }
            templatesContainer.addView(row)
        }
    }

    private fun confirmDelete(file: File) {
        val dialog = MaterialAlertDialogBuilder(this)
            .setTitle(R.string.delete_title)
            .setMessage(R.string.delete_message)
            .setPositiveButton(R.string.btn_delete) { _, _ ->
                TemplateStore.delete(file)
                refreshTemplates()
            }
            .setNegativeButton(R.string.btn_cancel, null)
            .create()
        dialog.setOnShowListener {
            dialog.window?.decorView?.layoutDirection = View.LAYOUT_DIRECTION_RTL
        }
        dialog.show()
    }

    // ------------------------------------------------------------------ الإعدادات

    private fun bindSlider(
        slider: Slider,
        label: TextView,
        formatRes: Int,
        current: Int,
        onChange: (Int) -> Unit
    ) {
        val clamped = current.toFloat().coerceIn(slider.valueFrom, slider.valueTo)
        slider.value = clamped
        label.text = getString(formatRes, clamped.toInt())
        slider.addOnChangeListener { _, value, fromUser ->
            label.text = getString(formatRes, value.toInt())
            if (fromUser) onChange(value.toInt())
        }
    }

    private companion object {
        const val STATUS_REFRESH_MS = 1000L
    }
}
