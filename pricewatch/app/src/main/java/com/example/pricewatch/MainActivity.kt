package com.example.pricewatch

import android.app.*
import android.os.*
import android.content.*
import android.content.pm.PackageManager
import android.graphics.Color
import android.view.*
import android.view.inputmethod.InputMethodManager
import android.widget.*
import org.json.*
import java.net.URL
import java.net.URLEncoder
import java.util.concurrent.Executors

data class Watch(val name:String,val code:String,val target:Int,val above:Boolean,var active:Boolean=true,var alerted:Boolean=false)
class MainActivity:Activity(){
 private val worker=Executors.newSingleThreadExecutor()
 private val watches=mutableListOf<Watch>()
 private lateinit var items:LinearLayout
 private lateinit var status:TextView
 private var chosenName=""; private var chosenCode=""
 private val handler=Handler(Looper.getMainLooper())
 private val poll=object:Runnable{override fun run(){checkAll();handler.postDelayed(this,60000)}}
 override fun onCreate(saved:Bundle?){super.onCreate(saved);load();channel()
  if(Build.VERSION.SDK_INT>=33&&checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)requestPermissions(arrayOf(android.Manifest.permission.POST_NOTIFICATIONS),9)
  val root=LinearLayout(this).apply{orientation=1;setPadding(18,18,18,18);setBackgroundColor(Color.rgb(245,247,250))}
  root.addView(TextView(this).apply{text="주가 감시 알림";textSize=25f;setTextColor(Color.rgb(20,35,60))})
  val query=EditText(this).apply{hint="종목명 또는 종목코드";singleLine=true};root.addView(query)
  root.addView(Button(this).apply{text="종목 검색";setOnClickListener{search(query.text.toString().trim())}})
  status=TextView(this).apply{text="종목을 검색하고 선택하세요.";setPadding(0,12,0,12)};root.addView(status)
  val row=LinearLayout(this).apply{orientation=0}
  val price=EditText(this).apply{hint="감시가격";inputType=2}
  val direction=Spinner(this).apply{adapter=ArrayAdapter(this@MainActivity,android.R.layout.simple_spinner_dropdown_item,listOf("이하","이상"))}
  row.addView(price,LinearLayout.LayoutParams(0,-2,2f));row.addView(direction,LinearLayout.LayoutParams(0,-2,1f))
  row.addView(Button(this).apply{text="등록";setOnClickListener{
   val p=price.text.toString().toIntOrNull()
   if(chosenCode.isBlank()||p==null||p<=0){toast("종목 선택과 감시가격을 확인하세요");return@setOnClickListener}
   watches.add(Watch(chosenName,chosenCode,p,direction.selectedItemPosition==1));save();render();price.text.clear()
  }},LinearLayout.LayoutParams(0,-2,1f));root.addView(row)
  root.addView(Button(this).apply{text="현재가 확인";setOnClickListener{checkAll()}})
  val sc=ScrollView(this);items=LinearLayout(this).apply{orientation=1};sc.addView(items);root.addView(sc,LinearLayout.LayoutParams(-1,0,1f))
  setContentView(root);render();startMonitorService()
 }
 private fun startMonitorService(){try{val i=Intent(this,PriceMonitorService::class.java);if(Build.VERSION.SDK_INT>=26)startForegroundService(i)else startService(i)}catch(e:Exception){toast("백그라und 감시 시작 실패")}}
 private fun search(q:String){if(q.isBlank())return;status.text="검색 중…"
  worker.execute{try{
   val u="https://ac.finance.naver.com/ac?q="+URLEncoder.encode(q,"UTF-8")+"&q_enc=utf-8&st=1&r_format=json&r_enc=utf-8&r_unicode=0&t_koreng=1"
   val j=JSONObject(URL(u).readText());val a=j.optJSONArray("items")?.optJSONArray(0)?:JSONArray()
   val opts=mutableListOf<Pair<String,String>>()
   for(i in 0 until a.length()){val x=a.optJSONArray(i)?:continue;if(x.length()>1){val n=x.optString(0);val c=x.optString(1).replace(Regex("\\D"),"");if(c.length==6)opts.add(n to c)}}
   runOnUiThread{if(opts.isEmpty()){status.text="검색 결과가 없습니다.";return@runOnUiThread}
    AlertDialog.Builder(this).setTitle("종목 선택").setItems(opts.map{"${it.first} (${it.second})"}.toTypedArray()){_,i->chosenName=opts[i].first;chosenCode=opts[i].second;status.text="선택: $chosenName ($chosenCode)"}.show()
   }
  }catch(e:Exception){runOnUiThread{status.text="검색 실패: 네트워크/API 응답을 확인하세요."}}}
 }
 private fun quote(code:String):Int?{return try{
  val j=JSONObject(URL("https://polling.finance.naver.com/api/realtime/domestic/stock/$code").readText())
  val d=j.optJSONObject("datas")?:j.optJSONArray("datas")?.optJSONObject(0)
  val raw=d?.optString("closePrice")?:d?.optString("nv")
  raw?.replace(",","")?.toIntOrNull()
 }catch(_:Exception){null}}
 private fun checkAll(){if(watches.none{it.active})return
  worker.execute{val hits=mutableListOf<Pair<Watch,Int>>()
   watches.filter{it.active}.forEach{w->val now=quote(w.code);if(now!=null&&((w.above&&now>=w.target)||(!w.above&&now<=w.target))&&!w.alerted){w.alerted=true;hits.add(w to now)}}
   runOnUiThread{save();render();hits.forEach{notify(it.first,it.second)};if(hits.isEmpty())status.text="조회 완료 · ${java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.KOREA).format(java.util.Date())}"}
  }
 }
 private fun render(){items.removeAllViews();watches.forEachIndexed{idx,w->
  val row=LinearLayout(this).apply{orientation=1;setPadding(10,12,10,12)}
  row.addView(TextView(this).apply{text="${w.name} (${w.code}) · ${if(w.above)"이상" else "이하"} ${w.target}원";textSize=17f})
  val actions=LinearLayout(this)
  actions.addView(Button(this).apply{text=if(w.active)"감시중" else "중지";setOnClickListener{w.active=!w.active;w.alerted=false;save();render()}})
  actions.addView(Button(this).apply{text="수정";setOnClickListener{val e=EditText(this@MainActivity).apply{inputType=2;setText(w.target.toString())};AlertDialog.Builder(this@MainActivity).setTitle("감시가격 수정").setView(e).setPositiveButton("저장"){_,_->e.text.toString().toIntOrNull()?.let{watches[idx]=w.copy(target=it,alerted=false);save();render()}}.setNegativeButton("취소",null).show()}})
  actions.addView(Button(this).apply{text="삭제";setOnClickListener{watches.removeAt(idx);save();render()}})
  row.addView(actions);items.addView(row);items.addView(View(this).apply{setBackgroundColor(0xffdddddd.toInt());layoutParams=LinearLayout.LayoutParams(-1,1)})
 }}
 private fun save(){val a=JSONArray();watches.forEach{a.put(JSONObject().put("name",it.name).put("code",it.code).put("target",it.target).put("above",it.above).put("active",it.active).put("alerted",it.alerted))};getSharedPreferences("watch",0).edit().putString("items",a.toString()).apply()}
 private fun load(){try{val a=JSONArray(getSharedPreferences("watch",0).getString("items","[]"));for(i in 0 until a.length()){val o=a.getJSONObject(i);watches.add(Watch(o.getString("name"),o.getString("code"),o.getInt("target"),o.getBoolean("above"),o.optBoolean("active",true),o.optBoolean("alerted",false)))}}catch(_:Exception){}}
 private fun channel(){if(Build.VERSION.SDK_INT>=26){val c=NotificationChannel("price","주가 알림",NotificationManager.IMPORTANCE_HIGH);getSystemService(NotificationManager::class.java).createNotificationChannel(c)}}
 private fun notify(w:Watch,now:Int){val n=Notification.Builder(this,"price").setSmallIcon(android.R.drawable.ic_dialog_info).setContentTitle("주가 조건 도달").setContentText("${w.name}: 현재 ${now}원 / 기준 ${w.target}원").setAutoCancel(true).build();getSystemService(NotificationManager::class.java).notify(w.code.hashCode(),n)}
 private fun toast(s:String)=Toast.makeText(this,s,Toast.LENGTH_SHORT).show()
 override fun onDestroy(){handler.removeCallbacks(poll);worker.shutdown();super.onDestroy()}
}
