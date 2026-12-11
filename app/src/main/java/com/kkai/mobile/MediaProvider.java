package com.kkai.mobile;

import android.content.ContentProvider;
import android.content.ContentValues;
import android.database.Cursor;
import android.database.MatrixCursor;
import android.net.Uri;
import android.os.ParcelFileDescriptor;
import android.provider.OpenableColumns;
import android.webkit.MimeTypeMap;
import java.io.File;
import java.io.FileNotFoundException;
import java.util.List;

public final class MediaProvider extends ContentProvider {
    @Override public boolean onCreate(){ return true; }
    private boolean capture(Uri uri) { return uri.getPathSegments().size()==2 && "capture".equals(uri.getPathSegments().get(0)); }
    private File resolve(Uri uri) {
        List<String> p=uri.getPathSegments();
        if (p.size()!=2) throw new IllegalArgumentException("Bad media path");
        if (capture(uri) && p.get(1).matches("photo-[0-9]{1,22}\\.jpg")) return new File(MediaFiles.directory(getContext(),true),p.get(1));
        if ("owned".equals(p.get(0))) return MediaFiles.file(getContext(),p.get(1));
        throw new IllegalArgumentException("Bad media path");
    }
    @Override public ParcelFileDescriptor openFile(Uri uri,String mode) throws FileNotFoundException {
        File f=resolve(uri);
        if(!f.isFile()) throw new FileNotFoundException();
        if(!"r".equals(mode) && !capture(uri)) throw new FileNotFoundException("Read-only");
        return ParcelFileDescriptor.open(f,ParcelFileDescriptor.parseMode(mode));
    }
    @Override public String getType(Uri uri){
        String name=resolve(uri).getName(); String ext=name.substring(name.lastIndexOf('.')+1);
        String mime=MimeTypeMap.getSingleton().getMimeTypeFromExtension(ext);
        return mime==null?"application/octet-stream":mime;
    }
    @Override public Cursor query(Uri uri,String[] projection,String selection,String[] args,String sort){
        File file=resolve(uri); String[] columns=projection==null?
            new String[]{OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE}:projection;
        MatrixCursor cursor=new MatrixCursor(columns);
        MatrixCursor.RowBuilder row=cursor.newRow();
        for(String column:columns) {
            if (OpenableColumns.DISPLAY_NAME.equals(column)) {
                String display=uri.getQueryParameter("display");
                row.add(display==null?file.getName():Timeline.preview(display,110));
            } else if (OpenableColumns.SIZE.equals(column)) row.add(file.length());
            else row.add(null);
        }
        return cursor;
    }
    @Override public Uri insert(Uri u,ContentValues values){ throw new UnsupportedOperationException(); }
    @Override public int delete(Uri u,String s,String[] a){ throw new UnsupportedOperationException(); }
    @Override public int update(Uri u,ContentValues v,String s,String[] a){ throw new UnsupportedOperationException(); }
}

