package org.bujji.voice;
import android.app.Notification;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.*;
public class Messages extends NotificationListenerService {
 static final Set<String> ALLOWED = new HashSet<>(Arrays.asList("com.whatsapp","com.whatsapp.w4b","com.google.android.apps.messaging","com.samsung.android.messaging","com.android.messaging"));
 static final Map<String,String> items = new LinkedHashMap<>();
 static synchronized List<String> snapshot(){ List<String> result=new ArrayList<>(items.values()); Collections.reverse(result); return result; }
 @Override public void onListenerConnected(){ synchronized(Messages.class){items.clear();} StatusBarNotification[] ns=getActiveNotifications(); if(ns!=null) for(StatusBarNotification n:ns) onNotificationPosted(n); }
 @Override public void onNotificationPosted(StatusBarNotification s){ if(!ALLOWED.contains(s.getPackageName()))return; Notification n=s.getNotification(); if((n.flags & Notification.FLAG_GROUP_SUMMARY)!=0 || n.visibility==Notification.VISIBILITY_SECRET)return; CharSequence t=n.extras.getCharSequence(Notification.EXTRA_TITLE), b=n.extras.getCharSequence(Notification.EXTRA_TEXT); if(b==null||b.length()==0)return; synchronized(Messages.class){items.remove(s.getKey());items.put(s.getKey(),(t==null?"":t+": ")+b);while(items.size()>30)items.remove(items.keySet().iterator().next());} }
 @Override public void onNotificationRemoved(StatusBarNotification s){ synchronized(Messages.class){items.remove(s.getKey());} }
 @Override public void onListenerDisconnected(){ synchronized(Messages.class){items.clear();} }
}