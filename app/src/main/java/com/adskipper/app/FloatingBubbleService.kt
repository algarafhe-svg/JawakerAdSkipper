package com.adskipper.app
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.PixelFormat
import android.os.Build
import android.os.IBinder
import android.provider.Settings
import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.WindowManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import android.widget.Toast

class FloatingBubbleService:Service(){
 private lateinit var wm:WindowManager
 private lateinit var bubble:TextView
 private var menu:LinearLayout?=null
 private var bp:WindowManager.LayoutParams?=null
 private var menuAdded=false
 private var added=false
 private var dx=0f;private var dy=0f;private var sx=0;private var sy=0;private var moved=false
 override fun onBind(intent:Intent?):IBinder?=null
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{if(!added)show();return START_STICKY}
 override fun onDestroy(){hideMenu();if(added)try{wm.removeView(bubble)}catch(_:Exception){};added=false;super.onDestroy()}
 private fun show(){
  if(Build.VERSION.SDK_INT>=23&&!Settings.canDrawOverlays(this)){Toast.makeText(this,"اسمح بالظهور فوق التطبيقات أولاً.",Toast.LENGTH_LONG).show();stopSelf();return}
  wm=getSystemService(Context.WINDOW_SERVICE) as WindowManager
  bubble=TextView(this).apply{text="◎";textSize=25f;gravity=Gravity.CENTER;setTextColor(-1);setBackgroundColor(0xDD1565C0.toInt());elevation=8f;setOnTouchListener(touch)}
  val type=if(Build.VERSION.SDK_INT>=26)WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
  val size=(48*resources.displayMetrics.density).toInt()
  bp=WindowManager.LayoutParams(size,size,type,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT).apply{gravity=Gravity.TOP or Gravity.START;x=12;y=180}
  try{wm.addView(bubble,bp);added=true}catch(_:Exception){stopSelf()}
 }
 private val touch=View.OnTouchListener{v,e->val p=bp?:return@OnTouchListener false
  when(e.actionMasked){
   MotionEvent.ACTION_DOWN->{dx=e.rawX;dy=e.rawY;sx=p.x;sy=p.y;moved=false;true}
   MotionEvent.ACTION_MOVE->{val x=e.rawX-dx;val y=e.rawY-dy;if(kotlin.math.abs(x)>7||kotlin.math.abs(y)>7)moved=true;if(moved){p.x=sx+x.toInt();p.y=sy+y.toInt();try{wm.updateViewLayout(v,p)}catch(_:Exception){}};true}
   MotionEvent.ACTION_UP->{if(!moved)toggle();true}
   else->true
  }
 }
 private fun toggle(){
  if(menuAdded){hideMenu();return}
  val d=resources.displayMetrics.density
  val panel=LinearLayout(this).apply{orientation=LinearLayout.VERTICAL;setPadding((6*d).toInt(),(6*d).toInt(),(6*d).toInt(),(6*d).toInt());setBackgroundColor(0xF2222222.toInt())
   addView(Button(this@FloatingBubbleService).apply{text="تحديد صورة جديدة";setOnClickListener{startService(Intent(this@FloatingBubbleService,OverlayService::class.java).setAction(OverlayService.ACTION_SHOW));hideMenu()}},LinearLayout.LayoutParams((158*d).toInt(),(48*d).toInt()))
   addView(Button(this@FloatingBubbleService).apply{text="إغلاق القائمة";setOnClickListener{hideMenu()}},LinearLayout.LayoutParams((158*d).toInt(),(44*d).toInt()))
  }
  val type=if(Build.VERSION.SDK_INT>=26)WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY else @Suppress("DEPRECATION") WindowManager.LayoutParams.TYPE_PHONE
  val p=bp?:return
  val mp=WindowManager.LayoutParams((170*d).toInt(),WindowManager.LayoutParams.WRAP_CONTENT,type,WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE or WindowManager.LayoutParams.FLAG_NOT_TOUCH_MODAL,PixelFormat.TRANSLUCENT).apply{gravity=Gravity.TOP or Gravity.START;x=(p.x-(170*d).toInt()).coerceAtLeast(0);y=p.y}
  menu=panel
  try{wm.addView(panel,mp);menuAdded=true}catch(_:Exception){menu=null}
 }
 private fun hideMenu(){if(menuAdded&&menu!=null)try{wm.removeView(menu)}catch(_:Exception){};menuAdded=false;menu=null}
}