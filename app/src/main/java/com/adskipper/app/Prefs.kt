package com.adskipper.app

import android.content.Context
import android.content.SharedPreferences

class Prefs(context: Context) {

    private val sp: SharedPreferences =
        context.applicationContext.getSharedPreferences(FILE_NAME, Context.MODE_PRIVATE)

    /** دقة المطابقة بالنسبة المئوية (50 – 99). */
    var threshold: Int
        get() = sp.getInt(KEY_THRESHOLD, 85)
        set(value) {
            sp.edit().putInt(KEY_THRESHOLD, value).apply()
        }

    /** الفاصل بين كل فحص وآخر بالملّي ثانية. */
    var scanIntervalMs: Int
        get() = sp.getInt(KEY_INTERVAL, 800)
        set(value) {
            sp.edit().putInt(KEY_INTERVAL, value).apply()
        }

    /** مدة الانتظار بعد كل ضغطة بالملّي ثانية. */
    var cooldownMs: Int
        get() = sp.getInt(KEY_COOLDOWN, 2000)
        set(value) {
            sp.edit().putInt(KEY_COOLDOWN, value).apply()
        }

    private companion object {
        const val FILE_NAME = "adskipper_prefs"
        const val KEY_THRESHOLD = "threshold"
        const val KEY_INTERVAL = "scan_interval_ms"
        const val KEY_COOLDOWN = "cooldown_ms"
    }
}
