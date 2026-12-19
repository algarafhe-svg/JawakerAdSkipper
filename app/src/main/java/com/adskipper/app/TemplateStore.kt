package com.adskipper.app
import android.content.Context
import android.graphics.Bitmap
import java.io.File
import java.io.FileOutputStream
object TemplateStore{
 private fun dir(c:Context):File{val d=File(c.filesDir,"templates");if(!d.exists())d.mkdirs();return d}
 fun list(c:Context):List<File> = dir(c).listFiles{f->f.isFile&&f.extension.equals("png",true)}?.sortedBy{it.name}?:emptyList()
 fun save(c:Context,b:Bitmap):File{val f=File(dir(c),"tpl_${System.currentTimeMillis()}.png");FileOutputStream(f).use{b.compress(Bitmap.CompressFormat.PNG,100,it)};return f}
 fun importBytes(c:Context,name:String,bytes:ByteArray):File{val safe=name.substringAfterLast('/').replace(Regex("[^A-Za-z0-9._-]"),"_").take(90);val f=File(dir(c),"import_${System.currentTimeMillis()}_$safe");f.writeBytes(bytes);return f}
 fun delete(f:File){f.delete()}
 fun signature(c:Context):String=list(c).joinToString("|"){"${it.name}:${it.length()}:${it.lastModified()}"}
}