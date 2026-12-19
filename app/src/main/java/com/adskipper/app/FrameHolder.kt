package com.adskipper.app

import android.graphics.Bitmap

/**
 * آخر لقطة تم مسحها بواسطة خدمة المراقبة.
 * تُستخدم لعرضها داخل نافذة التحديد العائمة دون الحاجة لالتقاط إطار جديد، وتظل محمية من إعادة التدوير
 * بينما تعرضها نافذة التحديد عبر [pin] / [unpin].
 */
object FrameHolder {

    private val lock = Any()

    @Volatile
    private var bitmap: Bitmap? = null

    /** الصورة المثبّتة حالياً في نافذة التحديد، لا تُعاد تدويرها حتى تُطلق. */
    @Volatile
    private var pinned: Bitmap? = null

    /** يستبدل الصورة المحفوظة بإطار جديد ويعيد تدوير السابقة (ما لم تكن مثبّتة). */
    fun publish(next: Bitmap?) {
        synchronized(lock) {
            val previous = bitmap
            bitmap = next
            if (previous != null && previous != pinned) {
                previous.recycle()
            }
        }
    }

    /** آخر إطار متاح للعرض. */
    fun current(): Bitmap? = synchronized(lock) { bitmap }

    /** تثبيت الصورة بحيث لا تُعاد تدويرها بواسطة [publish]. */
    fun pin(bitmap: Bitmap?) {
        synchronized(lock) {
            pinned = bitmap
        }
    }

    /** إطلاق التثبيت للسماح بإعادة تدوير الصورة لاحقاً. */
    fun unpin() {
        synchronized(lock) {
            pinned = null
        }
    }

    fun clear() {
        synchronized(lock) {
            bitmap?.recycle()
            bitmap = null
            pinned = null
        }
    }
}
