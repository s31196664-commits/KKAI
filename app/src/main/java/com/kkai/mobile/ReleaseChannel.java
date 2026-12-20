package com.kkai.mobile;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;

final class ReleaseChannel {
    static final String NOTES="新增独立的生图与生视频接口、玻璃风格聊天界面和人设润色功能。";
    private ReleaseChannel(){}
    static String name(Context context){
        try{return context.getPackageManager().getPackageInfo(context.getPackageName(),0).versionName;}
        catch(Exception ignored){return "2.7.0";}
    }
    static long code(Context context){
        try{
            PackageInfo info=context.getPackageManager().getPackageInfo(context.getPackageName(),0);
            return Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;
        }catch(Exception ignored){return 10;}
    }
}

