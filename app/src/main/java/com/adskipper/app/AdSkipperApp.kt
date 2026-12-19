package com.adskipper.app

import android.app.Activity
import android.app.Application
import android.os.Bundle

/**
 * يتتبع ظهور واجهة التطبيق. أثناء ظهور واجهتنا يتوقف الفحص التلقائي
 * حتى لا يضغط على زر ظاهر داخل صورة معروضة في شاشات التطبيق نفسه.
 */
class AdSkipperApp : Application() {

    override fun onCreate() {
        super.onCreate()
        registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            private var startedCount = 0

            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {}

            override fun onActivityStarted(activity: Activity) {
                startedCount++
                AppState.uiVisible = true
            }

            override fun onActivityResumed(activity: Activity) {}

            override fun onActivityPaused(activity: Activity) {}

            override fun onActivityStopped(activity: Activity) {
                startedCount = (startedCount - 1).coerceAtLeast(0)
                AppState.uiVisible = startedCount > 0
            }

            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) {}

            override fun onActivityDestroyed(activity: Activity) {}
        })
    }
}
