package com.kkai.mobile;

import android.content.Context;
import android.database.Cursor;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.media.ExifInterface;
import android.net.Uri;
import android.provider.OpenableColumns;
import java.io.*;
import java.util.Locale;
import java.util.UUID;

final class MediaFiles {
    static final int MAX_ATTACHMENT = 8 * 1024 * 1024;
    static final class Imported {
        final String name, mime, ref;
        Imported(String name, String mime, String ref) { this.name=name; this.mime=mime; this.ref=ref; }
    }
    static File directory(Context c, boolean capture) {
        File root = new File(capture ? c.getCacheDir() : c.getFilesDir(), capture ? "capture" : "media");
        root.mkdirs();
        return root;
    }
    static File file(Context c, String ref) {
        if (ref==null || !ref.matches("[a-f0-9-]{36}\\.[a-z0-9]{1,10}")) throw new IllegalArgumentException("媒体标识不正确");
        return new File(directory(c,false),ref);
    }
    static File capture(Context c) throws IOException {
        return File.createTempFile("photo-", ".jpg", directory(c,true));
    }
    static Uri share(Context c, File f, boolean capture) {
        return Uri.parse("content://" + c.getPackageName() + ".media").buildUpon()
                .appendPath(capture ? "capture" : "owned").appendPath(f.getName()).build();
    }
    static InputStream input(Context c, Uri uri) throws IOException {
        InputStream stream=c.getContentResolver().openInputStream(uri);
        if (stream==null) throw new IOException("读不到选中的文件");
        return stream;
    }
    static Imported importDocument(Context c, Uri uri, boolean imageOnly) throws IOException {
        String name="附件", mime=c.getContentResolver().getType(uri);
        try (Cursor cursor=c.getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)) {
            if(cursor!=null && cursor.moveToFirst() && cursor.getString(0)!=null) name=cursor.getString(0);
        } catch (RuntimeException ignored) {}
        name=Timeline.preview(name.replaceAll("[\\p{Cntrl}/\\\\]", "_"), 110);
        if(mime==null || mime.isEmpty()) {
            int dot=name.lastIndexOf('.');
            if(dot!=-1) mime=android.webkit.MimeTypeMap.getSingleton().getMimeTypeFromExtension(name.substring(dot+1).toLowerCase(Locale.ROOT));
        }
        if(mime==null || mime.isEmpty()) mime="application/octet-stream";
        if(imageOnly || mime.startsWith("image/")) {
            int dim=imageOnly ? 1600 : 1800;
            Bitmap bmp=decode(c,uri,dim);
            File dest=file(c, UUID.randomUUID()+".jpg");
            try(OutputStream out=new FileOutputStream(dest)) {
                if(!bmp.compress(Bitmap.CompressFormat.JPEG,88,out)) throw new IOException("图片保存失败");
            } catch(IOException e) { dest.delete(); throw e; }
            finally { bmp.recycle(); }
            int dot=name.lastIndexOf('.');
            return new Imported((dot>0?name.substring(0,dot):name)+".jpg","image/jpeg",dest.getName());
        }
        String ext = name.lastIndexOf('.') < 0 ? "" : name.substring(name.lastIndexOf('.')+1).toLowerCase(Locale.ROOT);
        if (!ext.matches("[a-z0-9]{1,10}")) ext="dat";
        File dest=file(c, UUID.randomUUID()+"."+ext);
        try(InputStream in=input(c,uri); OutputStream out=new FileOutputStream(dest)){
            long length=copy(in,out,MAX_ATTACHMENT);
            if(length==0) throw new IOException("选中的文件是空的");
        } catch(IOException e){ dest.delete(); throw e; }
        return new Imported(name,mime,dest.getName());
    }
    static Imported importGif(Context c,Uri uri) throws IOException {
        final int max=15*1024*1024;
        File dest=file(c,UUID.randomUUID()+".gif");
        try{
            try(BufferedInputStream in=new BufferedInputStream(input(c,uri));OutputStream out=new FileOutputStream(dest)){
                byte[] signature=new byte[6];in.mark(6);new DataInputStream(in).readFully(signature);in.reset();
                String type=new String(signature,java.nio.charset.StandardCharsets.US_ASCII);
                if(!"GIF87a".equals(type)&&!"GIF89a".equals(type))throw new IOException(L.t("请选择有效的 GIF 文件。"));
                byte[] chunk=new byte[16384];int count=0,n;
                while((n=in.read(chunk))!=-1){
                    if(count+n>max)throw new IOException(L.t("GIF 背景最多 15 MB。"));
                    out.write(chunk,0,n);count+=n;
                }
            }
            BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
            BitmapFactory.decodeFile(dest.getPath(),bounds);
            int w=bounds.outWidth,h=bounds.outHeight;
            if(w<1||h<1)throw new IOException(L.t("请选择有效的 GIF 文件。"));
            if(w>2560||h>2560||(long)w*h>3_145_728)throw new IOException(L.t("GIF 分辨率过大，请缩小后重试。"));
            return new Imported("GIF","image/gif",dest.getName());
        }catch(IOException|RuntimeException error){dest.delete();throw error;}
    }
    static Imported importVideo(Context c,Uri uri) throws IOException {
        File dest=file(c,UUID.randomUUID()+".mp4");
        try {
            try(InputStream in=input(c,uri);OutputStream out=new FileOutputStream(dest)){
                if(copy(in,out,60*1024*1024)==0)throw new IOException("选中的视频是空的。");
            }catch(IOException e) {
                if(dest.length()>=59L*1024*1024)throw new IOException("视频背景最多 60 MB。");
                throw e;
            }
            android.media.MediaMetadataRetriever r=new android.media.MediaMetadataRetriever();
            try{
                r.setDataSource(dest.getPath());
                if(!"yes".equals(r.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_HAS_VIDEO)))
                    throw new IOException("请选择可播放的视频文件。");
            }catch(RuntimeException e){throw new IOException("请选择可播放的视频文件。");}
            finally{try{r.release();}catch(Exception ignored){}}
            return new Imported("视频背景","video/mp4",dest.getName());
        }catch(IOException e){dest.delete();throw e;}
    }
    static Bitmap decode(Context c, Uri uri, int max) throws IOException {
        BitmapFactory.Options bounds=new BitmapFactory.Options();
        bounds.inJustDecodeBounds=true;
        try(InputStream in=input(c,uri)) { BitmapFactory.decodeStream(in,null,bounds); }
        if(bounds.outWidth<=0 || bounds.outHeight<=0) throw new IOException("该文件不是可读取的图片");
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inSampleSize=1;
        while(Math.max(bounds.outWidth,bounds.outHeight)/(long)opts.inSampleSize>max*2L) opts.inSampleSize*=2;
        Bitmap b;
        try(InputStream in=input(c,uri)) { b=BitmapFactory.decodeStream(in,null,opts); }
        if(b==null) throw new IOException("图片解码失败");
        int orientation=ExifInterface.ORIENTATION_NORMAL;
        try(InputStream in=input(c,uri)) { orientation=new ExifInterface(in).getAttributeInt(ExifInterface.TAG_ORIENTATION,1); }
        catch(IOException | RuntimeException ignored) {}
        Matrix m=new Matrix();
        switch(orientation){
            case 2: m.setScale(-1,1); break;
            case 3: m.setRotate(180); break;
            case 4: m.setScale(1,-1); break;
            case 5: m.setRotate(90); m.postScale(-1,1); break;
            case 6: m.setRotate(90); break;
            case 7: m.setRotate(270); m.postScale(-1,1); break;
            case 8: m.setRotate(270); break;
            default: break;
        }
        int size=Math.max(b.getWidth(),b.getHeight());
        if(size>max) m.postScale(max/(float)size,max/(float)size);
        if(!m.isIdentity()) {
            Bitmap transformed=Bitmap.createBitmap(b,0,0,b.getWidth(),b.getHeight(),m,true);
            if(transformed!=b) b.recycle();
            b=transformed;
        }
        return b;
    }
    static byte[] bytes(Context c, String ref) throws IOException {
        try(InputStream in=new FileInputStream(file(c,ref)); ByteArrayOutputStream out=new ByteArrayOutputStream()){
            copy(in,out,MAX_ATTACHMENT);
            return out.toByteArray();
        }
    }
    static long copy(InputStream in, OutputStream out, int max) throws IOException {
        long total=0; byte[] chunk=new byte[16384]; int n;
        while((n=in.read(chunk))!=-1) {
            total+=n;
            if(total>max) throw new IOException("文件超过 8 MB，请压缩后重试");
            out.write(chunk,0,n);
        }
        return total;
    }
    static void remove(Context c,String ref) {
        if(ref==null || ref.isEmpty()) return;
        try { file(c,ref).delete(); } catch(IllegalArgumentException ignored) {}
    }
}

