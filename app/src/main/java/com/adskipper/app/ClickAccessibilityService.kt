package com.adskipper.app

import android.accessibilityservice.AccessibilityService
import android.accessibilityservice.GestureDescription
import android.content.Intent
import android.graphics.Path
import android.view.accessibility.AccessibilityEvent

/**
 * خدمة إمكانية الوصول: وظيفتها الوحيدة تنفيذ ضغطة (tap) عند إحداثيات معيّنة
 * عبر dispatchGesture (متاحة من أندرويد 7.0).
 */
class ClickAccessibilityService : AccessibilityService() {

    override fun onServiceConnected() {
        super.onServiceConnected()
        instance = this
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) {
        // لا حاجة لمعالجة الأحداث
    }

    override fun onInterrupt() {
        // لا شيء
    }

    override fun onUnbind(intent: Intent?): Boolean {
        if (instance === this) instance = null
        return super.onUnbind(intent)
    }

    override fun onDestroy() {
        if (instance === this) instance = null
        super.onDestroy()
    }

    /** ينفّذ ضغطة عند الإحداثيات (بالبكسل) على الشاشة. */
    fun tap(x: Float, y: Float): Boolean {
        val path = Path().apply { moveTo(x, y) }
        val stroke = GestureDescription.StrokeDescription(path, 0L, TAP_DURATION_MS)
        val gesture = GestureDescription.Builder().addStroke(stroke).build()
        return dispatchGesture(gesture, null, null)
    }

    companion object {
        @Volatile
        var instance: ClickAccessibilityService? = null

        private const val TAP_DURATION_MS = 60L
    }
}
