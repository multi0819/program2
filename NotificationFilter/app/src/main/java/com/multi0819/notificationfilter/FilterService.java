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
 private final LinkedHashMap<String,Long> blockedReports=new LinkedHashMap<>();
 public static void channel(NotificationManager nm){
  NotificationChannel c=new NotificationChannel(CHANNEL,"허용된 카카오톡 알림",NotificationManager.IMPORTANCE_HIGH);
  c.enableVibration(true); nm.createNotificationChannel(c);
 }
 static String normalized(CharSequence s){
  return java.text.Normalizer.normalize(s==null?"":s.toString(),java.text.Normalizer.Form.NFKC).toLowerCase(Locale.ROOT).replaceAll("[\\s\\p{Z}\\p{Cf}]+","");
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
  StringBuilder candidates=new StringBuilder();
  for(String k:new String[]{Notification.EXTRA_TITLE,Notification.EXTRA_TEXT,Notification.EXTRA_BIG_TEXT,Notification.EXTRA_SUB_TEXT,Notification.EXTRA_SUMMARY_TEXT,Notification.EXTRA_TITLE_BIG}) candidates.append(value(e,k)).append('\n');
  candidates.append(body).append('\n');
  CharSequence[] lines=e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
  if(lines!=null)for(CharSequence line:lines)if(line!=null)candidates.append(line).append('\n');
  try {
   android.os.Parcelable[] all=e.getParcelableArray(Notification.EXTRA_MESSAGES);
   if(all!=null)for(android.os.Parcelable item:all)if(item instanceof Bundle){
    CharSequence t=((Bundle)item).getCharSequence("text");
    if(t!=null)candidates.append(t).append('\n');
   }
  }catch(RuntimeException ignored){}
  for(String k:new String[]{Notification.EXTRA_CONVERSATION_TITLE,Notification.EXTRA_INFO_TEXT})candidates.append(value(e,k)).append('\n');
  if(p.getBoolean("debugPreview",false)){
   String preview=candidates.toString().trim();
   p.edit().putString("lastPreview",preview.substring(0,Math.min(1500,preview.length()))).apply();
  }
  String match=normalized(candidates);
  String room=value(e,Notification.EXTRA_CONVERSATION_TITLE).toString().trim();
  // A sender title is not a conversation name. Never use it as a room name.
  String roomNorm=normalized(room);
  String sender=normalized(title);
  String scope=roomNorm.isEmpty() ? (original.getShortcutId()!=null?"shortcut:"+original.getShortcutId():"notification:"+n.getKey()) : "room:"+roomNorm;
  String reportKey=scope+"|"+sender;
  long now=android.os.SystemClock.elapsedRealtime();
  p.edit().putString("lastRoom",room.isEmpty()?"톡방 이름 미제공":room).apply();
  if(!room.isEmpty()){
   java.util.LinkedHashSet<String> recent=new java.util.LinkedHashSet<>();
   recent.add(room);
   for(String old:p.getString("verifiedRooms","").split("\\r?\\n"))if(!old.isEmpty() && recent.size()<30)recent.add(old);
   p.edit().putString("verifiedRooms",android.text.TextUtils.join("\n",recent)).putString("lastRoom",room).apply();
  }
  if(enabled)for(String raw:p.getString("excludedRooms","").split("\\r?\\n")){
   String rule=normalized(raw);
   if(!rule.isEmpty() && !roomNorm.isEmpty() && rule.equals(roomNorm)){
    getSystemService(NotificationManager.class).cancel(n.getKey(),101);
    cancelNotification(n.getKey());
    p.edit().putLong("lastReceived",System.currentTimeMillis()).putLong("lastBlocked",System.currentTimeMillis()).putInt("count",p.getInt("count",0)+1).putString("lastDecision","제외 톡방: "+room).putString("lastMatchedWord","톡방 제외").apply();
    return;
   }
  }
  p.edit().putLong("lastReceived",System.currentTimeMillis()).apply();
  if(enabled)for(String raw:p.getString("keywords","").split("\\r?\\n")){
   String word=normalized(raw);
   if(!word.isEmpty() && match.contains(word)){
    if(!sender.isEmpty()){blockedReports.put(reportKey,now);if(blockedReports.size()>128)blockedReports.remove(blockedReports.keySet().iterator().next());}
    getSystemService(NotificationManager.class).cancel(n.getKey(),101);
    cancelNotification(n.getKey());
    p.edit().putString("lastDecision","차단").putString("lastMatchedWord",raw.trim()).putInt("count",p.getInt("count",0)+1).putLong("lastBlocked",System.currentTimeMillis()).apply();return;
   }
  }
  String compact=normalized(body);
  boolean photo=compact.matches(".*사진([0-9]+장)?(을|를)?보냈습니다[.!]?.*") || compact.equals("사진") || e.get(Notification.EXTRA_PICTURE)!=null;
  Long prior=blockedReports.get(reportKey);
  if(enabled && photo && !sender.isEmpty() && prior!=null && now-prior<=30000L){
   getSystemService(NotificationManager.class).cancel(n.getKey(),101);
   cancelNotification(n.getKey());
   p.edit().putString("lastDecision","관련 사진 차단 (30초 이내)").putLong("lastBlocked",System.currentTimeMillis()).putInt("count",p.getInt("count",0)+1).apply();
   return;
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
   p.edit().putLong("lastForwarded",System.currentTimeMillis()).putString("lastDecision","일반 전달").apply();
   seen.put(n.getKey(),fingerprint);
   if(seen.size()>128)seen.remove(seen.keySet().iterator().next());
   cancelNotification(n.getKey());
  }catch(RuntimeException ex){
   p.edit().putLong("lastFailure",System.currentTimeMillis()).apply();
  }
 }
}