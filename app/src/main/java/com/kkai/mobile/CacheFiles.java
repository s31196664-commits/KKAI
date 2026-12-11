package com.kkai.mobile;
import android.content.Context;
import java.io.*;
import java.nio.file.Files;

final class CacheFiles {
    private CacheFiles(){}
    static long clean(Context c) throws IOException {
        File root=c.getCacheDir().getCanonicalFile();long freed=0;
        long stale=System.currentTimeMillis()-60*60*1000L;
        for(String kind:new String[]{"kkai-updates","capture"}){
            File dir=new File(root,kind);
            if(!dir.equals(dir.getCanonicalFile()))continue;
            File[] files=dir.listFiles();
            if(files==null)continue;
            for(File f:files)if(f.isFile()&&!Files.isSymbolicLink(f.toPath())&&f.lastModified()<stale&&
                 f.getName().matches(kind.equals("capture")?"photo-.*[.]jpg":".*[.]apk")){
                long bytes=f.length();if(f.delete())freed+=bytes;
            }
        }
        return freed;
    }
}
