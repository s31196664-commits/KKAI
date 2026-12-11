package com.kkai.mobile;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

final class Timeline {
    final ArrayList<Msg> messages=new ArrayList<>();
    static final class Msg {
        final String id, parent, filename, mime, ref, continuationId;
        final boolean user;
        final long when;
        String text; boolean unread;
        Msg(String id,boolean user,String parent,String text,String filename,String mime,String ref,long when){
            this(id,user,parent,text,filename,mime,ref,when,"");
        }
        Msg(String id,boolean user,String parent,String text,String filename,String mime,String ref,long when,String continuationId){
            this.continuationId=continuationId;this.id=id;this.user=user;this.parent=parent;this.text=text;
            this.filename=filename;this.mime=mime;this.ref=ref;this.when=when;
        }
        String summary(){return text.isEmpty()?(filename.isEmpty()?"":(mime.startsWith("image/")?"[图片] ":"[文件] ")+filename):text;}
        Msg copy(){Msg m=new Msg(id,user,parent,text,filename,mime,ref,when,continuationId);m.unread=unread;return m;}
    }
    Msg send(String text,String filename,String mime,String ref){
        Msg m=new Msg(UUID.randomUUID().toString(),true,"",text,filename,mime,ref,System.currentTimeMillis());
        messages.add(m);return m;
    }
    Msg continueFrom(String id,String label){
        Msg original=find(id);
        if(original==null||original.user)return null;
        Msg turn=new Msg(UUID.randomUUID().toString(),true,"",label,"","","",System.currentTimeMillis(),id);
        messages.add(turn);return turn;
    }
    int unread(){int n=0;for(Msg m:messages)if(!m.user&&m.unread)n++;return n;}
    boolean read(){boolean changed=false;for(Msg m:messages)if(m.unread){m.unread=false;changed=true;}return changed;}
    long lastUser(){for(int i=messages.size()-1;i>=0;i--)if(messages.get(i).user)return messages.get(i).when;return 0;}
    Msg find(String id){
        for(Msg m:messages)if(m.id.equals(id))return m;
        return null;
    }
    Msg userTurn(String id){
        Msg m=find(id);
        return m==null?null:m.user?m:find(m.parent);
    }
    Msg last(){return messages.isEmpty()?null:messages.get(messages.size()-1);}
    Msg lastReply(){for(int i=messages.size()-1;i>=0;i--)if(!messages.get(i).user)return messages.get(i);return null;}
    Msg reply(String userId,String text){
        Msg user=find(userId);if(user==null||!user.user)return null;
        int insert=messages.indexOf(user)+1;
        for(Msg m:messages){
            if(!m.user&&m.parent.equals(userId)){m.text=text;return m;}
        }
        Msg m=new Msg(UUID.randomUUID().toString(),false,userId,text,"","","",System.currentTimeMillis());
        messages.add(insert,m);return m;
    }
    Msg extend(String id,String addition){
        Msg m=find(id);if(m==null||m.user||addition.trim().isEmpty())return null;
        m.text=m.text.isEmpty()?addition.trim():m.text+"\n\n"+addition.trim();return m;
    }
    void edit(String id,String text){Msg m=find(id);if(m!=null)m.text=text;}
    void deleteReply(String id){Msg m=find(id);if(m!=null&&!m.user)messages.remove(m);}
    void withdraw(String id){
        Msg m=find(id);
        if(m!=null&&m.user)messages.removeIf(x->x.id.equals(id)||(!x.user&&x.parent.equals(id)));
    }
    List<Msg> context(String id){
        ArrayList<Msg> prefix=new ArrayList<>();
        Msg turn=userTurn(id);
        if(turn==null)return prefix;
        for(Msg m:messages){
            prefix.add(m.copy());
            if(m==turn)break;
        }
        return prefix;
    }
    static String preview(String text,int size){
        String normalized=text.replaceAll("[\\s\\p{Z}]+"," ").trim();
        if(normalized.codePointCount(0,normalized.length())<=size)return normalized;
        return normalized.substring(0,normalized.offsetByCodePoints(0,size))+"…";
    }
}

