package com.kkai.mobile;

import android.app.Dialog;
import android.content.Context;
import android.content.SharedPreferences;
import android.graphics.*;
import android.graphics.drawable.ColorDrawable;
import android.os.SystemClock;
import android.view.*;
import android.widget.*;

/** One foreground check. A manual check is never filtered by the skip preference. */
final class LaunchUpdate {
    private final MainActivity a;
    private final SharedPreferences prefs;
    private Dialog popup;
    private Updates.Release pending;
    private boolean checking;
    private long started=-1;
    LaunchUpdate(MainActivity activity){
        a=activity;
        prefs=a.getSharedPreferences("updates",Context.MODE_PRIVATE);
    }
    void resume(){
        showPending();
        long now=SystemClock.elapsedRealtime();
        if(checking||pending!=null||popup!=null||a.pendingApk!=null||a.is("update")||
            (started>=0&&now-started<60000))return;
        started=now;checking=true;
        a.work(a.channel,(release,error)->{
            checking=false;
            if(error!=null||release==null||release.versionCode<=ReleaseChannel.code(a)
                    ||prefs.getLong("ignored",-1)==release.versionCode)return;
            pending=release;showPending();
        });
    }
    void showPending(){
        if(pending==null||popup!=null||!a.foreground||a.isFinishing()||a.isDestroyed())return;
        if(a.is("update")){pending=null;return;}
        if(!a.hasWindowFocus()||a.sheetOpen()||a.pendingApk!=null)return;
        Updates.Release release=pending;pending=null;
        present(release);
    }
    private void present(Updates.Release release){
        GlassUi u=a.u;
        Dialog d=new Dialog(a);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        Window window=d.getWindow();if(window==null)return;
        window.setBackgroundDrawable(new ColorDrawable(Color.TRANSPARENT));
        window.setGravity(Gravity.CENTER);
        window.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
        window.setDimAmount(u.dark?.48f:.30f);window.setWindowAnimations(0);
        LinearLayout body=u.col();body.setGravity(Gravity.CENTER_HORIZONTAL);u.pad(body,20,20);
        Bitmap behind=LiquidGlass.snapshot(a.stage,u.glassWallpaper,u.dp(8));
        body.setBackground(new LiquidGlass(body,a.stage,behind,u.dark,u.dp(31),a.getResources().getDisplayMetrics().density));
        FrameLayout badge=new FrameLayout(a);
        badge.setBackground(u.rounded(u.active,24));
        badge.addView(new GlassUi.Icon(a,"update",u.accent),new FrameLayout.LayoutParams(u.dp(33),u.dp(33),Gravity.CENTER));
        body.addView(badge,u.lp(60,60));u.space(body,12);
        TextView title=u.text(L.t("发现新版本 ")+release.versionName,21,u.ink,true);
        title.setGravity(Gravity.CENTER);title.setMaxLines(2);body.addView(title,u.lp(-1,-2));u.space(body,6);
        TextView versions=u.text("kkAI   "+ReleaseChannel.name(a)+"   →   "+release.versionName,13,u.secondary,false);
        versions.setGravity(Gravity.CENTER);body.addView(versions,u.lp(-1,-2));u.space(body,17);
        LinearLayout details=u.col();u.surface(details,19,1,0);u.pad(details,14,12);
        TextView copy=u.text(release.notes.trim().isEmpty()?L.t("此版本暂未提供更新说明。"):release.notes.trim(),15,u.ink,false);
        copy.setLineSpacing(u.dp(5),1);details.addView(copy,u.lp(-1,-2));
        body.addView(details,u.lp(-1,-2));
        TextView status=u.text("",13,u.secondary,false);status.setGravity(Gravity.CENTER);
        status.setVisibility(View.GONE);status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE);
        status.setPadding(0,u.dp(10),0,0);body.addView(status,u.lp(-1,-2));u.space(body,18);
        LinearLayout actions=u.row();body.addView(actions,u.lp(-1,-2));
        TextView skip=u.action(L.t("忽略"),0,()->{
            prefs.edit().putLong("ignored",release.versionCode).apply();d.dismiss();
        });
        TextView install=u.action(L.t("更新"),2,()->{});
        actions.addView(skip,new LinearLayout.LayoutParams(0,-2,1));
        LinearLayout.LayoutParams right=new LinearLayout.LayoutParams(0,-2,1);right.leftMargin=u.dp(10);
        actions.addView(install,right);
        u.click(install,21,()->{
            if(!install.isEnabled())return;
            install.setEnabled(false);skip.setEnabled(false);actions.setAlpha(.6f);
            status.setVisibility(View.VISIBLE);status.setTextColor(u.accent);status.setText(L.t("下载并校验中…"));
            a.work(()->Updates.download(a,release),(apk,error)->{
                if(!d.isShowing())return;
                install.setEnabled(true);skip.setEnabled(true);actions.setAlpha(1);
                if(error!=null){status.setTextColor(u.red);status.setText(Timeline.preview(error,165));return;}
                if(!a.foreground){status.setText(L.t("请重新点击更新"));return;}
                d.dismiss();a.install(apk);
            });
        });
        ScrollView scroll=u.scroll();scroll.addView(body,new ScrollView.LayoutParams(-1,-2));
        d.setContentView(scroll);d.setCanceledOnTouchOutside(false);
        d.setOnDismissListener(ignored->{if(popup==d)popup=null;});
        popup=d;d.show();
        window.setLayout(Math.min(u.dp(390),a.getResources().getDisplayMetrics().widthPixels-u.dp(36)),-2);
        if(a.animate()){
            body.setAlpha(0);body.setScaleX(.87f);body.setScaleY(.87f);
            body.setTranslationY(u.dp(24));badge.setRotation(-70);
            body.animate().alpha(1).scaleX(1).scaleY(1).translationY(0).setDuration(400)
                .setInterpolator(new android.view.animation.OvershootInterpolator(.8f)).start();
            badge.animate().rotation(0).setDuration(490).setInterpolator(new android.view.animation.DecelerateInterpolator(2)).start();
        }
    }
    void close(){if(popup!=null)popup.dismiss();popup=null;pending=null;}
}
