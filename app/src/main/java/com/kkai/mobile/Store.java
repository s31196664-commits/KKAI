package com.kkai.mobile;

import android.content.Context;
import android.util.AtomicFile;
import org.json.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

final class Store {
    static final class Person {
        final int id;
        String name="", persona="", examples="", idea="", avatar="", draft="", draftName="", draftMime="", draftRef="";
        boolean pinned=false;
        JSONObject memory=new JSONObject();
        // Opaque data from previous releases. Not rendered, synced, or sent to chat models.
        JSONArray archivedDiaries;
        final Timeline chat=new Timeline();
        Person(int id){ this.id=id; }
        String number(){ return String.format(Locale.ROOT,"%05d",id); }
    }
    final AtomicFile disk;
    final ArrayList<Person> people=new ArrayList<>();
    int next=1;
    String address="", model="", sealedKey="", wallpaper="", updateUrl="";
    String video="", gif="", userAvatar="", language="zh-CN"; boolean streaming=false, separateSend=true;
    int chatSize=15, memoryTurns=20, modelContext=0, customContext=0;
    boolean notifications=false;
    boolean retiredAutomationSettings;
    int totalUnread(){int n=0;for(Person p:people)n=Math.min(100,n+p.chat.unread());return n;}
    static final int[] FONT_SIZES={13,15,18,21,24};
    Reasoning.Config reasoning=Reasoning.UNSET;
    boolean dark=false, recovered=false;
    Store(Context c){
        File f=new File(c.getFilesDir(),"kkai-v1.json");
        disk=new AtomicFile(f);
        try {
            JSONObject root=new JSONObject(new String(disk.readFully(),StandardCharsets.UTF_8));
            next=Math.max(1,root.optInt("next",1)); dark=root.optBoolean("dark");
            address=root.optString("address"); model=root.optString("model"); sealedKey=root.optString("secret");
            reasoning=Reasoning.Config.read(root.optJSONObject("reasoning"));
            wallpaper=root.optString("wallpaper"); updateUrl=root.optString("updateUrl");
            language=root.optString("language","zh-CN");video=root.optString("video");streaming=root.optBoolean("streaming");
            separateSend=root.optBoolean("explicitSendButton",true);
            gif=root.optString("gif");userAvatar=root.optString("userAvatar");
            int size=root.optInt("chatSize",15);for(int option:FONT_SIZES)if(option==size)chatSize=size;
            memoryTurns=Math.max(1,Math.min(300,root.optInt("memoryTurns",20)));
            modelContext=MemoryEngine.validLimit(root.optInt("modelContext"));
            customContext=root.optInt("customContext")>=MemoryEngine.MIN_CUSTOM?MemoryEngine.validLimit(root.optInt("customContext")):0;
            notifications=root.optBoolean("notifications");
            retiredAutomationSettings=root.has("syncToken")||root.has("deviceId");
            JSONArray contacts=root.optJSONArray("contacts");
            if(contacts!=null) for(int i=0;i<contacts.length();i++){
                JSONObject s=contacts.getJSONObject(i); Person p=new Person(s.getInt("id"));
                p.name=s.optString("name");p.persona=s.optString("persona");p.examples=s.optString("examples");p.idea=s.optString("idea");
                p.avatar=s.optString("avatar");p.pinned=s.optBoolean("pinned");p.draft=s.optString("draft");
                p.draftName=s.optString("draftName");p.draftMime=s.optString("draftMime");p.draftRef=s.optString("draftRef");
                retiredAutomationSettings|=s.has("care")||s.has("diaryEnabled")||s.has("syncId")||s.has("careSince")||s.has("diarySince");
                JSONObject memory=s.optJSONObject("memory");if(memory!=null)p.memory=memory;
                p.archivedDiaries=s.optJSONArray("diaries");
                JSONArray list=s.optJSONArray("messages");
                if(list!=null) for(int j=0;j<list.length();j++){
                    JSONObject m=list.getJSONObject(j);
                    Timeline.Msg message=new Timeline.Msg(m.getString("id"),m.optBoolean("user"),
                       m.optString("parent"),m.optString("text"),m.optString("filename"),
                       m.optString("mime"),m.optString("ref"),m.optLong("when"),m.optString("continuation"));message.unread=!message.user&&m.optBoolean("unread");p.chat.messages.add(message);
                }
                people.add(p); next=Math.max(next,p.id+1);
            }
        } catch(FileNotFoundException e){ recovered=f.exists(); }
        catch(Exception e){
            recovered=true;
            if(f.exists()) f.renameTo(new File(c.getFilesDir(),"kkai-recovery-"+System.currentTimeMillis()+".json"));
            people.clear(); next=1; address=model=sealedKey=wallpaper=updateUrl=video=gif=userAvatar="";dark=false;reasoning=Reasoning.UNSET;
            language="zh-CN";chatSize=15;streaming=false;separateSend=true;retiredAutomationSettings=false;
        }
    }
    Person create(){Person p=new Person(next++);people.add(p);return p;}
    Person get(int id){for(Person p:people)if(p.id==id)return p;return null;}
    void save() throws Exception {
        JSONObject root=new JSONObject().put("next",next).put("dark",dark).put("address",address)
            .put("model",model).put("secret",sealedKey).put("reasoning",reasoning.json()).put("wallpaper",wallpaper).put("updateUrl",updateUrl).put("video",video).put("language",language).put("streaming",streaming).put("explicitSendButton",separateSend).put("gif",gif).put("userAvatar",userAvatar).put("chatSize",chatSize).put("memoryTurns",memoryTurns).put("modelContext",modelContext).put("customContext",customContext).put("notifications",notifications);
        JSONArray contacts=new JSONArray();
        for(Person p:people){
            JSONObject s=new JSONObject().put("id",p.id).put("name",p.name).put("persona",p.persona)
                .put("examples",p.examples).put("idea",p.idea).put("avatar",p.avatar).put("pinned",p.pinned).put("draft",p.draft)
                .put("draftName",p.draftName).put("draftMime",p.draftMime).put("draftRef",p.draftRef);
            s.put("memory",p.memory);
            if(p.archivedDiaries!=null&&p.archivedDiaries.length()>0)s.put("diaries",p.archivedDiaries);
            JSONArray messages=new JSONArray();
            for(Timeline.Msg m:p.chat.messages) messages.put(new JSONObject().put("id",m.id).put("user",m.user)
                .put("parent",m.parent).put("text",m.text).put("filename",m.filename)
                .put("mime",m.mime).put("ref",m.ref).put("when",m.when).put("continuation",m.continuationId).put("unread",m.unread));
            contacts.put(s.put("messages",messages));
        }
        byte[] bytes=root.put("contacts",contacts).toString().getBytes(StandardCharsets.UTF_8);
        FileOutputStream out=null;
        try{out=disk.startWrite();out.write(bytes);disk.finishWrite(out);}
        catch(Exception e){if(out!=null)disk.failWrite(out);throw e;}
    }
}

