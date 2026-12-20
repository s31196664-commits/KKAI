package com.kkai.mobile;

import com.sun.net.httpserver.HttpServer;
import com.sun.net.httpserver.HttpExchange;
import java.net.InetSocketAddress;
import java.io.*;
import java.nio.file.Files;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicBoolean;
import org.json.JSONObject;

public final class MediaApiTest {
    static void check(boolean value){if(!value)throw new AssertionError();}
    static void serve(HttpExchange e,byte[] data,String mime)throws IOException {
        e.getResponseHeaders().set("Content-Type",mime);
        e.sendResponseHeaders(200,data.length);
        try(OutputStream os=e.getResponseBody()){os.write(data);}
    }
    static void json(HttpExchange e,String data)throws IOException{serve(e,data.getBytes(StandardCharsets.UTF_8),"application/json");}
    public static void main(String[] args)throws Exception{
        check(MediaApi.endpoint("192.168.1.8:8080",false).toString().equals("http://192.168.1.8:8080/v1/images/generations"));
        check(MediaApi.endpoint("https://203.0.113.9/v1/",true).toString().equals("https://203.0.113.9/v1/videos"));
        check(MediaApi.endpoint("host.example/sdapi/v1/txt2img",false).toString().equals("https://host.example/sdapi/v1/txt2img"));
        for(String bad:new String[]{"","ftp://host","http://me:pw@example.com","https://example.com/#x"}){
            try{MediaApi.endpoint(bad,false);throw new AssertionError();}catch(IllegalArgumentException expected){}
        }
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        String addr="127.0.0.1:"+server.getAddress().getPort();
        AtomicBoolean request=new AtomicBoolean(),auth=new AtomicBoolean(),leak=new AtomicBoolean();
        byte[] png=Base64.getDecoder().decode("iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAQAAAC1HAwCAAAAC0lEQVR42mP8/x8AAwMCAO+ip1sAAAAASUVORK5CYII=");
        byte[] video={0,0,0,20,102,116,121,112,105,115,111,109,0,0,0,1,105,115,111,109};
        server.createContext("/v1/images/generations",e->{
            try{
                JSONObject obj=new JSONObject(new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
                request.set("月亮".equals(obj.getString("prompt"))&&"draw".equals(obj.getString("model"))&&"Bearer demo".equals(e.getRequestHeaders().getFirst("Authorization")));
            }catch(Exception ex){throw new IOException(ex);}
            json(e,"{\"data\":[{\"b64_json\":\""+Base64.getEncoder().encodeToString(png)+"\"}]}");
        });
        server.createContext("/v1/videos",e->{
            String path=e.getRequestURI().getPath();
            if(path.endsWith("/content")){
                auth.set("Bearer movie".equals(e.getRequestHeaders().getFirst("Authorization")));
                serve(e,video,"video/mp4");
            }else if(path.endsWith("/task"))json(e,"{\"status\":\"completed\"}");
            else json(e,"{\"id\":\"task\",\"status\":\"queued\"}");
        });
        server.createContext("/other",e->json(e,"{\"b64_json\":null,\"url\":\"http://localhost:"+server.getAddress().getPort()+"/download\"}"));
        server.createContext("/download",e->{leak.set(e.getRequestHeaders().containsKey("Authorization"));serve(e,png,"image/png");});
        server.createContext("/bad",e->serve(e,"bad data".getBytes(),"image/png"));
        server.createContext("/failed",e->json(e,"{\"status\":\"failed\",\"id\":\"task\"}"));
        File dest=File.createTempFile("test-media",".bin");
        server.start();
        try{
            check("png".equals(new MediaApi().generate(addr,"demo","draw","月亮",false,dest)));
            check(request.get()&&java.util.Arrays.equals(png,Files.readAllBytes(dest.toPath())));
            check("mp4".equals(new MediaApi().generate(addr,"movie","video","snow",true,dest)));
            check(auth.get()&&java.util.Arrays.equals(video,Files.readAllBytes(dest.toPath())));
            check("png".equals(new MediaApi().generate(addr+"/other","demo","","x",false,dest)));
            check(!leak.get());
            for(String path:new String[]{"/bad","/failed"}){
                try{new MediaApi().generate(addr+path,"","","x",false,dest);throw new AssertionError();}
                catch(IOException expected){check(!dest.exists());}
            }
            MediaApi stopped=new MediaApi();stopped.cancel();
            try{stopped.generate(addr,"","","x",false,dest);throw new AssertionError();}catch(InterruptedIOException expected){}
            System.out.println("Media API tests passed");
        }finally{server.stop(0);dest.delete();}
    }
}
