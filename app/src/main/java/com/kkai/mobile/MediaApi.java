package com.kkai.mobile;

import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.Locale;
import org.json.*;

/** One cancellable generation. Only calls to the configured API origin receive credentials. */
final class MediaApi {
    private volatile boolean stopped;
    private volatile HttpURLConnection active;
    private static final int MB=1024*1024;

    static URI endpoint(String input,boolean video){
        String value=input.trim();
        if(value.isEmpty())throw new IllegalArgumentException("请填写服务地址");
        try{
            if(!value.contains("://")){
                URI probe=new URI("http://"+value);
                value=(probe.getHost()!=null&&AiApi.isLocalHttpHost(probe.getHost())?"http://":"https://")+value;
            }
            URI url=new URI(value);
            if(!web(url)||url.getRawQuery()!=null||url.getRawAuthority().endsWith(":"))throw new IllegalArgumentException();
            String path=url.getRawPath().replaceAll("/+$","");
            String suffix=video?"/videos":"/images/generations";
            if(path.isEmpty())path="/v1"+suffix;
            else if(path.endsWith("/v1"))path+=suffix;
            return new URI(url.getScheme().toLowerCase(Locale.ROOT)+"://"+url.getRawAuthority()+path);
        }catch(Exception bad){throw new IllegalArgumentException("请输入 HTTP 或 HTTPS 服务地址，不能包含账号、查询参数或片段");}
    }
    private static boolean web(URI uri){
        return ("http".equalsIgnoreCase(uri.getScheme())||"https".equalsIgnoreCase(uri.getScheme()))
            &&uri.getHost()!=null&&uri.getRawUserInfo()==null&&uri.getRawFragment()==null
            &&uri.getPort()!=0&&uri.getPort()<=65535;
    }
    boolean cancelled(){return stopped;}
    private static String field(JSONObject object,String key,String fallback){
        return object.isNull(key)?fallback:object.optString(key,fallback);
    }
    void cancel(){
        stopped=true;
        HttpURLConnection conn=active;
        if(conn!=null)new Thread(conn::disconnect,"media-stop").start();
    }
    private void check()throws InterruptedIOException{
        if(stopped||Thread.currentThread().isInterrupted())throw new InterruptedIOException("已停止等待");
    }
    String generate(String address,String key,String model,String prompt,boolean video,File dest)throws Exception{
        boolean ok=false;
        try{
            URI base=endpoint(address,video),url=base;
            if(prompt.trim().isEmpty())throw new IllegalArgumentException("请先写下画面描述");
            JSONObject args=new JSONObject().put("prompt",prompt.trim());
            if(!model.trim().isEmpty())args.put("model",model.trim());
            byte[] post=args.toString().getBytes(StandardCharsets.UTF_8);
            String id="";boolean received=false;
            int redirects=0;
            boolean download=false;
            long deadline=System.nanoTime()+900_000_000_000L;
            while(System.nanoTime()<deadline){
                check();
                if(!web(url)||("https".equals(base.getScheme())&&!"https".equalsIgnoreCase(url.getScheme())))
                    throw new IOException("不支持此下载地址或连接已降级");
                boolean same=base.getScheme().equalsIgnoreCase(url.getScheme())&&base.getRawAuthority().equalsIgnoreCase(url.getRawAuthority());
                HttpURLConnection c=(HttpURLConnection)url.toURL().openConnection();
                active=c;
                JSONObject result;
                try{
                    check();c.setInstanceFollowRedirects(false);c.setUseCaches(false);
                    c.setConnectTimeout(15000);c.setReadTimeout(post==null?60000:240000);
                    if(same&&!key.isEmpty())c.setRequestProperty("Authorization","Bearer "+key);
                    if(post!=null){
                        c.setRequestMethod("POST");c.setDoOutput(true);
                        c.setRequestProperty("Content-Type","application/json");
                        c.setFixedLengthStreamingMode(post.length);
                        try(OutputStream out=c.getOutputStream()){out.write(post);}
                        post=null;
                    }
                    int code=c.getResponseCode();
                    if(code>=300&&code<400&&c.getHeaderField("Location")!=null){
                        if(++redirects>4)throw new IOException("下载重定向过多");
                        url=url.resolve(c.getHeaderField("Location"));download=true;continue;
                    }
                    if(code<200||code>=300)throw new IOException("HTTP "+code+" · "+(code==401||code==403?"请检查 API Key 和权限":code==429?"服务繁忙或额度不足":"请核对接口路径、模型和参数"));
                    try(BufferedInputStream in=new BufferedInputStream(c.getInputStream())){
                        in.mark(128);int first=in.read();for(int i=0;i<100&&first>=0&&first<=32;i++)first=in.read();in.reset();
                        if(first!='{'||download){
                            write(in,dest,video);received=true;
                            break;
                        }
                        ByteArrayOutputStream buffer=new ByteArrayOutputStream();
                        copy(in,buffer,16*MB);
                        result=new JSONObject(buffer.toString("UTF-8"));
                    }
                }finally{active=null;c.disconnect();}
                JSONObject item=result.optJSONObject("data");
                JSONArray data=result.optJSONArray("data");
                if(data!=null)item=data.optJSONObject(0);
                if(item==null)item=result;
                String state=item.optString("status",result.optString("status")).toLowerCase(Locale.ROOT);
                if(state.matches("failed|error|cancelled|canceled|expired")||!result.isNull("error")||!item.isNull("error"))
                    throw new IOException("生成失败，请检查模型、额度和描述");
                String encoded=field(item,"b64_json","");
                JSONArray images=result.optJSONArray("images");
                if(images!=null)encoded=images.optString(0,"");
                String link=field(item,"url",field(item,video?"video_url":"image_url",""));
                if(link.startsWith("data:")&&link.contains(";base64,"))encoded=link.substring(link.indexOf(',')+1);
                if(!encoded.isEmpty()){
                    try(InputStream bytes=Base64.getDecoder().wrap(new ByteArrayInputStream(encoded.getBytes(StandardCharsets.US_ASCII)))){
                        write(bytes,dest,video);received=true;
                    }
                    break;
                }
                if(!link.isEmpty()){
                    url=link.startsWith("?")?URI.create(url.toString()+link):url.resolve(link);
                    download=true;continue;
                }
                if(id.isEmpty())id=field(item,"id",field(item,"task_id",""));
                if(!video||!id.matches("[a-zA-Z0-9_-]{1,160}"))throw new IOException("没有找到生成结果，请确认接口格式");
                download=state.matches("completed|succeeded|success|done");
                url=URI.create(base+"/"+id+(download?"/content":""));
                if(!download)for(int i=0;i<15;i++){check();Thread.sleep(200);}
            }
            check();
            if(!received||!dest.isFile()||dest.length()==0)throw new IOException("等待超时，请在服务端查看任务");
            String type=validate(dest,video);ok=true;return type;
        }catch(JSONException|IllegalArgumentException invalid){
            throw new IOException("请核对服务地址、参数和返回格式");
        }finally{if(!ok)dest.delete();}
    }
    private void write(InputStream in,File file,boolean video)throws IOException{
        try(OutputStream out=new FileOutputStream(file)){copy(in,out,(video?160:24)*MB);}
    }
    private void copy(InputStream in,OutputStream out,int max)throws IOException{
        byte[] buf=new byte[32768];int n;
        while((n=in.read(buf))!=-1){
            check();max-=n;if(max<0)throw new IOException("返回内容过大，请降低尺寸或时长");
            out.write(buf,0,n);
        }
    }
    private static String validate(File file,boolean video)throws IOException{
        byte[] head=new byte[12];
        try(DataInputStream in=new DataInputStream(new FileInputStream(file))){
            if(file.length()>=12)in.readFully(head);
        }
        String sig=new String(head,StandardCharsets.ISO_8859_1);
        if(video){
            if(sig.startsWith("ftyp",4))return "mp4";
            if(sig.startsWith("\u001aE\u00df\u00a3"))return "webm";
        }else{
            if(sig.startsWith("\u0089PNG\r\n\u001a\n"))return "png";
            if(sig.startsWith("\u00ff\u00d8\u00ff"))return "jpg";
            if(sig.startsWith("RIFF")&&sig.startsWith("WEBP",8))return "webp";
            if(sig.startsWith("GIF8"))return "gif";
        }
        throw new IOException("返回的文件类型不匹配，请检查模型接口");
    }
}
