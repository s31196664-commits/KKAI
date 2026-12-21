package com.kkai.mobile;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.LinearGradient;
import android.graphics.Outline;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.RectF;
import android.graphics.Shader;
import android.graphics.drawable.Drawable;
import android.view.View;

/** A beveled surface over a downsampled, pre-frosted copy of the user's wallpaper. */
final class LiquidGlass extends Drawable {
    final View owner, backdrop;
    final Bitmap frost;
    final boolean dark;
    final float radius, density;
    final Paint paint=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG|Paint.DITHER_FLAG);
    final RectF rim=new RectF(), inner=new RectF(), sample=new RectF();
    final Path clip=new Path(), edge=new Path();
    final int[] ownerXY=new int[2], backXY=new int[2];
    LinearGradient tint,border;
    LiquidGlass(View owner,View backdrop,Bitmap frost,boolean dark,float radius,float density){
        this.owner=owner;this.backdrop=backdrop;this.frost=frost;this.dark=dark;this.radius=radius;this.density=density;
    }
    static Bitmap snapshot(View stage,Bitmap fallback,float step){
        if(stage==null||stage.getWidth()<=0||stage.getHeight()<=0)return fallback;
        float scale=1f/Math.max(5,step);
        Bitmap sample=Bitmap.createBitmap(Math.max(1,Math.round(stage.getWidth()*scale)),
            Math.max(1,Math.round(stage.getHeight()*scale)),Bitmap.Config.ARGB_8888);
        try{
            Canvas canvas=new Canvas(sample);canvas.scale(scale,scale);
            stage.draw(canvas);
            return frost(sample);
        }catch(RuntimeException unsupported){
            // Hardware-only video layers may reject software drawing.
            return fallback;
        }finally{sample.recycle();}
    }
    static Bitmap frost(Bitmap source){
        if(source==null)return null;
        float ratio=Math.min(1,224f/Math.max(source.getWidth(),source.getHeight()));
        Bitmap small=Bitmap.createScaledBitmap(source,Math.max(1,Math.round(source.getWidth()*ratio)),
            Math.max(1,Math.round(source.getHeight()*ratio)),true);
        int w=small.getWidth(),h=small.getHeight();int[] in=new int[w*h],temp=new int[w*h];
        small.getPixels(in,0,w,0,0,w,h);
        blur(in,temp,w,h,2,true);blur(temp,in,w,h,2,false);
        return Bitmap.createBitmap(in,w,h,Bitmap.Config.ARGB_8888);
    }
    private static void blur(int[] in,int[] out,int w,int h,int rad,boolean horizontal){
        for(int y=0;y<h;y++)for(int x=0;x<w;x++){
            int r=0,g=0,b=0,count=0;
            for(int d=-rad;d<=rad;d++){
                int xx=horizontal?Math.max(0,Math.min(w-1,x+d)):x;
                int yy=horizontal?y:Math.max(0,Math.min(h-1,y+d));
                int c=in[yy*w+xx];r+=(c>>16)&255;g+=(c>>8)&255;b+=c&255;count++;
            }
            out[y*w+x]=0xff000000|((r/count)<<16)|((g/count)<<8)|(b/count);
        }
    }
    @Override protected void onBoundsChange(Rect bounds){
        rim.set(bounds);rim.inset(density*.6f,density*.6f);
        inner.set(rim);inner.inset(density*2,density*2);
        clip.reset();clip.addRoundRect(rim,radius,radius,Path.Direction.CW);
        edge.reset();edge.setFillType(Path.FillType.EVEN_ODD);edge.addRoundRect(rim,radius,radius,Path.Direction.CW);
        edge.addRoundRect(inner,Math.max(0,radius-2*density),Math.max(0,radius-2*density),Path.Direction.CW);
        boolean sample=frost!=null;
        tint=new LinearGradient(rim.left,rim.top,rim.left+rim.width()*.40f,Math.max(rim.top+1,rim.bottom),
            dark?(sample?new int[]{0xd1243545,0xb9162334,0xd7213444}:new int[]{0xee273a4f,0xd21b2c3c,0xe8233547}):
            (sample?new int[]{0xd9ffffff,0x98f6fcff,0xbfffffff}:new int[]{0xfaffffff,0xaaffffff,0xe2f8fffc}),
            new float[]{0,.49f,1},Shader.TileMode.CLAMP);
        border=new LinearGradient(rim.left,rim.top,rim.left+rim.width()*.35f,Math.max(rim.top+1,rim.bottom),
            dark?new int[]{0x74e0fff1,0x1de2fff9,0x478ac1b4}:new int[]{0xfdffffff,0x63ffffff,0x6287b6ab},
            new float[]{0,.59f,1},Shader.TileMode.CLAMP);
    }
    @Override public void draw(Canvas canvas){
        if(rim.isEmpty())return;
        canvas.save();canvas.clipPath(clip);paint.setStyle(Paint.Style.FILL);paint.setShader(null);
        if(frost!=null&&backdrop!=null&&backdrop.getWidth()>0&&backdrop.getHeight()>0){
            owner.getLocationOnScreen(ownerXY);backdrop.getLocationOnScreen(backXY);
            float k=Math.max(backdrop.getWidth()/(float)frost.getWidth(),backdrop.getHeight()/(float)frost.getHeight());
            float w=frost.getWidth()*k,h=frost.getHeight()*k;
            float left=backXY[0]-ownerXY[0]+(backdrop.getWidth()-w)/2;
            float top=backXY[1]-ownerXY[1]+(backdrop.getHeight()-h)/2;
            sample.set(left,top,left+w,top+h);paint.setAlpha(255);
            canvas.drawBitmap(frost,null,sample,paint);
            int refract=canvas.save();
            canvas.clipPath(edge);
            canvas.scale(1.035f,1.08f,rim.centerX(),rim.centerY());
            canvas.translate(density*1.9f,-density*1.2f);
            paint.setAlpha(211);
            canvas.drawBitmap(frost,null,sample,paint);
            canvas.restoreToCount(refract);
        }
        paint.setAlpha(255);paint.setShader(tint);canvas.drawRoundRect(rim,radius,radius,paint);
        paint.setShader(null);paint.setStyle(Paint.Style.STROKE);paint.setStrokeWidth(density);
        paint.setColor(dark?0x13ffffff:0x7effffff);
        if(!inner.isEmpty())canvas.drawRoundRect(inner,Math.max(0,radius-2*density),Math.max(0,radius-2*density),paint);
        canvas.restore();
        paint.setAlpha(255);paint.setShader(border);paint.setStrokeWidth(density*.93f);canvas.drawRoundRect(rim,radius,radius,paint);
        paint.setShader(null);paint.setStyle(Paint.Style.FILL);
    }
    @Override public void getOutline(Outline outline){outline.setRoundRect(getBounds(),radius);}
    @Override public void setAlpha(int alpha){paint.setAlpha(alpha);}
    @Override public void setColorFilter(ColorFilter filter){paint.setColorFilter(filter);}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}

