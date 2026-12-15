package com.multi0819.notificationfilter;
import android.app.Notification;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.content.SharedPreferences;
import java.util.Locale;
public class FilterService extends NotificationListenerService {
 @Override public void onNotificationPosted(StatusBarNotification n) {
  if(n==null || !"com.kakao.talk".equals(n.getPackageName()) || n.isOngoing()) return;
  Notification notification=n.getNotification();
  if(notification==null || (notification.flags & Notification.FLAG_GROUP_SUMMARY)!=0) return;
  SharedPreferences p=getSharedPreferences("rules",MODE_PRIVATE);
  if(!p.getBoolean("enabled",false)) return;
  Bundle e=notification.extras;
  if(e==null) return;
  StringBuilder text=new StringBuilder();
  for(String k:new String[]{Notification.EXTRA_TITLE,Notification.EXTRA_TEXT,Notification.EXTRA_BIG_TEXT}) {
    CharSequence v=e.getCharSequence(k); if(v!=null) text.append(v).append('\n');
  }
  CharSequence[] lines=e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
  if(lines!=null) for(CharSequence line:lines) if(line!=null) text.append(line).append('\n');
  String body=text.toString().toLowerCase(Locale.ROOT);
  for(String raw:p.getString("keywords","").split("\\r?\\n")) {
   String word=raw.trim().toLowerCase(Locale.ROOT);
   if(!word.isEmpty() && body.contains(word)) {
    cancelNotification(n.getKey());
    p.edit().putInt("count",p.getInt("count",0)+1).apply();
    return;
   }
  }
 }
}