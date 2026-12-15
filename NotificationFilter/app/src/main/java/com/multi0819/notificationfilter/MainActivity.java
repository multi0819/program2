package com.multi0819.notificationfilter;
import android.app.Activity;
import android.app.NotificationManager;
import android.content.*;
import android.os.Bundle;
import android.provider.Settings;
import android.widget.*;
import android.view.*;
public class MainActivity extends Activity {
 SharedPreferences prefs; TextView status,count; EditText words; Switch enabled;
 int dp(int n){return Math.round(n*getResources().getDisplayMetrics().density);}
 TextView label(LinearLayout l,String s,int size){TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setPadding(0,dp(10),0,dp(8));l.addView(t);return t;}
 Button button(LinearLayout l,String s,Runnable action){Button b=new Button(this);b.setText(s);l.addView(b);b.setOnClickListener(v->action.run());return b;}
 @Override public void onCreate(Bundle b){super.onCreate(b);prefs=getSharedPreferences("rules",MODE_PRIVATE);
 ScrollView sc=new ScrollView(this);sc.setFillViewport(true);LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(dp(24),dp(42),dp(24),dp(24));sc.addView(l);setContentView(sc);
 label(l,"알림 필터",28);label(l,"카카오톡 · 지정한 단어가 포함된 알림 자동 제거",15);
 status=label(l,"",16);
 button(l,"알림 접근 권한 설정",()->startActivity(new Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)));
 enabled=new Switch(this);enabled.setText("자동 필터 사용");enabled.setChecked(prefs.getBoolean("enabled",false));l.addView(enabled);enabled.setOnCheckedChangeListener((v,c)->prefs.edit().putBoolean("enabled",c).apply());
 label(l,"차단 단어 (한 줄에 하나씩)",18);
 words=new EditText(this);words.setGravity(Gravity.TOP);words.setMinLines(5);words.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);words.setHint("광고\n이벤트\n수신거부");words.setText(prefs.getString("keywords",""));l.addView(words);
 button(l,"차단 단어 저장",()->{prefs.edit().putString("keywords",words.getText().toString()).apply();Toast.makeText(this,"저장했습니다",Toast.LENGTH_SHORT).show();});
 count=label(l,"",16);button(l,"차단 횟수 초기화",()->{prefs.edit().putInt("count",0).apply();refresh();});
 label(l,"메시지는 삭제하지 않습니다. 알림이 발생한 직후 제거하므로 소리나 진동이 먼저 발생할 수 있습니다. 한 알림에 여러 메시지가 묶이면 함께 제거될 수 있습니다. 알림 내용은 서버로 전송하거나 저장하지 않습니다.",14);
 }
 void refresh(){NotificationManager nm=getSystemService(NotificationManager.class);boolean ok=nm.isNotificationListenerAccessGranted(new ComponentName(this,FilterService.class));status.setText(ok?"알림 접근 권한: 허용됨":"알림 접근 권한: 필요");count.setText("누적 차단 횟수: "+prefs.getInt("count",0));}
 @Override protected void onResume(){super.onResume();refresh();}
}