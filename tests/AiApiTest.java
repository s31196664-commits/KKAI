package com.kkai.mobile;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class AiApiTest {
    private static final String KEY = "synthetic-secret-do-not-echo";

    public static void main(String[] args) throws Exception {
        equal("用户：在吗\n阿青：在。",AiApi.persona("{\"name\":\"阿青\",\"persona\":\"旧识\",\"examples\":[{\"user\":\"在吗\",\"assistant\":\"在。\"}]}").getString("examples"));
        routesNormalizeWithoutLosingThePrefix();
        unsafeAddressesAreRejectedBeforeConnecting();
        attachmentsUseTheRightChatParts();
        invalidTextAttachmentsFailExplicitly();
        helperOutputRequiresRealStringsAndThreeDistinctReplies();
        compatibleServerRoundTripAndStatusErrors();
        redirectNeverReceivesBearerToken();
        resilientSuggestionsAndStream();
        personaRecoversFromEmptyReply();
        System.out.println("AiApi: 9 tests passed");
    }

    private static void resilientSuggestionsAndStream() throws Exception {
        equal("好啊",AiApi.flexibleSuggestions("1. 好啊\n2. 再等等").get(0));
        equal(2,AiApi.flexibleSuggestions("{\"replies\":[\"好啊\",\"再等等\",\"好啊\"]}").size());
        java.util.List<String> updates=new java.util.ArrayList<>();
        String wire="data: {\"choices\":[{\"delta\":{\"reasoning_content\":\"hidden\"}}]}\n\n"
            +"data: {\"choices\":[{\"delta\":{\"content\":\"你好\"}}]}\n\n"
            +"data: {\"choices\":[{\"delta\":{\"content\":\"，世界\"},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n";
        equal("你好，世界",AiApi.readStream(new java.io.ByteArrayInputStream(wire.getBytes(StandardCharsets.UTF_8)),updates::add));
        equal(Arrays.asList("你好","你好，世界"),updates);
        reject(()->AiApi.readStream(new java.io.ByteArrayInputStream(wire.substring(0,wire.indexOf("finish_reason")-8).getBytes(StandardCharsets.UTF_8)),x->{}));
    }

    private static void personaRecoversFromEmptyReply() throws Exception {
        HttpServer server=HttpServer.create(new InetSocketAddress("127.0.0.1",0),0);
        AtomicInteger calls=new AtomicInteger();
        server.createContext("/v1/chat/completions",exchange->{
            exchange.getRequestBody().close();
            JSONObject message=new JSONObject();
            try {
                message.put("content",calls.incrementAndGet()==1?"":"{\"name\":\"青岚\",\"persona\":\"性格、背景和行为细节\"}");
                byte[] reply=new JSONObject().put("choices",new JSONArray().put(new JSONObject().put("message",message))).toString().getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200,reply.length);
                try(java.io.OutputStream out=exchange.getResponseBody()){out.write(reply);}
            }catch(Exception ex){exchange.close();}
        });
        server.start();
        try{
            String url="http://127.0.0.1:"+server.getAddress().getPort()+"/v1";
            JSONArray prompt=new JSONArray().put(AiApi.message("user","写一份人设"));
            equal("青岚",AiApi.writePersona(url,KEY,"mock",prompt,Reasoning.UNSET).getString("name"));
            equal(2,calls.get());
        }finally{server.stop(0);}
    }

    private static void routesNormalizeWithoutLosingThePrefix() {
        equal("https://api.example.com/v1/models", AiApi.endpoint("api.example.com/", "models"));
        equal("https://api.example.com/v1/chat/completions",
                AiApi.endpoint("https://api.example.com/v1/chat/", "chat/completions"));
        equal("https://api.example.com/proxy/team/v1/models",
                AiApi.endpoint("https://api.example.com/proxy/team/v1/chat/completions///", "models"));
        equal("https://api.example.com/custom/chat/completions",
                AiApi.endpoint("https://api.example.com/custom/models", "chat/completions"));
        equal("http://127.0.0.2:8043/v1/models", AiApi.endpoint("http://127.0.0.2:8043", "models"));
        equal("http://192.168.1.4/v1/models", AiApi.endpoint("http://192.168.1.4", "models"));
        equal("http://[::1]:8043/v1/models", AiApi.endpoint("http://[::1]:8043", "models"));
    }

    private static void unsafeAddressesAreRejectedBeforeConnecting() throws Exception {
        for (String url : new String[]{"http://example.com", "http://mylocalhost", "http://172.32.1.4",
                "http://127.1", "http://localhost.evil.example", "http://00127.0.0.1", "ftp://127.0.0.1",
                "https://api.example.com/v1?api_key=" + KEY, "https://" + KEY + "@api.example.com",
                "https://api.example.com:99999", "https://api.example.com/v1#fragment"}) {
            Exception error = reject(() -> AiApi.endpoint(url, "models"));
            check(error.getMessage() != null && !error.getMessage().contains(KEY), "settings error contains a credential");
        }
    }

    private static void attachmentsUseTheRightChatParts() throws Exception {
        JSONObject plain = AiApi.userMessage("普通文字", "unused", "text/plain", null);
        equal("user", plain.getString("role"));
        equal("普通文字", plain.getString("content"));

        JSONArray image = AiApi.userMessage("看图", "shot.png", "application/octet-stream", new byte[]{1,2,3})
                .getJSONArray("content");
        equal("看图", image.getJSONObject(0).getString("text"));
        equal("data:image/png;base64,AQID", part(image, "image_url").getJSONObject("image_url").getString("url"));

        JSONObject pdf = part(AiApi.userMessage("", "../文档.pdf", "application/pdf", new byte[]{1,2,3})
                .getJSONArray("content"), "file").getJSONObject("file");
        equal("文档.pdf", pdf.getString("filename"));
        equal("data:application/pdf;base64,AQID", pdf.getString("file_data"));

        JSONObject binary = part(AiApi.userMessage("概述", "a.docx",
                "application/vnd.openxmlformats-officedocument.wordprocessingml.document", new byte[]{1,2,3})
                .getJSONArray("content"), "file").getJSONObject("file");
        equal("data:application/vnd.openxmlformats-officedocument.wordprocessingml.document;base64,AQID",
                binary.getString("file_data"));

        String inline = AiApi.userMessage("概述", "你好.md", "text/markdown; charset=utf-8",
                utf8("\ufeff第一行\n第二行")).getJSONArray("content").getJSONObject(1).getString("text");
        check(inline.contains("你好.md") && inline.contains("第一行\n第二行") && inline.indexOf('\ufeff') < 0,
                "readable UTF-8 attachment wasn't passed as text");

        char[] data = new char[85_000];
        Arrays.fill(data, '字');
        String truncated = AiApi.userMessage("概述", "long.txt", "text/plain", utf8(new String(data) + "远端尾部"))
                .getJSONArray("content").getJSONObject(1).getString("text");
        check(!truncated.contains("远端尾部") && truncated.contains("截断"), "text attachment limit isn't disclosed");
    }

    private static void invalidTextAttachmentsFailExplicitly() throws Exception {
        Exception badEncoding = reject(() -> AiApi.userMessage("", "bad.txt", "text/plain", new byte[]{(byte) 0xff}));
        check(badEncoding.getMessage().contains("UTF-8"), "expected text encoding feedback");
        Exception tooLarge = reject(() -> AiApi.userMessage("", "large.png", "image/png", new byte[9 * 1024 * 1024]));
        check(tooLarge.getMessage().contains("8"), "expected attachment limit feedback");
    }

    private static void helperOutputRequiresRealStringsAndThreeDistinctReplies() throws Exception {
        String[] expected = {"好的", "再看看", "谢谢"};
        check(Arrays.equals(expected, AiApi.suggestions("[说明] 整理如下：\n```json\n[\"好的\",\"再看看\",\"谢谢\"]\n```")),
                "could not parse fenced suggestions");
        check(Arrays.equals(expected, AiApi.suggestions("1. 好的\n2、再看看\n- 谢谢")), "could not parse three list items");
        reject(() -> AiApi.suggestions("[\"好\",42,\"谢\"]"));
        reject(() -> AiApi.suggestions("[\"好\",\"好\",\"谢\"]"));
        reject(() -> AiApi.suggestions("[\"好\",\"也好\",\"再见\",\"谢\"]"));

        JSONObject result = AiApi.persona("[说明]\n```json\n{\"name\":\"阿青\",\"persona\":\"说话含{括号}\","
                + "\"examples\":[\"你好\",\"我在\"],\"extra\":\"丢弃\"}\n```\n完成");
        equal("阿青", result.getString("name"));
        equal("说话含{括号}", result.getString("persona"));
        equal("你好\n我在", result.getString("examples"));
        equal("不完美的旧识", AiApi.persona("{\"名字\":\"阿青\",\"人设\":\"不完美的旧识\"}").getString("persona"));
        equal("",AiApi.persona("{\"name\":\"阿青\",\"persona\":\"复杂关系\"}").getString("examples"));
        check(!result.has("extra"), "unexpected persona fields were retained");
        reject(() -> AiApi.persona("{\"name\":\"阿青\",\"persona\":null,\"examples\":\"你好\"}"));
    }

    private static void compatibleServerRoundTripAndStatusErrors() throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicReference<String> auth = new AtomicReference<>();
        AtomicReference<String> method = new AtomicReference<>();
        AtomicReference<String> payload = new AtomicReference<>();
        server.createContext("/v1/models", exchange -> {
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            method.set(exchange.getRequestMethod());
            respond(exchange, 200, "{\"object\":\"list\",\"data\":[{\"id\":\"demo-a\"},{\"id\":\"demo-a\"},{\"id\":\"demo-b\"}]}");
        });
        server.createContext("/v1/chat/completions", exchange -> {
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            method.set(exchange.getRequestMethod());
            payload.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            respond(exchange, 200, "{\"object\":\"chat.completion\",\"choices\":[{\"index\":0,\"message\":{"
                    + "\"role\":\"assistant\",\"content\":\"  模拟响应 ✓\\n\"},\"finish_reason\":\"stop\"}]}");
        });
        server.createContext("/error/models", exchange -> respond(exchange, 401, "{\"error\":{\"message\":\"rejected " + KEY + "\"}}"));
        server.createContext("/bad/models", exchange -> respond(exchange, 200, "{\"data\":{\"id\":\"wrong-shape\"}}"));
        server.createContext("/deep/models", exchange -> respond(exchange, 200,
                "{\"data\":[],\"ignored\":" + "[".repeat(250) + "null" + "]".repeat(250) + "}"));
        server.createContext("/oversize/models", exchange -> {
            try (HttpExchange ignored = exchange) {
                exchange.sendResponseHeaders(200, 5L * 1024 * 1024);
                try { exchange.getResponseBody().write(new byte[5 * 1024 * 1024]); }
                catch (IOException clientStoppedReading) { /* Expected when the client enforces its limit. */ }
            }
        });
        server.start();
        try {
            String address = address(server);
            equal(Arrays.asList("demo-a", "demo-b"), AiApi.models(address + "/v1/chat/completions", ""));
            equal(null, auth.get());
            equal("GET", method.get());

            String response = AiApi.complete(address + "/v1/models", KEY, "demo-b",
                    new JSONArray().put(AiApi.message("system", "你是助手")).put(AiApi.message("user", "你好")));
            equal("  模拟响应 ✓\n", response);
            equal("Bearer " + KEY, auth.get());
            equal("POST", method.get());
            JSONObject json = new JSONObject(payload.get());
            equal("demo-b", json.getString("model"));
            equal("你好", json.getJSONArray("messages").getJSONObject(1).getString("content"));

            Exception unauthorized = reject(() -> AiApi.models(address + "/error", KEY));
            check(unauthorized.getMessage().contains("401") && !unauthorized.getMessage().contains(KEY),
                    "status error wasn't informative or leaked server body");
            check(reject(() -> AiApi.models(address + "/bad", KEY)).getMessage().contains("模型列表"),
                    "wrong response shape wasn't reported");
            check(reject(() -> AiApi.models(address + "/deep", KEY)).getMessage().contains("模型列表"),
                    "extreme JSON nesting wasn't rejected");
            check(reject(() -> AiApi.models(address + "/oversize", KEY)).getMessage().contains("过大"),
                    "oversized body wasn't rejected independently of JSON parsing");
        } finally { server.stop(0); }
    }

    private static void redirectNeverReceivesBearerToken() throws Exception {
        HttpServer destination = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        HttpServer origin = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        AtomicInteger hits = new AtomicInteger();
        AtomicReference<String> auth = new AtomicReference<>();
        destination.createContext("/v1/models", exchange -> {
            hits.incrementAndGet();
            respond(exchange, 200, "{\"data\":[]}");
        });
        origin.createContext("/v1/models", exchange -> {
            auth.set(exchange.getRequestHeaders().getFirst("Authorization"));
            exchange.getResponseHeaders().set("Location", address(destination) + "/v1/models");
            respond(exchange, 302, "");
        });
        destination.start();
        origin.start();
        try {
            Exception redirect = reject(() -> AiApi.models(address(origin), KEY));
            check(redirect.getMessage().contains("重定向"), "expected redirect error");
            equal("Bearer " + KEY, auth.get());
            equal(0, hits.get());
        } finally {
            origin.stop(0);
            destination.stop(0);
        }
    }

    private static JSONObject part(JSONArray content, String type) throws Exception {
        for (int i = 0; i < content.length(); i++) {
            JSONObject part = content.getJSONObject(i);
            if (type.equals(part.getString("type"))) return part;
        }
        throw new AssertionError("missing content part: " + type);
    }

    private static String address(HttpServer server) {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    private static void respond(HttpExchange exchange, int status, String response) throws IOException {
        try (HttpExchange ignored = exchange) {
            byte[] bytes = utf8(response);
            exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
            exchange.sendResponseHeaders(status, bytes.length);
            exchange.getResponseBody().write(bytes);
        }
    }

    private static byte[] utf8(String text) { return text.getBytes(StandardCharsets.UTF_8); }

    private static void check(boolean result, String message) {
        if (!result) throw new AssertionError(message);
    }

    private static void equal(Object want, Object actual) {
        if (!java.util.Objects.equals(want, actual)) throw new AssertionError("expected " + want + ", got " + actual);
    }

    private interface Action { void run() throws Exception; }

    private static Exception reject(Action action) throws Exception {
        try { action.run(); }
        catch (Exception expected) { return expected; }
        throw new AssertionError("invalid input was accepted");
    }
}
