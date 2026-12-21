package com.kkai.mobile;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** A lightweight, resolution-independent background. The waves move only with the pager. */
final class Tide extends Drawable {
    private final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
    private final boolean dark;
    private final Path[] paths=new Path[4];
    private final Shader[] fill=new Shader[4];
    private Shader sky,haze;
    private float phase;
    Tide(boolean dark){this.dark=dark;}
    void position(float tab){
        if(phase==tab)return;
        phase=tab;invalidateSelf();
    }
    @Override protected void onBoundsChange(Rect b){
        float w=b.width(),h=b.height();
        if(w<1||h<1)return;
        sky=new LinearGradient(0,0,w*.25f,h,dark?new int[]{0xff101b28,0xff111c2a,0xff112e3d}:
            new int[]{0xfff5fbff,0xfff1f7fc,0xffd6eff9},null,Shader.TileMode.CLAMP);
        haze=new RadialGradient(w*.92f,-h*.03f,w*.83f,dark?0x70377282:0xb69af0e3,
            Color.TRANSPARENT,Shader.TileMode.CLAMP);
        float d=Math.min(w,h*.59f);
        wave(0,w,h,d, .36f,.04f,.68f,.45f,0x8598d3fc,0x22c1f8ee,0x732b527d,0x2021465b);
        wave(1,w,h,d, .53f,.87f,-.05f,.28f,0x6650dcbd,0x3850bae5,0x7530998a,0x3b257d95);
        wave(2,w,h,d, .23f,-.16f,.69f,.59f,0x44d0ffff,0x6a5399f3,0x28387ea8,0x7739569b);
        wave(3,w,h,d, .21f,.48f,-.12f,.16f,0x75ffffff,0x5340dbc7,0x54397e9b,0x6531a196);
    }
    private void wave(int n,float w,float h,float d,float a,float b,float c,float e,int dayA,int dayB,int nightA,int nightB){
        Path path=new Path();
        path.moveTo(-.44f*w,h-d*a);path.cubicTo(w*.34f,h-d*b,w*.65f,h-d*c,w*1.45f,h-d*e);
        path.lineTo(1.45f*w,h+d);path.lineTo(-w*.44f,h+d);path.close();
        paths[n]=path;
        fill[n]=new LinearGradient(0,h-d*.35f,w,h-d*.12f,dark?nightA:dayA,dark?nightB:dayB,Shader.TileMode.CLAMP);
    }
    @Override public void draw(Canvas c){
        Rect bounds=getBounds();
        if(bounds.isEmpty())return;
        paint.setStyle(Paint.Style.FILL);paint.setShader(sky);c.drawRect(bounds,paint);
        paint.setShader(haze);c.drawRect(bounds,paint);
        if(c.quickReject(0,bounds.height()*.45f,bounds.right,bounds.bottom,Canvas.EdgeType.AA))return;
        for(int i=0;i<paths.length;i++){
            int save=c.save();float dx=(phase-1)*(i%2==0?1:-1)*bounds.width()*(.1f+i*.038f);
            c.translate(dx,0);paint.setStyle(Paint.Style.FILL);paint.setShader(fill[i]);c.drawPath(paths[i],paint);
            paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(Math.max(1,bounds.width()*.0023f));
            paint.setShader(null);paint.setColor(dark?0x2843cecb:0x9effffff);c.drawPath(paths[i],paint);
            paint.setColor(Color.WHITE);c.restoreToCount(save);
        }
    }
    @Override public void setAlpha(int alpha){paint.setAlpha(alpha);}
    @Override public void setColorFilter(ColorFilter f){paint.setColorFilter(f);}
    @Override public int getOpacity(){return PixelFormat.OPAQUE;}
}
