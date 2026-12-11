package com.kkai.mobile;

import android.graphics.*;
import android.view.*;
import java.util.function.Supplier;

/** Samples just the strip behind the floating rail, never the rail and its text. */
final class NavFrost extends View {
    final MainActivity host;
    final Supplier<View> preview;
    Bitmap tile;
    Canvas sample;
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    final Path clip=new Path();
    final RectF bounds=new RectF(); final Rect target=new Rect();
    final int[] rail=new int[2], pos=new int[2];
    int[] pixels,tmp;
    final ViewTreeObserver.OnScrollChangedListener scroll=this::refresh;
    NavFrost(MainActivity a,Supplier<View> next){
        super(a);host=a;preview=next;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        setClickable(false);
    }
    void refresh(){if(isShown())postInvalidateOnAnimation();}
    protected void onAttachedToWindow(){super.onAttachedToWindow();getViewTreeObserver().addOnScrollChangedListener(scroll);}
    protected void onDetachedFromWindow(){
        if(getViewTreeObserver().isAlive())getViewTreeObserver().removeOnScrollChangedListener(scroll);
        tile=null;sample=null;pixels=tmp=null;super.onDetachedFromWindow();
    }
    private void capture(View v){
        if(v==null||v.getVisibility()!=VISIBLE||v.getWidth()==0)return;
        v.getLocationInWindow(pos);
        int saved=sample.save();sample.translate(pos[0]-rail[0],pos[1]-rail[1]);
        if(sample.clipRect(0,0,v.getWidth(),v.getHeight()))v.draw(sample);
        sample.restoreToCount(saved);
    }
    // Two separable three-tap passes on an approximately 3dp grid. No full-screen bitmap.
    static void soften(int[] in,int[] scratch,int w,int h){
        for(int pass=0;pass<2;pass++){
            int[] src=pass==0?in:scratch,dst=pass==0?scratch:in;
            for(int y=0;y<h;y++)for(int x=0;x<w;x++){
                int i=y*w+x,l=src[pass==0?(x==0?i:i-1):(y==0?i:i-w)];
                int m=src[i],r=src[pass==0?(x==w-1?i:i+1):(y==h-1?i:i+w)];
                dst[i]=Color.rgb((Color.red(l)+2*Color.red(m)+Color.red(r))/4,
                    (Color.green(l)+2*Color.green(m)+Color.green(r))/4,
                    (Color.blue(l)+2*Color.blue(m)+Color.blue(r))/4);
            }
        }
    }
    protected void onDraw(Canvas c){
        int w=getWidth(),h=getHeight();if(w<2||h<2)return;
        int scale=Math.max(3,host.u.dp(3)),tw=Math.max(1,w/scale),th=Math.max(1,h/scale);
        if(tile==null||tile.getWidth()!=tw||tile.getHeight()!=th){
            tile=Bitmap.createBitmap(tw,th,Bitmap.Config.ARGB_8888);sample=new Canvas(tile);
            pixels=new int[tw*th];tmp=new int[pixels.length];
        }
        getLocationInWindow(rail);sample.drawColor(host.u.bg);
        int save=sample.save();sample.scale((float)tw/w,(float)th/h);
        capture(host.wallpaperView);capture(host.wallpaperWash);capture(host.page);
        View second=preview.get();if(second!=host.page)capture(second);
        sample.restoreToCount(save);
        tile.getPixels(pixels,0,tw,0,0,tw,th);soften(pixels,tmp,tw,th);tile.setPixels(pixels,0,tw,0,0,tw,th);
        int inset=host.u.dp(2),radius=host.u.dp(25);
        bounds.set(inset,inset,w-inset,h-inset);clip.reset();clip.addRoundRect(bounds,radius,radius,Path.Direction.CW);
        save=c.save();c.clipPath(clip);paint.setColor(Color.WHITE);paint.setAlpha(225);
        target.set(0,0,w,h);c.drawBitmap(tile,null,target,paint);c.drawColor(host.u.dark?0x60181818:0x55ffffff);
        c.restoreToCount(save);
    }
}
