package com.kkai.mobile;

import android.Manifest;
import android.app.*;
import android.content.*;
import android.content.pm.PackageManager;
import android.os.Build;

final class Alerts {
    static final int PERMISSION=218;
    private static final String CHANNEL="kkai-messages";
    static NotificationManager manager(Context c){return c.getSystemService(NotificationManager.class);}
    static void prepare(Context c){
        manager(c).createNotificationChannel(new NotificationChannel(CHANNEL,"kkAI · "+L.t("消息提醒"),NotificationManager.IMPORTANCE_DEFAULT));
    }
    static boolean permitted(Context c){return (Build.VERSION.SDK_INT<33||c.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)==PackageManager.PERMISSION_GRANTED)
        &&manager(c).areNotificationsEnabled();}
    static void settings(Context c){
        try{c.startActivity(new Intent(android.provider.Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(android.provider.Settings.EXTRA_APP_PACKAGE,c.getPackageName()));}catch(ActivityNotFoundException ignored){}
    }
    static void message(Context c,Store store,Store.Person p,Timeline.Msg m){
        if(!store.notifications||!permitted(c))return;
        prepare(c);
        Intent open=new Intent(c,MainActivity.class).setAction("com.kkai.mobile.OPEN_CHAT")
            .putExtra("openContact",p.id).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
        PendingIntent intent=PendingIntent.getActivity(c,p.id,open,PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
        Notification notification=new Notification.Builder(c,CHANNEL).setSmallIcon(R.drawable.ic_launcher)
            .setContentTitle(p.name).setContentText(Timeline.preview(m.text,100)).setContentIntent(intent)
            .setCategory(Notification.CATEGORY_MESSAGE).setVisibility(Notification.VISIBILITY_PRIVATE).setAutoCancel(true).build();
        try{manager(c).notify(p.id,notification);}catch(SecurityException ignored){}
    }
    static void read(Context c,int id){manager(c).cancel(id);}
}
