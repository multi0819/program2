package com.multi0819.notificationfilter;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.*;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.*;
import android.view.*;
public class MainActivity extends Activity {
 SharedPreferences prefs; TextView status,count,relayStatus,diagnostics; android.content.SharedPreferences.OnSharedPreferenceChangeListener observer; EditText words; Switch enabled;
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 TextView label(LinearLayout l,String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setPadding(0,dp(10),0,dp(8));l.addView(t);return t;}
 Button button(LinearLayout l,String s,Runnable action){Button b=new Button(this);b.setText(s);l.addView(b);b.setOnClickListener(v->action.run());return b;}
 @Override public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences("rules",MODE_PRIVATE);
 ScrollView sc=new ScrollView(this);sc.setFillViewport(true);LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(dp(24),dp(42),dp(24),dp(24));sc.addView(l);setContentView(sc);
 label(l,"알림 필터",28);label(l,"v1.1.5 · 특정 단어 알림 무음 처리",15);
 status=label(l,"",16);
 FilterService.channel(getSystemService(NotificationManager.class));
 button(l,"알림 접근 권한 설정",()->startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
 enabled=new Switch(this);enabled.setText("자동 필터 사용");enabled.setChecked(prefs.getBoolean("enabled",false));l.addView(enabled);enabled.setOnCheckedChangeListener((v,c)->prefs.edit().putBoolean("enabled",c).apply());
 label(l,"알림 방식",18);
 Switch relay=new Switch(this);relay.setText("무음 필터 + 워치 전달 모드 (필수)");relay.setChecked(prefs.getBoolean("relay",false));l.addView(relay);
 relay.setOnCheckedChangeListener((v,c)->{prefs.edit().putBoolean("relay",c).apply();if(c && android.os.Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED)requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},11);refresh();});
 relayStatus=label(l,"",14);
 button(l,"1. 카카오톡 알림 설정",()->{Intent i=new Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS);i.putExtra(Settings.EXTRA_APP_PACKAGE,"com.kakao.talk");startActivity(i);});
 button(l,"2. 알림 필터 소리 및 진동 설정",()->{Intent i=new Intent(Settings.ACTION_CHANNEL_NOTIFICATION_SETTINGS);i.putExtra(Settings.EXTRA_APP_PACKAGE,getPackageName());i.putExtra(Settings.EXTRA_CHANNEL_ID,FilterService.CHANNEL);startActivity(i);});
 label(l,"알림음을 차단하려면 카카오톡 자체 알림 소리와 진동, 팝업을 꺼야 합니다. 알림 수신 자체는 반드시 켜 두세요. 모든 메시지 채널을 무음으로 설정하세요. Galaxy Wearable에서 카카오톡 알림 전달을 끄고 알림 필터 전달을 켜세요. 일반 메시지로 휴대폰과 워치를 테스트하세요. 모드를 끌 때는 카카오톡 소리와 워치 전달을 복원하세요.",14);
 label(l,"알림 제외 톡방 (한 줄에 하나씩)",18);
 EditText rooms=new EditText(this);rooms.setGravity(Gravity.TOP);rooms.setMinLines(3);rooms.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);rooms.setHint("제외할 톡방 이름");rooms.setText(prefs.getString("excludedRooms",""));l.addView(rooms);
 rooms.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){} public void onTextChanged(CharSequence s,int a,int b,int c){prefs.edit().putString("excludedRooms",s.toString()).apply();} public void afterTextChanged(android.text.Editable e){}});
 button(l,"최근 수신 톡방에서 선택",()->{
  String history=prefs.getString("verifiedRooms","");
  if(history.isEmpty()){Toast.makeText(this,"카카오톡이 실제 톡방 이름을 제공한 알림이 없습니다",Toast.LENGTH_SHORT).show();return;}
  String[] names=history.split("\\r?\\n");
  new android.app.AlertDialog.Builder(this).setTitle("알림을 제외할 톡방 선택").setItems(names,(d,i)->{
   java.util.LinkedHashSet<String> selected=new java.util.LinkedHashSet<>();
   for(String line:rooms.getText().toString().split("\\r?\\n"))if(!line.trim().isEmpty())selected.add(line.trim());
   selected.add(names[i]);rooms.setText(android.text.TextUtils.join("\n",selected));
  }).setNegativeButton("취소",null).show();
 });
 label(l,"등록한 톡방은 모든 메시지 알림을 제외합니다. 이름은 카카오톡이 알림에 제공한 제목과 일치해야 합니다. 작성자 이름은 톡방 목록에 넣지 않습니다. 카카오톡이 실제 톡방 이름을 제공하지 않으면 해당 방은 선택할 수 없습니다. 차단 문구 뒤 30초 이내 같은 알림 식별자와 작성자의 사진은 관련 사진으로 추정하여 차단합니다.",14);
 label(l,"차단 단어 (한 줄에 하나씩)",18);
 words=new EditText(this);words.setGravity(Gravity.TOP);words.setMinLines(5);words.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);words.setHint("광고\n이벤트\n수신거부");words.setText(prefs.getString("keywords",""));l.addView(words);
 words.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int a,int c,int f){} public void onTextChanged(CharSequence s,int a,int b,int c){prefs.edit().putString("keywords",s.toString()).apply();} public void afterTextChanged(android.text.Editable e){}});
 button(l,"차단 단어 저장",()->{prefs.edit().putString("keywords",words.getText().toString()).apply();Toast.makeText(this,"저장했습니다",Toast.LENGTH_SHORT).show();});
 button(l,"설정 백업 파일 저장",()->{Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");i.putExtra(Intent.EXTRA_TITLE,"NotificationFilter-settings.json");startActivityForResult(i,41);});
 button(l,"설정 백업 파일 복원",()->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT);i.addCategory(Intent.CATEGORY_OPENABLE);i.setType("application/json");startActivityForResult(i,42);});
 button(l,"3. 일반 알림 소리 테스트",()->{NotificationManager nm=getSystemService(NotificationManager.class);if(!nm.areNotificationsEnabled()){Toast.makeText(this,"알림 권한을 허용하세요",Toast.LENGTH_LONG).show();return;}android.app.Notification n=new android.app.Notification.Builder(this,FilterService.CHANNEL).setSmallIcon(android.R.drawable.ic_dialog_email).setContentTitle("알림 필터 테스트").setContentText("일반 메시지 알림 소리 및 워치 전달 확인").setAutoCancel(true).build();nm.notify(9001,n);});
 count=label(l,"",16);diagnostics=label(l,"",14);
 Switch debug=new Switch(this);debug.setText("진단용 수신 문구 표시 (기기 내 저장)");debug.setChecked(prefs.getBoolean("debugPreview",false));l.addView(debug);debug.setOnCheckedChangeListener((v,c)->{SharedPreferences.Editor ed=prefs.edit().putBoolean("debugPreview",c);if(!c)ed.remove("lastPreview");ed.apply();refresh();});button(l,"차단 횟수 초기화",()->{prefs.edit().putInt("count",0).apply();refresh();});
 label(l,"메시지는 삭제하지 않습니다. 기본 모드에서는 소리나 진동이 먼저 발생할 수 있습니다. 전달 모드의 답장 및 사진은 기기와 카카오톡 버전에 따라 제한됩니다. 한 알림에 여러 메시지가 묶이면 함께 제거될 수 있습니다. 알림 내용은 서버로 전송하지 않습니다. 진단 표시를 켠 경우에만 최근 수신 문구를 기기에 저장하며 끄면 지웁니다.",14);
 }
 @Override protected void onActivityResult(int request,int result,Intent data){
  super.onActivityResult(request,result,data);
  if(result!=RESULT_OK || data==null || data.getData()==null)return;
  try{
   if(request==41){
    org.json.JSONObject j=new org.json.JSONObject();
    j.put("keywords",prefs.getString("keywords",""));j.put("excludedRooms",prefs.getString("excludedRooms",""));
    j.put("enabled",prefs.getBoolean("enabled",false));j.put("relay",prefs.getBoolean("relay",false));
    try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData())){if(out==null)throw new java.io.IOException();out.write(j.toString(2).getBytes(java.nio.charset.StandardCharsets.UTF_8));}
    Toast.makeText(this,"설정 백업 완료",Toast.LENGTH_SHORT).show();
   }else if(request==42){
    java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
    try(java.io.InputStream in=getContentResolver().openInputStream(data.getData())){if(in==null)throw new java.io.IOException();byte[] buf=new byte[4096];int n;while((n=in.read(buf))!=-1){out.write(buf,0,n);if(out.size()>262144)throw new java.io.IOException("파일 크기 초과");}}
    org.json.JSONObject j=new org.json.JSONObject(out.toString("UTF-8"));
    if(!j.has("keywords") || !j.has("excludedRooms"))throw new org.json.JSONException("백업 형식 오류");
    prefs.edit().putString("keywords",j.getString("keywords")).putString("excludedRooms",j.getString("excludedRooms")).putBoolean("enabled",j.optBoolean("enabled",false)).putBoolean("relay",j.optBoolean("relay",false)).apply();
    recreate();
   }
  }catch(Exception ex){Toast.makeText(this,"설정 파일 처리 실패",Toast.LENGTH_LONG).show();}
 }
 String stamp(String key){long t=prefs.getLong(key,0);return t==0?"없음":java.text.DateFormat.getDateTimeInstance().format(new java.util.Date(t));}
 void refresh(){NotificationManager nm=getSystemService(NotificationManager.class);boolean ok=nm.isNotificationListenerAccessGranted(new ComponentName(this,FilterService.class));status.setText(ok?"알림 접근 권한: 허용됨":"알림 접근 권한: 필요");count.setText("누적 차단 횟수: "+prefs.getInt("count",0));if(diagnostics!=null)diagnostics.setText("최근 카톡 감지: "+stamp("lastReceived")+"\n최근 차단 단어: "+prefs.getString("lastMatchedWord","없음")+"\n최근 차단: "+stamp("lastBlocked")+"\n최근 일반 알림 전달: "+stamp("lastForwarded")+"\n최근 전달 실패: "+stamp("lastFailure")+"\n최근 톡방: "+prefs.getString("lastRoom","없음")+"\n최근 판정: "+prefs.getString("lastDecision","없음")+(prefs.getBoolean("debugPreview",false)?"\n실제 수신 문구:\n"+prefs.getString("lastPreview","없음"):""));if(relayStatus!=null)relayStatus.setText(prefs.getBoolean("relay",false)?(nm.areNotificationsEnabled()?"전달 모드 켜짐 · 카카오톡 무음 및 워치 설정 확인 필요":"전달 모드: 알림 권한 필요"):"기본 모드 · 원본 알림 유지");}
 @Override protected void onResume(){super.onResume();observer=(p,k)->runOnUiThread(()->refresh());prefs.registerOnSharedPreferenceChangeListener(observer);refresh();}
 @Override protected void onPause(){if(observer!=null)prefs.unregisterOnSharedPreferenceChangeListener(observer);super.onPause();}
}