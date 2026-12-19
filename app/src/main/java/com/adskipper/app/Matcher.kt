package com.adskipper.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import org.opencv.android.Utils
import org.opencv.core.Core
import org.opencv.core.Mat
import org.opencv.imgproc.Imgproc

/**
 * مطابقة القوالب (template matching) بواسطة OpenCV على صورة رمادية.
 * يُستخدم من خيط الفحص فقط.
 */
class Matcher {

    private class Template(val name: String, val gray: Mat)

    class Hit(val x: Float, val y: Float, val score: Double, val name: String)

    private val templates = mutableListOf<Template>()
    private var signature = ""

    /** يعيد تحميل القوالب من التخزين إذا تغيّرت. */
    fun reload(context: Context) {
        val current = TemplateStore.signature(context)
        if (current == signature) return
        release()
        signature = current
        for (file in TemplateStore.list(context)) {
            val bmp = BitmapFactory.decodeFile(file.absolutePath) ?: continue
            val rgba = Mat()
            Utils.bitmapToMat(bmp, rgba)
            bmp.recycle()
            val gray = Mat()
            Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
            rgba.release()
            templates.add(Template(file.name, gray))
        }
    }

    /**
     * يبحث عن أفضل تطابق بين كل القوالب والصورة.
     * @param threshold الحد الأدنى للتطابق بين 0 و 1.
     * @return إحداثيات مركز أفضل تطابق أو null إن لم يوجد.
     */
    fun find(frame: Bitmap, threshold: Double): Hit? {
        if (templates.isEmpty()) return null

        val rgba = Mat()
        Utils.bitmapToMat(frame, rgba)
        val gray = Mat()
        Imgproc.cvtColor(rgba, gray, Imgproc.COLOR_RGBA2GRAY)
        rgba.release()

        val result = Mat()
        var best: Hit? = null
        try {
            for (t in templates) {
                val tpl = t.gray
                if (tpl.cols() > gray.cols() || tpl.rows() > gray.rows()) continue
                Imgproc.matchTemplate(gray, tpl, result, Imgproc.TM_CCOEFF_NORMED)
                Core.patchNaNs(result, 0.0)
                val mm = Core.minMaxLoc(result)
                val current = best
                if (mm.maxVal >= threshold && (current == null || mm.maxVal > current.score)) {
                    best = Hit(
                        (mm.maxLoc.x + tpl.cols() / 2.0).toFloat(),
                        (mm.maxLoc.y + tpl.rows() / 2.0).toFloat(),
                        mm.maxVal,
                        t.name
                    )
                }
            }
        } finally {
            gray.release()
            result.release()
        }
        return best
    }

    fun release() {
        for (t in templates) t.gray.release()
        templates.clear()
        signature = ""
    }
}
