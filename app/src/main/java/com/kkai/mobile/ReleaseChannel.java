package com.kkai.mobile;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Build;

final class ReleaseChannel {
    static final String NOTES="全新液态玻璃导航与动效。长按 AI 回复，按上下文起草图片和视频提示词。打开应用自动检查更新。";
    private ReleaseChannel(){}
    static String name(Context context){
        try{return context.getPackageManager().getPackageInfo(context.getPackageName(),0).versionName;}
        catch(Exception ignored){return "2.7.5";}
    }
    static long code(Context context){
        try{
            PackageInfo info=context.getPackageManager().getPackageInfo(context.getPackageName(),0);
            return Build.VERSION.SDK_INT>=28?info.getLongVersionCode():info.versionCode;
        }catch(Exception ignored){return 11;}
    }
}

