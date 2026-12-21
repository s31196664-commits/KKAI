package com.kkai.mobile;

import android.content.Context;
import android.graphics.*;
import android.view.View;

/** Decorative thumbnails for the two media routes, drawn in a 112 by 105 viewport. */
final class StudioArt extends View {
    private final boolean video;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Path shape=new Path();
    private final Shader sky;
    StudioArt(Context context,boolean movie){
        super(context);
        video=movie;
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        sky=new LinearGradient(22,30,87,86,movie?0xffc2b6ff:0xff85edd2,
            movie?0xff6446d8:0xff008789,Shader.TileMode.CLAMP);
    }
    @Override protected void onDraw(Canvas c){
        c.save();c.scale(getWidth()/112f,getHeight()/105f);
        p.setStyle(Paint.Style.FILL);p.setColor(video?0x26866aff:0x2678cfbc);
        c.drawCircle(56,52,49,p);c.rotate(12,56,52);
        p.setColor(video?0x978a72f2:0x9710ab9a);
        c.drawRoundRect(23,14,96,80,15,15,p);
        c.rotate(-21,56,52);p.setColor(Color.WHITE);p.setShader(sky);
        c.drawRoundRect(13,26,92,89,14,14,p);
        p.setShader(null);
        if(video){
            p.setColor(0x9fffffff);
            for(int x=23;x<=78;x+=11){
                c.drawRoundRect(x,32,x+6,36,1,1,p);
                c.drawRoundRect(x,79,x+6,83,1,1,p);
            }
            shape.reset();shape.moveTo(45,45);shape.lineTo(65,57.5f);shape.lineTo(45,70);shape.close();
            p.setColor(Color.WHITE);p.setStrokeJoin(Paint.Join.ROUND);
            p.setStyle(Paint.Style.FILL_AND_STROKE);p.setStrokeWidth(4);c.drawPath(shape,p);
        }else{
            p.setColor(0xfffff1ad);c.drawCircle(35,44,8,p);
            shape.reset();shape.moveTo(13,72);shape.quadTo(34,49,52,64);
            shape.lineTo(92,75);shape.quadTo(92,89,78,89);shape.lineTo(27,89);
            shape.quadTo(13,89,13,75);shape.close();p.setColor(0x8ae1ffef);c.drawPath(shape,p);
            shape.reset();shape.moveTo(14,80);shape.cubicTo(40,84,55,37,74,50);
            shape.lineTo(92,63);shape.lineTo(92,75);shape.quadTo(92,89,78,89);
            shape.lineTo(27,89);shape.quadTo(17,89,14,80);
            p.setColor(0xff0b8883);c.drawPath(shape,p);
        }
        p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f);p.setColor(0xe0ffffff);
        c.drawRoundRect(13,26,92,89,14,14,p);
        c.restore();
    }
}
