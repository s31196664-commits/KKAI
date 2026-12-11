package com.kkai.mobile;
import android.content.Context;
import android.os.Build;
import android.view.WindowInsets;
import android.widget.FrameLayout;

/** Let content resize around the IME while keeping the background in window coordinates. */
final class WallpaperStage extends FrameLayout {
    private int width, fullHeight, rotation=-1;
    WallpaperStage(Context c){super(c);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);}
    @Override protected void onMeasure(int w,int h){
        int x=MeasureSpec.getSize(w),y=MeasureSpec.getSize(h);
        int direction=getResources().getConfiguration().orientation;
        WindowInsets in=getRootWindowInsets();
        boolean ime=Build.VERSION.SDK_INT>=30&&in!=null&&in.isVisible(WindowInsets.Type.ime());
        if(x!=width||rotation!=direction){width=x;rotation=direction;fullHeight=y;}
        if(y>fullHeight)fullHeight=y;
        // Reset on non-IME window resizing, including multi-window (API 30+).
        if(Build.VERSION.SDK_INT>=30&&in!=null&&!ime&&fullHeight-y<getResources().getDisplayMetrics().density*120){fullHeight=y;}
        super.onMeasure(w,MeasureSpec.makeMeasureSpec(fullHeight,MeasureSpec.EXACTLY));
        setMeasuredDimension(x,fullHeight);
    }
}
