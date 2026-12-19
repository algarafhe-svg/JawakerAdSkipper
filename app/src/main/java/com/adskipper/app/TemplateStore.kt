package com.adskipper.app

import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream

/** تخزين صور القوالب (PNG) داخل مجلد التطبيق الخاص. */
object TemplateStore {

    private fun dir(context: Context): File {
        val d = File(context.filesDir, "templates")
        if (!d.exists()) d.mkdirs()
        return d
    }

    fun list(context: Context): List<File> {
        val files = dir(context).listFiles { f -> f.isFile && f.extension.equals("png", ignoreCase = true) }
        return files?.sortedBy { it.name } ?: emptyList()
    }

    /** يحفظ الصورة كقالب جديد ويعيد الملف. */
    fun save(context: Context, bitmap: Bitmap): File {
        val file = File(dir(context), "tpl_${System.currentTimeMillis()}.png")
        FileOutputStream(file).use { out ->
            bitmap.compress(Bitmap.CompressFormat.PNG, 100, out)
        }
        return file
    }

    fun delete(file: File) {
        file.delete()
    }

    /** بصمة تتغير عند إضافة أو حذف أي قالب، لإعادة تحميل القوالب في المطابِق. */
    fun signature(context: Context): String =
        list(context).joinToString("|") { "${it.name}:${it.length()}:${it.lastModified()}" }

}
