package com.skyzn.notihistory;

import android.app.Notification;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.service.notification.NotificationListenerService;
import android.service.notification.StatusBarNotification;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class HistoryListener extends NotificationListenerService {
    static final String CHANGED="com.skyzn.notihistory.HISTORY_CHANGED";
    private final ExecutorService worker=Executors.newSingleThreadExecutor();
    @Override public void onNotificationPosted(StatusBarNotification sbn) {
        if(sbn==null || getPackageName().equals(sbn.getPackageName()))return;
        Notification n=sbn.getNotification();
        if(n==null || (n.flags & (Notification.FLAG_GROUP_SUMMARY | Notification.FLAG_ONGOING_EVENT))!=0)return;
        Bundle e=n.extras;
        if(e==null)return;
        String title=asText(e.getCharSequence(Notification.EXTRA_TITLE));
        String body=asText(e.getCharSequence(Notification.EXTRA_BIG_TEXT));
        if(body.isEmpty())body=asText(e.getCharSequence(Notification.EXTRA_TEXT));
        CharSequence[] lines=e.getCharSequenceArray(Notification.EXTRA_TEXT_LINES);
        if(body.isEmpty() && lines!=null){
            StringBuilder b=new StringBuilder();
            for(CharSequence line:lines){if(line==null)continue;if(b.length()>0)b.append('\n');b.append(line);}
            body=b.toString();
        }
        final String pkg=sbn.getPackageName(), key=sbn.getKey(), t=title, text=body;
        final long time=sbn.getPostTime();
        worker.execute(()->{
            String label=pkg;
            try{
                PackageManager pm=getPackageManager();
                label=pm.getApplicationLabel(pm.getApplicationInfo(pkg,0)).toString();
            }catch(PackageManager.NameNotFoundException | SecurityException ignored){}
            if(HistoryDb.get(this).save(pkg,label,key,t,text,time)){
                sendBroadcast(new Intent(CHANGED).setPackage(getPackageName()));
            }
        });
    }
    private static String asText(CharSequence s){return s==null?"":s.toString();}
    @Override public void onDestroy(){worker.shutdown();super.onDestroy();}
}
