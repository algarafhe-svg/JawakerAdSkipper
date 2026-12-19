package com.adskipper.app
import android.app.Activity
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.media.projection.MediaProjectionManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.ImageView
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import com.google.android.material.button.MaterialButton
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class MainActivity : AppCompatActivity() {
 private lateinit var status:TextView
 private lateinit var list:LinearLayout
 private lateinit var empty:TextView
 private var cropAfterStart=false
 private val projection=registerForActivityResult(ActivityResultContracts.StartActivityForResult()){ r ->
  val data=r.data
  if(r.resultCode==Activity.RESULT_OK && data!=null){
   val i=Intent(this,ScreenCaptureService::class.java).setAction(ScreenCaptureService.ACTION_START)
    .putExtra(ScreenCaptureService.EXTRA_RESULT_CODE,r.resultCode).putExtra(ScreenCaptureService.EXTRA_DATA,data)
   ContextCompat.startForegroundService(this,i)
   startService(Intent(this,FloatingBubbleService::class.java))
   if(cropAfterStart){cropAfterStart=false;status.postDelayed({showCrop()},900)}
  }else{cropAfterStart=false;toast("لم يتم السماح بالتقاط الشاشة.")}
 }
 private val exporter=registerForActivityResult(ActivityResultContracts.CreateDocument("application/zip")){u->if(u!=null) exportZip(u)}
 private val importer=registerForActivityResult(ActivityResultContracts.OpenDocument()){u->if(u!=null) importZip(u)}
 override fun onCreate(savedInstanceState:Bundle?){super.onCreate(savedInstanceState);setContentView(R.layout.activity_main)
  status=findViewById(R.id.capture_status);list=findViewById(R.id.templates_container);empty=findViewById(R.id.templates_empty)
  findViewById<MaterialButton>(R.id.btn_toggle).setOnClickListener{
   if(AppState.captureRunning){stopService(Intent(this,ScreenCaptureService::class.java));stopService(Intent(this,FloatingBubbleService::class.java));AppState.captureRunning=false;refreshStatus()}
   else requestCapture(false)
  }
  findViewById<MaterialButton>(R.id.btn_capture_template).setOnClickListener{if(AppState.captureRunning)showCrop() else requestCapture(true)}
  findViewById<MaterialButton>(R.id.btn_export).setOnClickListener{exporter.launch("ImageTemplates.zip")}
  findViewById<MaterialButton>(R.id.btn_import).setOnClickListener{importer.launch(arrayOf("application/zip","application/x-zip-compressed","*/*"))}
 }
 override fun onResume(){super.onResume();refreshStatus();refreshTemplates()}
 private fun requestCapture(crop:Boolean){
  if(android.os.Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(this)){startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")));toast("اسمح بالظهور فوق التطبيقات ثم اضغط بدء.");return}
  cropAfterStart=crop
  val m=getSystemService(Context.MEDIA_PROJECTION_SERVICE) as MediaProjectionManager
  projection.launch(m.createScreenCaptureIntent())
 }
 private fun showCrop(){
  if(android.os.Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(this)){startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION,Uri.parse("package:$packageName")));return}
  startService(Intent(this,OverlayService::class.java).setAction(OverlayService.ACTION_SHOW))
 }
 private fun refreshStatus(){val on=AppState.captureRunning;status.text=if(on)"التقاط الشاشة يعمل — الزر العائم جاهز" else "التقاط الشاشة متوقف";findViewById<MaterialButton>(R.id.btn_toggle).text=if(on)"إيقاف" else "تشغيل الزر العائم"}
 private fun refreshTemplates(){
  list.removeAllViews();val files=TemplateStore.list(this);empty.visibility=if(files.isEmpty())View.VISIBLE else View.GONE
  files.forEachIndexed{n,f->
   val row=layoutInflater.inflate(R.layout.item_template,list,false);val img=row.findViewById<ImageView>(R.id.template_image);val info=row.findViewById<TextView>(R.id.template_info)
   val bmp=BitmapFactory.decodeFile(f.absolutePath);if(bmp!=null){img.setImageBitmap(bmp);info.text="قالب ${n+1} — ${bmp.width} × ${bmp.height}";bmp.recycle()}else info.text=f.name
   row.findViewById<View>(R.id.template_delete).setOnClickListener{TemplateStore.delete(f);refreshTemplates()};list.addView(row)
  }
 }
 private fun exportZip(uri:Uri){try{
  val files=TemplateStore.list(this);contentResolver.openOutputStream(uri)?.use{raw->ZipOutputStream(BufferedOutputStream(raw)).use{z->files.forEach{f->z.putNextEntry(ZipEntry(f.name));f.inputStream().use{it.copyTo(z)};z.closeEntry()}}}?:error("تعذّر فتح ملف التصدير")
  toast("تم تصدير ${files.size} قالب. اختر مجلد MuMu المشترك ليظهر الملف على Windows.")
 }catch(e:Exception){toast("فشل التصدير: ${e.message}")}}
 private fun importZip(uri:Uri){try{
  var count=0;contentResolver.openInputStream(uri)?.use{raw->ZipInputStream(BufferedInputStream(raw)).use{z->var e=z.nextEntry
   while(e!=null){val name=e.name.substringAfterLast('/').take(100)
    if(!e.isDirectory&&name.endsWith(".png",true)&&!name.contains("..")){val b=z.readBytes()
     if(b.size in 8..20000000&&b[0]==0x89.toByte()&&b[1]==0x50.toByte()&&b[2]==0x4E.toByte()&&b[3]==0x47.toByte()){TemplateStore.importBytes(this,name,b);count++}}
    z.closeEntry();e=z.nextEntry
   }
  }}?:error("تعذّر فتح ملف الاستيراد")
  refreshTemplates();toast("تم استيراد $count قالب.")
 }catch(e:Exception){toast("فشل الاستيراد: ${e.message}")}}
 private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_LONG).show()
}