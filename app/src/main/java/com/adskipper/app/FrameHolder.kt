package com.adskipper.app

import android.graphics.Bitmap

/**
 * آخر لقطة شاشة محفوظة، مع حماية الصورة التي تعرضها نافذة القص من إعادة التدوير.
 */
object FrameHolder {

    private val lock = Any()

    @Volatile
    private var bitmap: Bitmap? = null

    @Volatile
    private var pinned: Bitmap? = null

    fun publish(next: Bitmap?) {
        synchronized(lock) {
            val previous = bitmap
            bitmap = next
            if (previous != null && previous !== pinned && previous !== next && !previous.isRecycled) {
                previous.recycle()
            }
        }
    }

    fun current(): Bitmap? = synchronized(lock) {
        bitmap?.takeUnless { it.isRecycled }
    }

    /** يثبّت آخر صورة ويعيدها داخل قفل واحد لتفادي إعادة تدويرها بين current() و pin(). */
    fun pinCurrent(): Bitmap? = synchronized(lock) {
        val current = bitmap?.takeUnless { it.isRecycled } ?: return@synchronized null
        pinned = current
        current
    }

    fun pin(value: Bitmap?) {
        synchronized(lock) {
            if (value != null && !value.isRecycled) pinned = value
        }
    }

    fun unpin() {
        synchronized(lock) {
            val previousPinned = pinned
            pinned = null
            if (previousPinned != null && previousPinned !== bitmap && !previousPinned.isRecycled) {
                previousPinned.recycle()
            }
        }
    }

    fun clear() {
        synchronized(lock) {
            val current = bitmap
            val protected = pinned
            bitmap = null
            pinned = null
            if (current != null && !current.isRecycled) current.recycle()
            if (protected != null && protected !== current && !protected.isRecycled) protected.recycle()
        }
    }
}
