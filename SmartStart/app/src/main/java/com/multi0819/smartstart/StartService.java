package com.multi0819.smartstart;
import android.accessibilityservice.AccessibilityService;
import android.view.accessibility.*;
import android.app.*;
import android.content.*;
import android.content.pm.*;
import android.os.*;
import java.util.*;
public class StartService extends AccessibilityService {
 static StartService instance; Handler h=new Handler(Looper.getMainLooper()); String target; int active=-1; long until;
 public void onServiceConnected(){instance=this;}
 public void onDestroy(){instance=null;h.removeCallbacksAndMessages(null);super.onDestroy();}
 public void onInterrupt(){}
 static String findPackage(Context c){Intent q=new Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER);String found=null;for(ResolveInfo r:c.getPackageManager().queryIntentActivities(q,0)){String l=r.loadLabel(c.getPackageManager()).toString().replace(" ","");if(l.equalsIgnoreCase("myHyundai")||l.equals("마이현대")){if(found!=null&&!found.equals(r.activityInfo.packageName))return null;found=r.activityInfo.packageName;}}return found;}
 boolean available(){return !getSystemService(KeyguardManager.class).isKeyguardLocked()&&getSystemService(PowerManager.class).isInteractive();}
 void begin(int id){if(active!=-1){AlarmReceiver.notifyResult(this,id,"다른 예약 실행 중");return;}if(getSystemService(KeyguardManager.class).isDeviceLocked()){AlarmReceiver.notifyResult(this,id,"보안 잠금 상태: 시동 요청 안 함");return;}if(!available()){active=id;try{startActivity(new Intent(this,WakeActivity.class).putExtra("id",id).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));h.postDelayed(()->{if(active==id&&!available())finish("화면 활성화 실패 또는 잠금 상태");},6000);}catch(Exception e){finish("화면 활성화 실패");}return;}launch(id);}
 void resumeWake(int id){if(active!=id)return;if(!available()){finish("화면 잠금 상태: 시동 요청 안 함");return;}launch(id);}
 void launch(int id){active=-1;target=findPackage(this);if(target==null){AlarmReceiver.notifyResult(this,id,"마이현대 앱을 찾지 못함");return;}Intent launch=getPackageManager().getLaunchIntentForPackage(target);if(launch==null){AlarmReceiver.notifyResult(this,id,"마이현대 실행 불가");return;}active=id;until=SystemClock.elapsedRealtime()+20000;try{startActivity(launch.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));h.postDelayed(check,1000);}catch(Exception e){finish("마이현대 실행 실패");}}
 final Runnable check=new Runnable(){public void run(){if(active<0)return;if(!available()){finish("잠금 상태: 시동 요청 중단");return;}if(SystemClock.elapsedRealtime()>until){finish("시동 버튼 미확인: 직접 확인 필요");return;}AccessibilityNodeInfo root=getRootInActiveWindow();if(root!=null&&target.contentEquals(root.getPackageName())){ArrayList<AccessibilityNodeInfo> matches=new ArrayList<>();scan(root,matches);if(matches.size()==1){AccessibilityNodeInfo node=matches.get(0);if(node.performAction(AccessibilityNodeInfo.ACTION_CLICK)){finish("시동 버튼 누름 · 차량 시동 여부는 마이현대에서 확인");return;}}}h.postDelayed(this,500);}};
 void scan(AccessibilityNodeInfo n,ArrayList<AccessibilityNodeInfo> out){if(n==null||!n.isVisibleToUser())return;String t=n.getText()==null?"":n.getText().toString().trim();String d=n.getContentDescription()==null?"":n.getContentDescription().toString().trim();if(exact(t)||exact(d)){AccessibilityNodeInfo p=n;while(p!=null&&!p.isClickable())p=p.getParent();if(p!=null&&p.isEnabled()&&p.isVisibleToUser()&&target.contentEquals(p.getPackageName())&&!out.contains(p))out.add(p);}for(int i=0;i<n.getChildCount();i++)scan(n.getChild(i),out);}
 boolean exact(String s){return s.replaceAll("\\s+","").equals("시동/공조켜기");}
 void finish(String s){int id=active;active=-1;h.removeCallbacks(check);AlarmReceiver.notifyResult(this,id,s);}
 public void onAccessibilityEvent(AccessibilityEvent e){}
}