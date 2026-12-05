package org.bujji.voice;
import android.app.Notification;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import android.provider.Telephony;
import java.util.*;
import org.bujji.voice.core.MessageSession;
public final class MessageListener extends NotificationListenerService {
 private static MessageListener instance;
 @Override public void onListenerConnected(){instance=this;}
 @Override public void onListenerDisconnected(){if(instance==this)instance=null;}
 @Override public void onDestroy(){if(instance==this)instance=null;super.onDestroy();}
 static List<String[]> missed(){MessageListener s=instance;if(s==null)throw new IllegalStateException();android.telecom.TelecomManager tm=(android.telecom.TelecomManager)s.getSystemService(TELECOM_SERVICE);String dialer=tm==null?null:tm.getDefaultDialerPackage();List<String[]> out=new ArrayList<>();StatusBarNotification[] active=s.getActiveNotifications();if(active==null)return out;Arrays.sort(active,Comparator.comparingLong(StatusBarNotification::getPostTime).reversed());for(StatusBarNotification sb:active){if(!sb.getPackageName().equals(dialer))continue;Notification n=sb.getNotification();if(n==null||n.extras==null||(n.flags&Notification.FLAG_GROUP_SUMMARY)!=0||!"missed_call".equals(n.category))continue;CharSequence t=n.extras.getCharSequence(Notification.EXTRA_TEXT);if(t!=null&&!t.toString().trim().isEmpty())out.add(new String[]{t.toString().trim()});}return out;}
 static boolean connected(){return instance!=null;}
 static List<MessageSession.Item> snapshot(boolean smsEnabled,boolean whatsappEnabled){
  MessageListener svc=instance;
  if(svc==null)throw new IllegalStateException("Notification listener disconnected");
  String sms=Telephony.Sms.getDefaultSmsPackage(svc);
  List<MessageSession.Item> out=new ArrayList<>();
  StatusBarNotification[] active=svc.getActiveNotifications();
  if(active==null)throw new IllegalStateException("Notifications unavailable");
  for(StatusBarNotification sb:active){
   String pkg=sb.getPackageName();
   String source=("com.whatsapp".equals(pkg)||"com.whatsapp.w4b".equals(pkg))?"whatsapp":pkg.equals(sms)?"sms":null;
   if(source==null||("sms".equals(source)&&!smsEnabled)||("whatsapp".equals(source)&&!whatsappEnabled))continue;
   Notification n=sb.getNotification();
   if(n==null||(n.flags&Notification.FLAG_GROUP_SUMMARY)!=0||n.extras==null)continue;
   // Use only visible text from active notifications; never inspect app storage.
   if(!Notification.CATEGORY_MESSAGE.equals(n.category)&&!n.extras.containsKey(Notification.EXTRA_MESSAGES))continue;
   CharSequence title=n.extras.getCharSequence(Notification.EXTRA_TITLE),body=n.extras.getCharSequence(Notification.EXTRA_TEXT);
   if(body==null||body.toString().trim().isEmpty())continue;
   boolean group=n.extras.getBoolean(Notification.EXTRA_IS_GROUP_CONVERSATION,false);String sender=title==null?"":title.toString();if(source.equals("whatsapp")&&sender.matches("(?s).*\\(\\d+ messages?\\).*:.*"))group=true;out.add(new MessageSession.Item(source,sender,body.toString(),sb.getPostTime(),group));
  }
  return out;
 }
}