package com.kkai.mobile;

import org.json.*;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.*;

final class MemoryEngine {
    static final int MIN_CUSTOM=131072,UNKNOWN_BUDGET=32768,MAX_BUDGET=10_000_000;
    interface Summarize { String run(String prior,String transcript) throws Exception; }
    static final class Context {
        final List<Timeline.Msg> recent;
        final JSONObject saved;
        final String notes;
        Context(List<Timeline.Msg> r,JSONObject s,String n){recent=r;saved=s;notes=n;}
    }
    static int validLimit(int n){return n>=512&&n<=MAX_BUDGET?n:0;}
    static int effective(int model,int custom){
        return model>0?(custom>0?Math.min(model,custom):model):custom>=MIN_CUSTOM?custom:UNKNOWN_BUDGET;
    }
    static int metadata(JSONObject shape){
        if(shape==null)return 0;
        String[] keys={"context_length","context_window","max_context_length","max_context_tokens","maxContextTokens","max_model_len","inputTokenLimit","num_ctx","n_ctx","max_position_embeddings"};
        for(String k:keys){int n=validLimit(shape.optInt(k));if(n>0)return n;}
        for(String key:new String[]{"top_provider","capabilities","limits","config","model_info","metadata"}){
            JSONObject child=shape.optJSONObject(key);if(child==null)continue;
            for(String k:keys){int n=validLimit(child.optInt(k));if(n>0)return n;}
        }
        return 0;
    }
    static int cost(String t){
        int digits=0,n=8;
        for(int i=0;i<t.length();){int c=t.codePointAt(i);i+=Character.charCount(c);
            if(c<128){if(Character.isLetterOrDigit(c))digits++;else if(!Character.isWhitespace(c))n++;}
            else n+=c>=0x3000?2:1;
        }
        return (digits+2)/3+n;
    }
    static int start(List<Timeline.Msg> h,int turns,int inputTokens){
        int rounds=0,left=h.size(),used=0;
        for(int i=h.size()-1;i>=0;i--){
            Timeline.Msg m=h.get(i);int charge=cost(m.text)+cost(m.filename)+12;
            if(rounds>=turns||used+charge>inputTokens)break;
            if(m.user)rounds++;used+=charge;left=i;
        }
        left=Math.min(Math.max(0,h.size()-1),left);
        while(left<h.size()-1&&!h.get(left).user)left++;
        return left;
    }
    static Context build(List<Timeline.Msg> h,int rounds,int ceiling,int fixed,JSONObject old,boolean update,Summarize summarize) throws Exception {
        if(h.isEmpty())return new Context(h,null,"");
        int usable=ceiling-Math.min(16384,Math.max(256,ceiling/8))-fixed;
        if(usable<cost(h.get(h.size()-1).text)+64)
            throw new java.io.IOException("这条消息和人设超过当前模型可用上下文。请缩短内容或更换模型。");
        int mem=Math.min(4096,Math.max(32,Math.min(usable/6,usable-cost(h.get(h.size()-1).text)-32)));
        int at=start(h,rounds,usable-mem);
        List<Timeline.Msg> recent=new ArrayList<>(h.subList(at,h.size()));
        if(at<=0)return new Context(recent,null,"");
        List<Timeline.Msg> early=h.subList(0,at);
        String hash=digest(early,early.size()),through=early.get(early.size()-1).id;
        if(hash.equals(old.optString("basis")))return new Context(recent,null,memo(old,h.get(h.size()-1).text,mem));
        int folded=0;String prior="";
        for(int i=0;i<early.size();i++)if(early.get(i).id.equals(old.optString("through"))){
            if(digest(early,i+1).equals(old.optString("basis"))){folded=i+1;prior=old.toString();}
            break;
        }
        JSONObject generated=null;
        if(prior.isEmpty()||early.size()-folded>=6||!update)try{
            String raw=summarize.run(prior,transcript(early,folded,Math.min(14000,Math.max(250,ceiling/4)))).trim();
            String fence=String.valueOf((char)96)+((char)96)+((char)96);
            if(raw.startsWith(fence)){int nl=raw.indexOf('\n'),end=raw.lastIndexOf(fence);if(nl>=0&&end>nl)raw=raw.substring(nl+1,end).trim();}
            JSONObject d=new JSONObject(raw);
            if(!d.optString("summary").trim().isEmpty()){
                JSONArray a=d.optJSONArray("facts");LinkedHashSet<String> facts=new LinkedHashSet<>();
                if(a!=null)for(int i=0;i<Math.min(60,a.length());i++)if(a.opt(i) instanceof String){
                    String v=clip(a.optString(i).trim(),180);if(!v.isEmpty())facts.add(v);
                }
                generated=new JSONObject().put("summary",clip(d.optString("summary"),1000)).put("facts",new JSONArray(facts))
                    .put("basis",hash).put("through",through);
            }
        }catch(Exception error){if(error instanceof InterruptedException)throw error;}
        if(generated!=null)return new Context(recent,update?generated:null,memo(generated,h.get(h.size()-1).text,mem));
        String fallback=clip(transcript(early,folded,2500),mem/2);
        String base=prior.isEmpty()?"":memo(old,h.get(h.size()-1).text,mem/2);
        return new Context(recent,null,clip(base+(fallback.isEmpty()?"":"\n待整理的旧对话摘录：\n"+fallback),mem));
    }
    static String transcript(List<Timeline.Msg> h,int from,int budget){
        ArrayList<String> parts=new ArrayList<>();int used=0;
        for(int i=h.size()-1;i>=from&&used<budget;i--){
            Timeline.Msg m=h.get(i);
            String next=clip((m.user?"User: ":"Assistant: ")+m.text+(m.filename.isEmpty()?"":" [附件："+m.filename+"]"),Math.min(1500,budget-used));
            if(next.isEmpty())break;
            used+=cost(next);parts.add(next);
        }
        Collections.reverse(parts);return String.join("\n",parts);
    }
    static String clip(String t,int tokens){
        if(tokens<1)return "";if(cost(t)<=tokens)return t;
        int low=0,hi=t.length();
        while(low<hi){int mid=(low+hi+1)/2;if(cost(t.substring(0,mid))<=tokens)low=mid;else hi=mid-1;}
        if(low>0&&Character.isHighSurrogate(t.charAt(low-1)))low--;
        return t.substring(0,low);
    }
    private static String memo(JSONObject data,String query,int budget){
        String summary=clip(data.optString("summary"),budget*2/3);JSONArray facts=data.optJSONArray("facts");
        if(facts==null||facts.length()==0)return summary;
        Set<String> terms=terms(query);ArrayList<String> selected=new ArrayList<>();
        for(int i=0;i<facts.length();i++){String v=facts.optString(i);if(!v.isEmpty())selected.add(v);}
        Collections.reverse(selected);selected.sort((x,y)->Integer.compare(overlap(terms,y),overlap(terms,x)));
        if(selected.size()>6)selected.subList(6,selected.size()).clear();
        return clip("早期对话摘要：\n"+summary+"\n相关长期事实：\n"+String.join("\n",selected),budget);
    }
    private static Set<String> terms(String v){
        Set<String> words=new HashSet<>();
        for(String word:v.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")){
            if(word.length()<2)continue;
            if(word.charAt(0)<128)words.add(word);
            else for(int i=0;i<word.length()-1&&words.size()<256;i++)words.add(word.substring(i,i+2));
            if(words.size()>=256)break;
        }
        return words;
    }
    private static int overlap(Set<String> a,String v){Set<String> b=terms(v);b.retainAll(a);return b.size();}
    private static String digest(List<Timeline.Msg> h,int end) throws Exception{
        MessageDigest md=MessageDigest.getInstance("SHA-256");
        for(int i=0;i<end;i++){Timeline.Msg m=h.get(i);md.update((m.id+"\u0000"+m.text+"\u0000"+m.filename+"\n").getBytes(StandardCharsets.UTF_8));}
        return Base64.getEncoder().encodeToString(md.digest());
    }
}
