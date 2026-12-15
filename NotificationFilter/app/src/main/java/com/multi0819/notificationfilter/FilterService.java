package com.multi0819.notificationfilter;
import android.app.*;
import android.os.Bundle;
import android.service.notification.*;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import java.util.Locale;
import java.util.LinkedHashMap;
public class FilterService extends NotificationListenerService {
 public static final String CHANNEL="filtered_messages";
 private final LinkedHashMap<String,String> seen=new LinkedHashMap<>();
 public static void channel(NotificationManager nm){
  NotificationChannel c=new NotificationChannel(CHANNEL,"허용된 카카오톡 알림",NotificationManager.IMPORTANCE_HIGH);
  c.enableVibration(true); nm.createNotificationChannel(c);
 }
 static CharSequence value(Bundle e,String k){CharSequence v=e.getCharSequence(k);return v==null?"":v;}
 @Override public void onNotificationPosted(StatusBarNotification n){
  if(n==null || !"com.kakao.talk".equals(n.getPackageName()) || n.isOngoing())return;
  Notification original=n.getNotification();
  if(original==null || (original.flags & Notification.FLAG_GROUP_SUMMARY)!=0)return;
  SharedPreferences p=getSharedPreferences("rules",MODE_PRIVATE);
  boolean enabled=p.getBoolean("enabled",false), relay=p.getBoolean("relay",false);
  Bundle e=original.extras;if(e==null)return;
  CharSequence title=value(e,Notification.EXTRA_TITLE), body=value(e,Notification.EXTRA_TEXT);
  CharSequence big=value(e,Notification.EXTRA_BIG_TEXT);
  if(big.length()>0)body=big;
  try {
   android.os.Parcelable[] messages=e.getParcelableArray(Notification.EXTRA_MESSAGES);
   if(messages!=null && messages.length>0){
    android.os.Parcelable last=messages[messages.length-1];
    if(last instanceof Bundle){
     CharSequence message=((Bundle)last).getCharSequence("text");
     if(message!=null && message.length()>0)body=message;
    }
   }
  }catch(RuntimeException ignored){}
  String match=(title+"\n"+body).toLowerCase(Locale.ROOT);
  p.edit().putLong("lastReceived",System.currentTimeMillis()).apply();
  if(enabled)for(String raw:p.getString("keywords","").split("\\r?\\n")){
   String word=raw.trim().toLowerCase(Locale.ROOT);
   if(!word.isEmpty() && match.contains(word)){
    cancelNotification(n.getKey());
    p.edit().putInt("count",p.getInt("count",0)+1).putLong("lastBlocked",System.currentTimeMillis()).apply();return;
   }
  }
  if(!relay)return;
  NotificationManager nm=getSystemService(NotificationManager.class);channel(nm);
  if(!nm.areNotificationsEnabled() || nm.getNotificationChannel(CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE){p.edit().putLong("lastFailure",System.currentTimeMillis()).apply();return;}
  String fingerprint=title+"\n"+body+"\n"+original.when;
  if(fingerprint.equals(seen.get(n.getKey()))){cancelNotification(n.getKey());return;}
  try {
   Notification.Builder b=new Notification.Builder(this,CHANNEL)
    .setSmallIcon(android.R.drawable.ic_dialog_email).setContentTitle(title.length()==0?"카카오톡":title)
    .setContentText(body).setSubText("카카오톡").setCategory(Notification.CATEGORY_MESSAGE)
    .setAutoCancel(true).setVisibility(Notification.VISIBILITY_PRIVATE)
    .setWhen(original.when>0?original.when:n.getPostTime()).setShowWhen(true);
   if(original.contentIntent!=null)b.setContentIntent(original.contentIntent);
   Icon large=original.getLargeIcon();if(large!=null)b.setLargeIcon(large);
   Object picture=e.get(Notification.EXTRA_PICTURE);
   if(picture instanceof Bitmap)b.setStyle(new Notification.BigPictureStyle().bigPicture((Bitmap)picture).setSummaryText(body));
   else b.setStyle(new Notification.BigTextStyle().bigText(body));
   if(original.actions!=null)for(Notification.Action a:original.actions)if(a!=null && a.actionIntent!=null)b.addAction(a);
   nm.notify(n.getKey(),101,b.build());
   p.edit().putLong("lastForwarded",System.currentTimeMillis()).apply();
   seen.put(n.getKey(),fingerprint);
   if(seen.size()>128)seen.remove(seen.keySet().iterator().next());
   cancelNotification(n.getKey());
  }catch(RuntimeException ex){
   p.edit().putLong("lastFailure",System.currentTimeMillis()).apply();
  }
 }
}