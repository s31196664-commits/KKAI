package com.kkai.mobile;

import android.content.Context;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.view.Gravity;
import android.view.View;
import android.widget.*;

final class GlassUi {
    final Context c; final boolean dark; final int bg, ink, secondary, faint, accent, active, red, line;
    View glassBackdrop; Bitmap glassWallpaper;
    GlassUi(Context c,boolean dark){
        this.c=c;this.dark=dark;
        bg=dark?0xff151515:0xfffafafa; ink=dark?0xfff1f1f1:0xff1b1b1b;
        secondary=dark?0xffc7c7c7:0xff535353; faint=dark?0xffb1b1b1:0xff676767;
        accent=dark?0xffd0d0d0:0xff4f4f4f; active=dark?0xff3d3d3d:0xffeeeeee;
        red=dark?0xffffa9b1:0xffab223e; line=dark?0x38dbdbdb:0x27323232;
    }
    int dp(float n){return (int)(n*c.getResources().getDisplayMetrics().density+.5f);}
    TextView text(CharSequence t,float n,int color,boolean bold){
        TextView v=new TextView(c);v.setText(t);v.setTextSize(n);v.setTextColor(color);
        if(bold)v.setTypeface(android.graphics.Typeface.create("sans-serif-medium", Typeface.NORMAL));
        v.setIncludeFontPadding(false);
        return v;
    }
    TextView tag(CharSequence t){
        TextView v=text(t,11,accent,true);v.setLetterSpacing(.1f);return v;
    }
    LinearLayout col(){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.VERTICAL);return l;}
    LinearLayout row(){LinearLayout l=new LinearLayout(c);l.setOrientation(LinearLayout.HORIZONTAL);l.setGravity(Gravity.CENTER_VERTICAL);return l;}
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    LinearLayout.LayoutParams lp(int w,int h){return new LinearLayout.LayoutParams(w<0?w:dp(w),h<0?h:dp(h));}
    void space(LinearLayout l,int h){l.addView(new View(c),lp(1,h));}
    GradientDrawable rounded(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    GradientDrawable glass(int radius,int mode){
        int[] colors;
        if(dark)colors=mode==2?new int[]{0xe7464646,0xe5373737}:new int[]{0xe32e2e2e,0xdb242424};
        else colors=mode==2?new int[]{0xffffffff,0xf4ffffff}:new int[]{0xf0ffffff,0xcaffffff};
        GradientDrawable g=new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,colors);
        g.setCornerRadius(dp(radius));g.setStroke(dp(1),mode==2?(dark?0x58d0d0d0:0x50888888):
            (dark?0x33b8b8b8:0x20c4c4c4));
        return g;
    }
    void clearPlate(View view,int radius,int fill,int border){
        GradientDrawable plate=rounded(fill,radius);plate.setStroke(dp(1),border);
        view.setBackground(plate);
    }
    void surface(View v,int r,int mode,int elevation){
        v.setBackground(mode==0?new LiquidGlass(v,glassBackdrop,glassWallpaper,dark,dp(r),c.getResources().getDisplayMetrics().density):glass(r,mode));
        if(elevation>0)v.setElevation(dp(Math.min(elevation,mode==0?4:2)));
        if(!dark && android.os.Build.VERSION.SDK_INT>=28) {v.setOutlineAmbientShadowColor(0xffa8a8a8);v.setOutlineSpotShadowColor(0xff929292);}
    }
    void click(View v,int radius,Runnable action){
        v.setClickable(true);v.setFocusable(true);v.setOnClickListener(x->action.run());
        v.setForeground(new RippleDrawable(ColorStateList.valueOf(dark?0x33d6d6d6:0x25565656),null,rounded(0xffffffff,radius)));
    }
    TextView action(String label,int mode,Runnable cb){
        Button v=new Button(c);
        v.setText(label);v.setAllCaps(false);v.setTextSize(14);v.setTextColor(mode==3?red:(mode==2?accent:ink));
        v.setTypeface(Typeface.create("sans-serif-medium",Typeface.NORMAL));v.setIncludeFontPadding(false);
        v.setStateListAnimator(null);v.setMinWidth(0);v.setMinimumWidth(0);
        v.setGravity(Gravity.CENTER);pad(v,14,10);v.setMinHeight(dp(48));
        surface(v,17,mode,1);click(v,17,cb);return v;
    }
    View iconButton(String icon,String label,Runnable cb){
        FrameLayout box=new FrameLayout(c);
        box.setContentDescription(label);box.setMinimumHeight(dp(48));box.setMinimumWidth(dp(48));
        surface(box,24,0,1);click(box,24,cb);
        FrameLayout.LayoutParams lp=new FrameLayout.LayoutParams(dp(22),dp(22),Gravity.CENTER);
        box.addView(new Icon(c,icon,ink),lp);return box;
    }
    void rule(LinearLayout l){View v=new View(c);v.setBackgroundColor(line);l.addView(v,new LinearLayout.LayoutParams(-1,dp(1)));}
    ScrollView scroll(){
        ScrollView s=new ScrollView(c);s.setFillViewport(false);s.setClipToPadding(false);s.setVerticalScrollBarEnabled(false);return s;
    }
    Drawable backdrop(){
        return new Drawable(){
            final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.DITHER_FLAG);
            @Override public void draw(Canvas canvas){
                Rect r=getBounds();if(r.isEmpty())return;
                p.setShader(new LinearGradient(r.left,r.top,r.left,r.bottom,bg,dark?0xff1c1c1c:0xfff9f9f9,Shader.TileMode.CLAMP));
                canvas.drawRect(r,p);
            }
            @Override public void setAlpha(int a){p.setAlpha(a);}
            @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
            @Override public int getOpacity(){return PixelFormat.OPAQUE;}
        };
    }
    static final class Icon extends View {
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        final String kind; final int color;
        Icon(Context c,String k,int color){super(c);kind=k;this.color=color;setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
        void poly(Canvas c,float... xy){Path path=new Path();path.moveTo(xy[0],xy[1]);for(int i=2;i<xy.length;i+=2)path.lineTo(xy[i],xy[i+1]);c.drawPath(path,p);}
        @Override protected void onDraw(Canvas c){
            float n=Math.min(getWidth(),getHeight())/24f;c.save();
            c.translate((getWidth()-24*n)/2,(getHeight()-24*n)/2);c.scale(n,n);
            p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.65f);p.setStrokeJoin(Paint.Join.ROUND);p.setStrokeCap(Paint.Cap.ROUND);
            Path q=new Path();
            switch(kind){
                case "chat": q.moveTo(5,18);q.lineTo(3,21);q.lineTo(3,14);q.cubicTo(0,7,6,3,12,3);q.cubicTo(18,3,21,7,21,11);q.cubicTo(21,16,16,20,7,18);q.close();c.drawPath(q,p);poly(c,7,10,17,10);poly(c,7,13,13,13);break;
                case "people": c.drawCircle(9,7,3,p);q.moveTo(2.5f,20);q.lineTo(2.5f,17);q.cubicTo(3,12,14,12,15.5f,17);q.lineTo(15.5f,20);q.close();c.drawPath(q,p);q.reset();q.moveTo(16,4);q.cubicTo(21,4,21,11,16,11);q.moveTo(18,14);q.cubicTo(21,15,22,17,22,20);c.drawPath(q,p);break;
                case "settings": c.drawRoundRect(3,3,21,21,5,5,p);poly(c,6,8,10,8);poly(c,14,8,18,8);poly(c,6,16,14,16);poly(c,18,16,19,16);c.drawCircle(12,8,2,p);c.drawCircle(16,16,2,p);break;
                case "back": poly(c,14,5,7,12,14,19);poly(c,7,12,20,12);break;
                case "bottom": poly(c,5,10,12,17,19,10);poly(c,6,21,18,21);break;
                case "next": poly(c,9,6,15,12,9,18);break;
                case "plus": poly(c,12,4,12,20);poly(c,4,12,20,12);break;
                case "close": poly(c,6,6,18,18);poly(c,6,18,18,6);break;
                case "search": c.drawCircle(10,10,6,p);poly(c,14.5f,14.5f,20.5f,20.5f);break;
                case "more": p.setStyle(Paint.Style.FILL);for(int i=5;i<=19;i+=7)c.drawCircle(i,12,1.6f,p);break;
                case "spark": poly(c,11,2,13.5f,9,20,11.5f,13.5f,14,11,21,8.5f,14,2,11.5f,8.5f,9,11,2);poly(c,19,3,19,8);poly(c,17,5.5f,21,5.5f);break;
                case "photo": c.drawRoundRect(3,4,21,20,3,3,p);c.drawCircle(9,9,1.7f,p);poly(c,4,17,9,13,12,15,16,11,20,15);break;
                case "camera": poly(c,4,7,7,7,9,4,15,4,17,7,20,7,21,8,21,19,20,20,4,20,3,19,3,8,4,7);c.drawCircle(12,13.5f,3.5f,p);break;
                case "file": poly(c,5,3,14,3,19,8,19,21,5,21,5,3);poly(c,14,3,14,8,19,8);poly(c,8,13,16,13);poly(c,8,17,14,17);break;
                case "key": c.drawCircle(8,9,4.4f,p);poly(c,12,12,20,20,22,18,20,16,18,18);break;
                case "palette": c.drawCircle(12,12,9,p);p.setStyle(Paint.Style.FILL);c.drawCircle(8,10,1.4f,p);c.drawCircle(12,7,1.4f,p);c.drawCircle(16,10,1.4f,p);p.setStyle(Paint.Style.STROKE);poly(c,9,16,15,16);break;
                case "info": c.drawCircle(12,12,9,p);p.setStyle(Paint.Style.FILL);c.drawCircle(12,7,1,p);p.setStyle(Paint.Style.STROKE);poly(c,12,11,12,17);break;
                case "update": c.drawArc(4,4,20,20,42,260,false,p);poly(c,17,4,17,9,22,9);break;
                case "send": poly(c,3,4,22,12,3,20,6,12,3,4);poly(c,6,12,22,12);break;
                case "pin": poly(c,9,3,17,3,16,9,19,13,19,15,6,15,6,13,9,9,9,3);poly(c,12.5f,15,12.5f,22);break;
                case "brand": poly(c,3,5,3,19);poly(c,3,14,9,9);poly(c,5,12,10,19);poly(c,13,5,13,19);poly(c,13,14,19,9);poly(c,15,12,20,19);c.drawPoint(21,5,p);break;
                default: c.drawCircle(12,12,8,p);break;
            }
            c.restore();
        }
    }
}

