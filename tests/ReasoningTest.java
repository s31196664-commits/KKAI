package com.kkai.mobile;

import com.sun.net.httpserver.HttpServer;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import org.json.JSONArray;
import org.json.JSONObject;

public final class ReasoningTest {
    static int checks;
    static void eq(Object actual,Object expected) {
        if(!java.util.Objects.equals(actual,expected)) throw new AssertionError(actual+" != "+expected);
        checks++;
    }
    public static void main(String...args) throws Exception {
        JSONObject custom=new JSONObject("{\"id\":\"test\",\"supported_reasoning_efforts\":[\"none\",\"xhigh\",\"evil\",\"low\",\"low\"]}");
        Reasoning.Config setting=Reasoning.metadata("example.com",custom);
        eq(setting.levels,Arrays.asList("low","xhigh"));
        eq(setting.canDisable,true);
        eq(setting.wire(new JSONObject()).optString("reasoning_effort"),"none");
        eq(setting.select("xhigh").wire(new JSONObject()).optString("reasoning_effort"),"xhigh");
        eq(setting.select("evil").selected,"off");
        eq(Reasoning.Config.read(setting.select("low").json()).selected,"low");
        eq(Reasoning.metadata("example.com",new JSONObject("{\"reasoning_effort\":{\"enum\":[\"max\",\"medium\"]}}")).levels,
            Arrays.asList("medium","max"));
        JSONObject ds=new JSONObject("{\"effort\":{\"supported_levels\":[\"low\",\"high\",\"max\"]}}");
        Reasoning.Config deep=Reasoning.metadata("api.deepseek.com",ds);
        eq(deep.levels,Arrays.asList("low","high","max"));
        eq(deep.wire(new JSONObject()).getJSONObject("thinking").getString("type"),"disabled");
        eq(deep.select("max").wire(new JSONObject()).getJSONObject("thinking").getString("type"),"enabled");
        eq(deep.select("max").wire(new JSONObject()).getString("reasoning_effort"),"max");
        Reasoning.Config router=Reasoning.metadata("openrouter.ai",new JSONObject("{\"reasoning\":{\"supported_efforts\":[\"low\",\"high\"],\"mandatory\":true}}"));
        eq(router.mandatory,true);
        eq(router.wire(new JSONObject()).has("reasoning"),false);
        eq(router.select("high").wire(new JSONObject()).getJSONObject("reasoning").getString("effort"),"high");
        Reasoning.Config routerAll=Reasoning.metadata("openrouter.ai",new JSONObject("{\"reasoning\":{\"supported_efforts\":null,\"mandatory\":false}}"));
        eq(routerAll.levels.contains("max"),true);
        eq(routerAll.wire(new JSONObject()).getJSONObject("reasoning").getString("effort"),"none");
        eq(Reasoning.known("api.openai.com","gpt-6.2-astra-2026-12-01").mandatory,true);
        eq(Reasoning.known("elsewhere","gpt-6.2-astra").levels.isEmpty(),true);
        eq(Reasoning.metadata("api.openai.com",new JSONObject("{\"supports_reasoning\":false}")).known(),true);
        eq(Reasoning.UNSET.wire(new JSONObject()).length(),0);

        HttpServer s=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        AtomicInteger posts=new AtomicInteger();
        s.createContext("/v1/models",e->{
            byte[] b=("{\"data\":["+custom+"]}").getBytes(StandardCharsets.UTF_8);
            e.sendResponseHeaders(200,b.length);try(java.io.OutputStream o=e.getResponseBody()){o.write(b);}
        });
        s.createContext("/v1/chat/completions",e->{
            posts.incrementAndGet();
            try{
                JSONObject j=new JSONObject(new String(e.getRequestBody().readAllBytes(),StandardCharsets.UTF_8));
                if(!"xhigh".equals(j.optString("reasoning_effort"))){e.sendResponseHeaders(400,-1);e.close();return;}
                byte[] b="{\"choices\":[{\"message\":{\"content\":\"ok\"}}]}".getBytes(StandardCharsets.UTF_8);
                e.sendResponseHeaders(200,b.length);try(java.io.OutputStream o=e.getResponseBody()){o.write(b);}
            }catch(Exception x){throw new RuntimeException(x);}
        });
        s.start();
        try{
            String addr="http://127.0.0.1:"+s.getAddress().getPort()+"/v1";
            Reasoning.Config reported=AiApi.inspectReasoning(addr,"","test");
            eq(posts.get(),0);
            eq(reported.levels,Arrays.asList("low","xhigh"));
            eq(AiApi.complete(addr,"","test",new JSONArray().put(AiApi.message("user","hello")),reported.select("xhigh")),"ok");
            eq(posts.get(),1);
        }finally{s.stop(0);}
        System.out.println("Reasoning: "+checks+" checks passed");
    }
}

