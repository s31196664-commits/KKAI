package com.kkai.mobile;

import android.content.Context;
import android.graphics.*;
import android.graphics.drawable.*;
import android.os.Build;
import android.os.SystemClock;
import android.widget.ImageView;
import java.io.File;
import java.io.IOException;

final class GifWallpaper extends ImageView {
    private File path;
    private boolean resumed=true;
    private Bitmap cover;
    private Bitmap frosted;
    GifWallpaper(Context context){
        super(context);setScaleType(ScaleType.CENTER_CROP);setVisibility(GONE);
        setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    void show(File next){
        if(java.util.Objects.equals(path,next))return;
        pauseFrames();path=next;cover=frosted=null;setImageDrawable(null);setVisibility(GONE);
        if(next==null)return;
        MainActivity a=(MainActivity)getContext();
        a.work(()->decode(next),(result,error)->{
            if(!next.equals(path))return;
            if(error!=null||result==null){a.toast(L.t("这张 GIF 背景暂时读不到。"));return;}
            cover=result.cover;frosted=LiquidGlass.frost(cover);
            a.wallpaperView.setImageBitmap(cover);a.wallpaperView.setVisibility(VISIBLE);
            a.u.glassWallpaper=frosted;
            setImageDrawable(result.frames);setVisibility(VISIBLE);
            if(resumed)resumeFrames();
        });
    }
    Bitmap poster(){return cover;}
    Bitmap blurred(){return frosted;}
    void playback(boolean active){resumed=active;if(active)resumeFrames();else pauseFrames();}
    private void resumeFrames(){if(getDrawable() instanceof Animatable)((Animatable)getDrawable()).start();}
    private void pauseFrames(){if(getDrawable() instanceof Animatable)((Animatable)getDrawable()).stop();}
    private static final class Result {
        final Bitmap cover;final Drawable frames;
        Result(Bitmap cover,Drawable frames){this.cover=cover;this.frames=frames;}
    }
    private static Result decode(File path) throws IOException{
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inSampleSize=2;
        Bitmap cover=BitmapFactory.decodeFile(path.getPath(),opts);
        if(cover==null)throw new IOException("GIF poster failed");
        Drawable frames=null;
        if(Build.VERSION.SDK_INT>=28)try{
            frames=ImageDecoder.decodeDrawable(ImageDecoder.createSource(path),(decoder,info,source)->{
                int w=info.getSize().getWidth(),h=info.getSize().getHeight();
                int div=Math.max(1,(Math.max(w,h)+1079)/1080);
                if(div>1)decoder.setTargetSize(Math.max(1,w/div),Math.max(1,h/div));
            });
            if(frames instanceof AnimatedImageDrawable)((AnimatedImageDrawable)frames).setRepeatCount(AnimatedImageDrawable.REPEAT_INFINITE);
        }catch(IOException|RuntimeException unavailable){/* Try the legacy GIF path. */}
        if(frames==null){
            Movie movie=Movie.decodeFile(path.getPath());
            if(movie!=null)frames=new MovieFrames(movie);
        }
        if(frames==null)frames=new BitmapDrawable(null,cover);
        return new Result(cover,frames);
    }

    @SuppressWarnings("deprecation")
    private static final class MovieFrames extends Drawable implements Animatable,Runnable {
        private final Movie movie;
        private boolean running; private long start,elapsed;
        MovieFrames(Movie movie){this.movie=movie;}
        @Override public int getIntrinsicWidth(){return movie.width();}
        @Override public int getIntrinsicHeight(){return movie.height();}
        @Override public void draw(Canvas canvas){
            Rect b=getBounds();long t=running?elapsed+SystemClock.uptimeMillis()-start:elapsed;
            int duration=movie.duration();
            movie.setTime(duration>0?(int)(t%duration):0);
            int saved=canvas.save();canvas.translate(b.left,b.top);
            canvas.scale(b.width()/(float)Math.max(1,movie.width()),b.height()/(float)Math.max(1,movie.height()));
            movie.draw(canvas,0,0);canvas.restoreToCount(saved);
        }
        @Override public void setAlpha(int alpha){}
        @Override public void setColorFilter(ColorFilter cf){}
        @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
        @Override public void start(){if(!running){start=SystemClock.uptimeMillis();running=true;run();}}
        @Override public void stop(){if(running){elapsed+=SystemClock.uptimeMillis()-start;running=false;unscheduleSelf(this);}}
        @Override public boolean isRunning(){return running;}
        @Override public void run(){if(running){invalidateSelf();scheduleSelf(this,SystemClock.uptimeMillis()+32);}}
    }
}
