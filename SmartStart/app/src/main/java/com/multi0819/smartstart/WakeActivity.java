package com.multi0819.smartstart;
import android.app.Activity;import android.os.Bundle;import android.os.Handler;import android.os.Looper;import android.view.WindowManager;
public class WakeActivity extends Activity {
 protected void onCreate(Bundle b){super.onCreate(b);if(android.os.Build.VERSION.SDK_INT>=27)setTurnScreenOn(true);else getWindow().addFlags(WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON);getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);new Handler(Looper.getMainLooper()).postDelayed(()->{StartService s=StartService.instance;if(s!=null)s.resumeWake(getIntent().getIntExtra("id",-1));finish();},1200);}
}