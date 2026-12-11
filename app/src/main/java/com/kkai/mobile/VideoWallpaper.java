package com.kkai.mobile;

import android.content.Context;
import android.graphics.*;
import android.media.MediaPlayer;
import android.media.MediaMetadataRetriever;
import android.view.*;
import java.io.File;

final class VideoWallpaper extends TextureView implements TextureView.SurfaceTextureListener {
    private File file;private MediaPlayer player;private Surface output;
    private boolean resumed=true,ready,failed;private Bitmap cover;
    VideoWallpaper(Context c){super(c);setOpaque(false);setVisibility(GONE);setSurfaceTextureListener(this);}
    boolean use(File next){
        if(java.util.Objects.equals(file,next))return file!=null&&!failed;
        close();file=next;failed=false;cover=null;setAlpha(0);setVisibility(next==null?GONE:VISIBLE);
        if(next!=null){
            MainActivity app=(MainActivity)getContext();
            app.work(()->posterFor(next),(bitmap,error)->{
                if(error!=null||bitmap==null)return;
                if(!next.equals(file)){bitmap.recycle();return;}
                cover=bitmap;
                app.wallpaperView.setImageBitmap(cover);app.wallpaperView.setVisibility(VISIBLE);
            });
            if(isAvailable())start(getSurfaceTexture());
        }
        return next!=null&&!failed;
    }
    Bitmap poster(){return cover;}
    private static Bitmap posterFor(File path){
        if(android.os.Build.VERSION.SDK_INT<27)return null;
        MediaMetadataRetriever r=new MediaMetadataRetriever();
        try{
            r.setDataSource(path.getPath());
            return r.getScaledFrameAtTime(0,MediaMetadataRetriever.OPTION_CLOSEST_SYNC,288,512);
        }catch(Exception ignored){return null;}
        finally{try{r.release();}catch(Exception ignored){}}
    }
    void resumePlayback(){resumed=true;if(ready&&player!=null)player.start();}
    void pausePlayback(){resumed=false;if(ready&&player!=null&&player.isPlaying())player.pause();}
    void close(){ready=false;if(player!=null){player.release();player=null;}if(output!=null){output.release();output=null;}}
    private void start(SurfaceTexture s){
        if(file==null||failed||s==null||player!=null)return;
        try{
            output=new Surface(s);MediaPlayer m=new MediaPlayer();player=m;m.setSurface(output);
            m.setDataSource(file.getPath());m.setLooping(true);m.setVolume(0,0);
            m.setOnErrorListener((p,w,e)->{if(player==p)fail();return true;});
            m.setOnVideoSizeChangedListener((p,w,h)->{if(player==p)crop(w,h);});
            m.setOnPreparedListener(p->{if(player==p){ready=true;crop(p.getVideoWidth(),p.getVideoHeight());if(resumed)p.start();}});
            m.prepareAsync();
        }catch(Exception e){fail();}
    }
    private void fail(){failed=true;close();setVisibility(GONE);if(getContext() instanceof MainActivity)((MainActivity)getContext()).toast(L.t("这段视频暂时无法播放。"));}
    private void crop(int w,int h){
        if(w<1||h<1||getWidth()<1||getHeight()<1)return;
        float factor=(w/(float)h)/(getWidth()/(float)getHeight());
        Matrix m=new Matrix();m.setScale(Math.max(1,factor),Math.max(1,1/factor),getWidth()/2f,getHeight()/2f);setTransform(m);
    }
    public void onSurfaceTextureAvailable(SurfaceTexture s,int w,int h){start(s);}
    public void onSurfaceTextureSizeChanged(SurfaceTexture s,int w,int h){if(ready&&player!=null)crop(player.getVideoWidth(),player.getVideoHeight());}
    public boolean onSurfaceTextureDestroyed(SurfaceTexture s){close();setAlpha(0);return true;}
    public void onSurfaceTextureUpdated(SurfaceTexture s){if(getAlpha()==0)setAlpha(1);}
}
