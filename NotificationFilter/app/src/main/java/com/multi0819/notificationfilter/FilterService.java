package com.multi0819.notificationfilter;
import android.app.*;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import java.util.Iterator;
import java.util.Map;
import android.service.notification.*;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.drawable.Icon;
import java.util.Locale;
import java.util.LinkedHashMap;
public class FilterService extends NotificationListenerService {
 public static final String CHANNEL="filtered_messages";
 private final LinkedHashMap<String,String> seen=new LinkedHashMap<>();
 private static final long PHOTO_WAIT_MS=30000L;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final LinkedHashMap<String,BlockedReport> blockedReports=new LinkedHashMap<>();
 private final LinkedHashMap<String,PendingPhoto> pendingPhotos=new LinkedHashMap<>();
 private static final class Identity {
  final String room,shortcut,key,sender;
  Identity(String room,String shortcut,String key,String sender){
   this.room=room;this.shortcut=shortcut==null?"":shortcut;this.key=key;this.sender=sender;
  }
  boolean matches(Identity b){
   if(sender.isEmpty() || !sender.equals(b.sender))return false;
   if(!room.isEmpty() && !b.room.isEmpty())return room.equals(b.room);
   if(!shortcut.isEmpty() && !b.shortcut.isEmpty())return shortcut.equals(b.shortcut);
   if(key.equals(b.key))return true;
   // Kakao sometimes supplies only the sender for photo and text alerts, with different IDs.
   // Never override a conflicting verified room/shortcut above.
   return room.isEmpty() && b.room.isEmpty() && shortcut.isEmpty() && b.shortcut.isEmpty();
  }
 }
 private static final class BlockedReport {
  final Identity identity; final long time;
  BlockedReport(Identity identity,long time){this.identity=identity;this.time=time;}
 }
 private static final class PendingPhoto {
  final Identity identity;final StatusBarNotification notification;
  final CharSequence title,body; final String fingerprint;
  Runnable timeout;
  PendingPhoto(Identity identity,StatusBarNotification notification,CharSequence title,CharSequence body,String fingerprint){
   this.identity=identity;this.notification=notification;this.title=title;this.body=body;this.fingerprint=fingerprint;
  }
 }
 private int removeRelatedPhotos(Identity identity){
  int removed=0;
  Iterator<Map.Entry<String,PendingPhoto>> it=pendingPhotos.entrySet().iterator();
  while(it.hasNext()){
   PendingPhoto photo=it.next().getValue();
   if(identity.matches(photo.identity)){
    handler.removeCallbacks(photo.timeout);it.remove();removed++;
   }
  }
  return removed;
 }
 private boolean wasBlocked(Identity identity,long now){
  Iterator<BlockedReport> it=blockedReports.values().iterator();
  boolean found=false;
  while(it.hasNext()){
   BlockedReport report=it.next();
   if(now-report.time>PHOTO_WAIT_MS)it.remove();
   else if(identity.matches(report.identity))found=true;
  }
  return found;
 }
 private void rememberBlock(Identity identity,long now){
  if(identity.sender.isEmpty())return;
  blockedReports.put(identity.key+"|"+identity.sender,new BlockedReport(identity,now));
  if(blockedReports.size()>128)blockedReports.remove(blockedReports.keySet().iterator().next());
 }
 private void holdPhoto(Identity identity,StatusBarNotification n,CharSequence title,CharSequence body,String fingerprint,SharedPreferences p){
  final String pendingKey=n.getKey()+"|"+identity.sender;
  PendingPhoto previous=pendingPhotos.get(pendingKey);
  if(previous!=null && fingerprint.equals(previous.fingerprint)){cancelNotification(n.getKey());return;}
  if(previous!=null)handler.removeCallbacks(previous.timeout);
  PendingPhoto photo=new PendingPhoto(identity,n,title,body,fingerprint);
  photo.timeout=()->{
   if(pendingPhotos.get(pendingKey)!=photo)return;
   pendingPhotos.remove(pendingKey);
   if(!p.getBoolean("relay",false))return;
   if(p.getBoolean("enabled",false) && wasBlocked(identity,android.os.SystemClock.elapsedRealtime()))return;
   forward(n,title,body,p,fingerprint,false);
  };
  pendingPhotos.put(pendingKey,photo);
  handler.postDelayed(photo.timeout,PHOTO_WAIT_MS);
  p.edit().putString("lastDecision","사진 알림 보류 (최대 30초)").apply();
  cancelNotification(n.getKey());
 }
 @Override public void onDestroy(){
  handler.removeCallbacksAndMessages(null);pendingPhotos.clear();blockedReports.clear();super.onDestroy();
 }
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
  Identity identity=new Identity(roomNorm,original.getShortcutId(),n.getKey(),sender);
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
    int related=removeRelatedPhotos(identity);rememberBlock(identity,now);
    getSystemService(NotificationManager.class).cancel(n.getKey(),101);
    cancelNotification(n.getKey());
    p.edit().putLong("lastReceived",System.currentTimeMillis()).putLong("lastBlocked",System.currentTimeMillis()).putInt("count",p.getInt("count",0)+1+related).putString("lastDecision","제외 톡방: "+room).putString("lastMatchedWord","톡방 제외").apply();
    return;
   }
  }
  p.edit().putLong("lastReceived",System.currentTimeMillis()).apply();
  if(enabled)for(String raw:p.getString("keywords","").split("\\r?\\n")){
   String word=normalized(raw);
   if(!word.isEmpty() && match.contains(word)){
    rememberBlock(identity,now);
    int related=removeRelatedPhotos(identity);
    getSystemService(NotificationManager.class).cancel(n.getKey(),101);
    cancelNotification(n.getKey());
    p.edit().putString("lastDecision",related>0?"차단 (보류 사진 "+related+"건 포함)":"차단").putString("lastMatchedWord",raw.trim()).putInt("count",p.getInt("count",0)+1+related).putLong("lastBlocked",System.currentTimeMillis()).apply();return;
   }
  }
  String compact=normalized(body);
  boolean photo=compact.matches(".*사진([0-9]+장)?(을|를)?보냈습니다[.!]?.*") || compact.equals("사진") || e.get(Notification.EXTRA_PICTURE)!=null;
  if(enabled && photo && wasBlocked(identity,now)){
   getSystemService(NotificationManager.class).cancel(n.getKey(),101);
   cancelNotification(n.getKey());
   p.edit().putString("lastDecision","관련 사진 차단 (30초 이내)").putLong("lastBlocked",System.currentTimeMillis()).putInt("count",p.getInt("count",0)+1).apply();
   return;
  }
  if(!relay)return;
  String fingerprint=title+"\n"+body+"\n"+original.when;
  if(fingerprint.equals(seen.get(n.getKey()))){cancelNotification(n.getKey());return;}
  if(enabled && photo){holdPhoto(identity,n,title,body,fingerprint,p);return;}
  if(!photo)removeRelatedPhotos(identity); // A normal text supplies the audible alert for its preceding photo.
  forward(n,title,body,p,fingerprint,true);
 }
 private void forward(StatusBarNotification n,CharSequence title,CharSequence body,SharedPreferences p,String fingerprint,boolean cancelOriginal){
  Notification original=n.getNotification();
  Bundle e=original.extras;
  NotificationManager nm=getSystemService(NotificationManager.class);channel(nm);
  if(!nm.areNotificationsEnabled() || nm.getNotificationChannel(CHANNEL).getImportance()==NotificationManager.IMPORTANCE_NONE){p.edit().putLong("lastFailure",System.currentTimeMillis()).apply();return;}
  if(fingerprint.equals(seen.get(n.getKey()))){if(cancelOriginal)cancelNotification(n.getKey());return;}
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
   if(cancelOriginal)cancelNotification(n.getKey());
  }catch(RuntimeException ex){
   p.edit().putLong("lastFailure",System.currentTimeMillis()).apply();
  }
 }
}