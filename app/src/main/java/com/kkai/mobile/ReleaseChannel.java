package com.kkai.mobile;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;

final class ReleaseChannel {
    static final String NOTES="修复点击「AI 写人设」时闪退的问题。";
    private ReleaseChannel(){}
    static String name(Context context){
        try{return context.getPackageManager().getPackageInfo(context.getPackageName(),0).versionName;}
        catch(Exception ignored){return "2.6.6";}
    }
    static long code(Context context){
        try{
            PackageInfo info=context.getPackageManager().getPackageInfo(context.getPackageName(),0);
            return Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;
        }catch(Exception ignored){return 9;}
    }
}

