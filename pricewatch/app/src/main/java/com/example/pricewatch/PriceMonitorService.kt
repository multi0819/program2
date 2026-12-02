package com.example.pricewatch
import android.app.*
import android.content.Intent
import android.os.*
import org.json.*
import java.net.URL
import java.util.concurrent.Executors
class PriceMonitorService:Service(){
 private val worker=Executors.newSingleThreadExecutor()
 private val handler=Handler(Looper.getMainLooper())
 private var running=false
 private val tick=object:Runnable{override fun run(){if(!running)return;worker.execute{scan()};handler.postDelayed(this,60_000)}}
 override fun onCreate(){super.onCreate();createChannels()}
 override fun onStartCommand(intent:Intent?,flags:Int,startId:Int):Int{
  if(intent?.action=="STOP"){stopSelf();return START_NOT_STICKY}
  startForeground(7001,ongoing("감시 준비 중"))
  if(!running){running=true;worker.execute{scan()};handler.postDelayed(tick,60_000)}
  return START_STICKY
 }
 private fun scan(){
  val prefs=getSharedPreferences("watch",0)
  val arr=try{JSONArray(prefs.getString("items","[]"))}catch(_:Exception){JSONArray()}
  var count=0
  for(i in 0 until arr.length()){
   val o=arr.optJSONObject(i)?:continue
   if(!o.optBoolean("active",true))continue
   count++;val code=o.optString("code");val now=quote(code)?:continue
   val target=o.optInt("target");val above=o.optBoolean("above");val hit=if(above)now>=target else now<=target
   if(hit&&!o.optBoolean("alerted")){
    val n=Notification.Builder(this,"price_alert").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("주가 조건 도달").setContentText("${o.optString("name")} 현재 ${now}원 / 기준 ${target}원").setAutoCancel(true).build()
    getSystemService(NotificationManager::class.java).notify(code.hashCode(),n);o.put("alerted",true)
   }else if(!hit&&o.optBoolean("alerted"))o.put("alerted",false)
  }
  prefs.edit().putString("items",arr.toString()).apply()
  handler.post{if(running)getSystemService(NotificationManager::class.java).notify(7001,ongoing(if(count==0)"감시 종목 없음" else "백그라운드 감시 중 · ${count}개 · 60초 간격"))}
 }
 private fun quote(code:String):Int?=try{val j=JSONObject(URL("https://polling.finance.naver.com/api/realtime/domestic/stock/$code").readText());val d=j.optJSONObject("datas")?:j.optJSONArray("datas")?.optJSONObject(0);(d?.optString("closePrice")?:d?.optString("nv"))?.replace(",","")?.toIntOrNull()}catch(_:Exception){null}
 private fun createChannels(){if(Build.VERSION.SDK_INT>=26){val m=getSystemService(NotificationManager::class.java);m.createNotificationChannel(NotificationChannel("price_alert","주가 도달 알림",NotificationManager.IMPORTANCE_HIGH));m.createNotificationChannel(NotificationChannel("price_service","주가 감시 서비스",NotificationManager.IMPORTANCE_LOW))}}
 private fun ongoing(s:String)=Notification.Builder(this,"price_service").setSmallIcon(android.R.drawable.ic_menu_view).setContentTitle("주가 감시 실행 중").setContentText(s).setOngoing(true).build()
 override fun onDestroy(){running=false;handler.removeCallbacks(tick);worker.shutdown();super.onDestroy()}
 override fun onBind(intent:Intent?)=null
}