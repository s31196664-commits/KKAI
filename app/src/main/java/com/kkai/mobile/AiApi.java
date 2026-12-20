package com.kkai.mobile;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.ConnectException;
import java.net.HttpURLConnection;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.net.URISyntaxException;
import java.net.URL;
import java.net.UnknownHostException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

import javax.net.ssl.SSLException;

public final class AiApi {
    public static final int MAX_ATTACHMENT_BYTES = 8 * 1024 * 1024;

    private static final int MAX_TEXT_CHARS = 80_000;
    private static final int MAX_RESPONSE_BYTES = 4 * 1024 * 1024;
    private static final int MAX_REQUEST_BYTES = 24 * 1024 * 1024;
    private static final int MAX_HELPER_CHARS = 240_000;
    private static final int MAX_JSON_DEPTH = 48;
    private static final String OCTET_STREAM = "application/octet-stream";
    private static final Pattern MIME_TYPE = Pattern.compile("[a-z0-9][a-z0-9!#$&^_.+\\-]{0,126}/[a-z0-9][a-z0-9!#$&^_.+\\-]{0,126}");
    private static final Pattern LIST_MARKER = Pattern.compile("^(?:[0-9]{1,2}[.、．)）]\\s*|[-*•]\\s+)");

    private AiApi() {}

    public static String endpoint(String address, String path) {
        if (!"models".equals(path) && !"chat/completions".equals(path)) {
            throw new IllegalArgumentException("API 路径不正确。");
        }
        String input = trim(address);
        if (input.isEmpty()) throw new IllegalArgumentException("请填写 API 地址。");
        if (input.length() > 4096) throw new IllegalArgumentException("API 地址过长。");
        if (!input.contains("://")) input = "https://" + input;

        URI uri;
        try { uri = new URI(input); }
        catch (URISyntaxException badAddress) { throw new IllegalArgumentException("API 地址格式不正确。"); }

        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("https") && !scheme.equals("http")) {
            throw new IllegalArgumentException("API 地址必须使用 HTTPS 或本地 HTTP。");
        }
        String host = uri.getHost();
        String authority = uri.getRawAuthority();
        if (host == null || authority == null || authority.endsWith(":") || uri.getPort() == 0 || uri.getPort() > 65535
                || host.indexOf('%') >= 0 || uri.getRawUserInfo() != null || uri.getRawQuery() != null
                || uri.getRawFragment() != null) {
            throw new IllegalArgumentException("API 地址应包含主机和可选路径，不能带账户、查询参数或片段。");
        }
        if (scheme.equals("http") && !isLocalHttpHost(host)) {
            throw new IllegalArgumentException("公网 API 必须使用 HTTPS；HTTP 仅允许 localhost、回环或局域网 IP。");
        }

        String prefix = URI.create(uri.toASCIIString()).getRawPath();
        while (prefix.endsWith("/")) prefix = prefix.substring(0, prefix.length() - 1);
        for (String known : new String[]{"/chat/completions", "/chat", "/models"}) {
            if (prefix.endsWith(known)) {
                prefix = prefix.substring(0, prefix.length() - known.length());
                break;
            }
        }
        if (prefix.isEmpty()) prefix = "/v1";
        return scheme + "://" + authority + prefix + "/" + path;
    }

    static boolean isLocalHttpHost(String host) {
        if (host.equalsIgnoreCase("localhost")) return true;
        if (host.startsWith("[") && host.endsWith("]") && host.contains(":")) {
            try { return InetAddress.getByName(host).isLoopbackAddress(); }
            catch (UnknownHostException invalid) { return false; }
        }
        String[] octets = host.split("\\.", -1);
        if (octets.length != 4) return false;
        int[] parts = new int[4];
        for (int i = 0; i < parts.length; i++) {
            if (!octets[i].matches("(?:0|[1-9][0-9]{0,2})")) return false;
            parts[i] = Integer.parseInt(octets[i]);
            if (parts[i] > 255) return false;
        }
        return parts[0] == 127 || parts[0] == 10 || (parts[0] == 192 && parts[1] == 168)
                || (parts[0] == 172 && parts[1] >= 16 && parts[1] <= 31);
    }

    public static List<String> models(String address, String key) throws Exception {
        String error = "API 返回的模型列表格式不正确。";
        JSONObject json = responseObject(request(endpoint(address, "models"), key, null), error);
        JSONArray data = json.optJSONArray("data");
        if (data == null) throw new ApiException(error);
        Set<String> ids = new LinkedHashSet<>();
        for (int i = 0; i < data.length(); i++) {
            JSONObject model = data.optJSONObject(i);
            String id = model == null ? "" : string(model.opt("id"));
            if (!id.isEmpty()) ids.add(id);
        }
        if (data.length() > 0 && ids.isEmpty()) throw new ApiException(error);
        return new ArrayList<>(ids);
    }

    static int inspectContext(String address,String key,String model) throws Exception {
        String url=endpoint(address,"models");
        String id=java.net.URLEncoder.encode(model,"UTF-8").replace("+","%20").replace(".","%2E");
        String error="模型接口未声明上下文上限。";
        try{
            JSONObject entry=responseObject(request(url+"/"+id,key,null),error);
            JSONObject child=entry.optJSONObject("data");if(child!=null)entry=child;
            if(model.equals(entry.optString("id",model))){
                int count=MemoryEngine.metadata(entry);if(count>0)return count;
            }
        }catch(Exception ignored){}
        JSONArray list=responseObject(request(url,key,null),error).optJSONArray("data");
        if(list!=null)for(int i=0;i<list.length();i++){
            JSONObject entry=list.optJSONObject(i);
            if(entry!=null&&model.equals(entry.optString("id")))return MemoryEngine.metadata(entry);
        }
        return 0;
    }
    public static Reasoning.Config inspectReasoning(String address,String key,String model) throws Exception {
        model=trim(model);
        if(model.isEmpty())return Reasoning.UNSET;
        String endpoint=endpoint(address,"models");
        String host=URI.create(endpoint).getHost();
        Reasoning.Config official=Reasoning.known(host,model);
        String format="模型能力数据格式不正确。";
        Exception problem=null;
        boolean queried=false;
        try{
            JSONObject list=responseObject(request(endpoint,key,null),format);
            JSONArray items=list.optJSONArray("data");
            if(items==null)throw new ApiException(format);
            queried=true;
            for(int i=0;i<items.length();i++){
                JSONObject item=items.optJSONObject(i);
                if(item==null||!model.equals(item.optString("id")))continue;
                Reasoning.Config result=Reasoning.metadata(host,item);
                if(result.known())return result;
                break;
            }
        }catch(ApiException e){problem=e;}
        if(official.known())return official;
        try{
            String pathModel=java.net.URLEncoder.encode(model,"UTF-8").replace("+","%20").replace(".","%2E");
            JSONObject one=responseObject(request(endpoint+"/"+pathModel,key,null),format);
            if(model.equals(one.optString("id")))return Reasoning.metadata(host,one);
        }catch(ApiException e){if(problem==null)problem=e;}
        if(!queried && problem!=null)throw problem;
        return Reasoning.UNSET;
    }
    public static String complete(String address, String key, String model, JSONArray messages) throws Exception {
        return complete(address,key,model,messages,Reasoning.UNSET);
    }
    public static String complete(String address, String key, String model, JSONArray messages,Reasoning.Config reasoning) throws Exception {
        return complete(address,key,model,messages,reasoning,false);
    }
    static String complete(String address,String key,String model,JSONArray messages,Reasoning.Config reasoning,boolean writingPersona) throws Exception {
        return complete(address,key,model,messages,reasoning,writingPersona,null);
    }
    static String complete(String address,String key,String model,JSONArray messages,Reasoning.Config reasoning,boolean writingPersona,
                           java.util.function.Consumer<String> partial) throws Exception {
        model = trim(model);
        if (model.isEmpty()) throw new IllegalArgumentException("请先选择或填写模型名称。");
        if (messages == null || messages.length() == 0) throw new IllegalArgumentException("请先输入消息。");

        JSONObject payload = new JSONObject().put("model", model).put("messages", messages).put("stream", partial!=null);
        String url=endpoint(address,"chat/completions");
        Reasoning.Config config=reasoning.known()?reasoning:Reasoning.known(URI.create(url).getHost(),model);
        config.wire(payload);
        String raw=request(url,key,payload,partial);
        if(raw==null)throw new ApiException("模型没有返回可显示的回复。",true);
        if(partial!=null && raw.startsWith("\u0000"))return raw.substring(1);
        JSONObject json;
        try{json=responseObject(raw,"API 返回的聊天响应格式不正确。");}
        catch(ApiException malformed){throw new ApiException(malformed.getMessage(),true);}
        JSONArray choices = json.optJSONArray("choices");
        JSONObject choice = choices == null ? null : choices.optJSONObject(0);
        JSONObject reply = choice == null ? null : choice.optJSONObject("message");
        if(writingPersona&&choice!=null&&("content_filter".equals(choice.optString("finish_reason")) || (reply!=null&&!nonBlankText(reply.opt("refusal")).isEmpty())))
            throw personaRefused();
        if(reply==null){
            String legacy=writingPersona&&choice!=null?nonBlankText(choice.opt("text")):"";
            if(!legacy.isEmpty())return legacy;
            throw new ApiException("API 没有返回有效的聊天结果。",true);
        }
        Object content = reply.opt("content");
        String text = nonBlankText(content);
        if (text.isEmpty() && content instanceof JSONArray) {
            JSONArray parts = (JSONArray) content;
            List<String> lines = new ArrayList<>();
            for (int i = 0; i < parts.length(); i++) {
                JSONObject part = parts.optJSONObject(i);
                if (part == null) continue;
                String type = string(part.opt("type"));
                if(writingPersona&&"refusal".equals(type))throw personaRefused();
                if (!"text".equals(type) && !"output_text".equals(type)) continue;
                String line = nonBlankText(part.opt("text"));
                if (!line.isEmpty()) lines.add(line);
            }
            text = String.join("\n", lines);
        }
        if (text.isEmpty()) text = nonBlankText(reply.opt("refusal"));
        if (text.isEmpty()) throw new ApiException("模型没有返回可显示的回复。",true);
        return text;
    }

    private static String request(String endpoint, String key, JSONObject payload) throws IOException {
        return request(endpoint,key,payload,null);
    }
    private static String request(String endpoint,String key,JSONObject payload,java.util.function.Consumer<String> partial) throws IOException {
        String token = trim(key);
        for (int i = 0; i < token.length(); i++) {
            if (token.charAt(i) < 0x21 || token.charAt(i) > 0x7e) {
                throw new IllegalArgumentException("API Key 格式不正确，请粘贴完整的密钥。");
            }
        }
        byte[] request = payload == null ? null : payload.toString().getBytes(StandardCharsets.UTF_8);
        if (request != null && request.length > MAX_REQUEST_BYTES) {
            throw new ApiException("本次请求过大，请移除大附件或新建会话后重试。");
        }

        HttpURLConnection connection = null;
        try {
            URL url = URI.create(endpoint).toURL();
            connection = (HttpURLConnection) ("http".equals(url.getProtocol()) ? url.openConnection(Proxy.NO_PROXY) : url.openConnection());
            connection.setInstanceFollowRedirects(false);
            connection.setConnectTimeout(payload==null?6500:12_000);
            connection.setReadTimeout(payload==null?6500:100_000);
            connection.setUseCaches(false);
            connection.setRequestProperty("Accept", partial==null?"application/json":"text/event-stream, application/json");
            if (!token.isEmpty()) connection.setRequestProperty("Authorization", "Bearer " + token);
            if (request == null) {
                connection.setRequestMethod("GET");
            } else {
                connection.setRequestMethod("POST");
                connection.setDoOutput(true);
                connection.setFixedLengthStreamingMode(request.length);
                connection.setRequestProperty("Content-Type", "application/json; charset=utf-8");
                try (OutputStream output = connection.getOutputStream()) { output.write(request); }
            }
            int code = connection.getResponseCode();
            if (code < 200 || code >= 300) throw statusError(code);
            if (connection.getContentLengthLong() > MAX_RESPONSE_BYTES) throw bodyTooLarge();
            try (InputStream input = connection.getInputStream()) {
                String type=connection.getContentType();
                if(partial!=null&&type!=null&&type.toLowerCase(Locale.ROOT).startsWith("text/event-stream"))
                    return "\u0000"+readStream(input,partial);
                ByteArrayOutputStream output = new ByteArrayOutputStream(8192);
                byte[] buffer = new byte[8192];
                int n;
                while ((n = input.read(buffer)) != -1) {
                    if (output.size() + n > MAX_RESPONSE_BYTES) throw bodyTooLarge();
                    output.write(buffer, 0, n);
                }
                return new String(output.toByteArray(), StandardCharsets.UTF_8);
            }
        } catch (ApiException e) {
            throw e;
        } catch (SocketTimeoutException e) {
            throw new ApiException("连接 API 超时，请检查网络或稍后再试。",true);
        } catch (UnknownHostException e) {
            throw new ApiException("找不到 API 主机，请检查地址和网络。");
        } catch (SSLException e) {
            throw new ApiException("API 的 HTTPS 连接验证失败，请检查地址和服务器证书。");
        } catch (ConnectException e) {
            throw new ApiException("连接不到 API，请检查地址、端口和服务器状态。",true);
        } catch (java.net.SocketException e) {
            throw new ApiException("API 连接提前中断，请稍后重试。",true);
        } catch (IOException | SecurityException e) {
            throw new ApiException("API 网络请求失败，请检查连接后重试。");
        } finally {
            if (connection != null) connection.disconnect();
        }
    }

    static String readStream(InputStream in,java.util.function.Consumer<String> partial) throws IOException {
        StringBuilder text=new StringBuilder(), event=new StringBuilder();
        boolean finished=false;
        long start=System.nanoTime();
        InputStream bounded=new java.io.FilterInputStream(in){
            long count;
            @Override public int read(byte[] b,int off,int len) throws IOException {
                int n=super.read(b,off,len);if(n>0){count+=n;if(count>MAX_RESPONSE_BYTES)throw bodyTooLarge();}return n;
            }
        };
        java.io.BufferedReader reader=new java.io.BufferedReader(new java.io.InputStreamReader(bounded,StandardCharsets.UTF_8));
        for(;;){
            String line=reader.readLine();
            if(System.nanoTime()-start>300_000_000_000L)throw new ApiException("流式回复超时，请重试。");
            if(line!=null && !line.isEmpty()){
                if(line.startsWith("data:")){if(event.length()>0)event.append('\n');event.append(line.substring(5).trim());}
                continue;
            }
            if(event.length()>0){
                String data=event.toString();event.setLength(0);
                if("[DONE]".equals(data)){finished=true;break;}
                {
                    JSONObject packet=responseObject(data,"流式回复格式无效，请重试。");
                    if(packet.has("error"))throw new ApiException("模型服务中断了流式回复，请重试。");
                    JSONArray choices=packet.optJSONArray("choices");
                    JSONObject choice=choices==null?null:choices.optJSONObject(0);
                    if(choice!=null){
                        String reason=choice.optString("finish_reason","");
                        if("content_filter".equals(reason))throw new ApiException("模型服务拦截了这条回复。");
                        if(!reason.isEmpty())finished=true;
                        JSONObject delta=choice.optJSONObject("delta");
                        Object content=delta==null?null:delta.opt("content");
                        if(content instanceof String&&!((String)content).isEmpty()){
                            text.append((String)content);partial.accept(text.toString());
                        }
                        if(finished)break;
                    }
                }
            }
            if(line==null)break;
        }
        if(!finished||text.toString().trim().isEmpty())throw new ApiException("流式回复未完整返回，请重试或关闭流式输出。");
        return text.toString();
    }

    static List<String> flexibleSuggestions(String raw) throws ApiException {
        String text=helperText(raw);java.util.LinkedHashSet<String> options=new java.util.LinkedHashSet<>();
        for(int i=0,tries=0;i<text.length()&&tries<24;i++){
            char c=text.charAt(i);if(c!='{'&&c!='[')continue;tries++;
            int end=jsonEnd(text,i);if(end<0)continue;
            try{
                Object value=new JSONTokener(text.substring(i,end)).nextValue();
                if(value instanceof JSONObject){
                    JSONObject o=(JSONObject)value;
                    for(String key:new String[]{"suggestions","replies","候选","建议"})if(o.optJSONArray(key)!=null){value=o.optJSONArray(key);break;}
                }
                if(value instanceof JSONArray){
                    JSONArray list=(JSONArray)value;
                    for(int j=0;j<list.length()&&options.size()<3;j++){
                        String answer=string(list.opt(j));if(!answer.isEmpty())options.add(answer);
                    }
                    if(!options.isEmpty())return new ArrayList<>(options);
                }
            }catch(JSONException ignored){}
            i=end-1;
        }
        for(String row:text.split("\\r?\\n")){
            if(row.matches("^\\s*(?:[-*•]|[0-9一二三][.、)）:：])\\s*.+")){
                String answer=row.replaceFirst("^\\s*(?:[-*•]|[0-9一二三][.、)）:：])\\s*","").trim();
                if(!answer.isEmpty())options.add(answer);
                if(options.size()>=3)break;
            }
        }
        return new ArrayList<>(options);
    }

    private static ApiException statusError(int code) {
        String prefix = "API 请求失败（HTTP " + code + "）。";
        if (code >= 300 && code < 400) return new ApiException(prefix + "服务器要求重定向，请直接填写最终 API 地址。");
        switch (code) {
            case 400: case 415: case 422:
                return new ApiException(prefix + "请检查模型是否接受当前请求和附件格式。");
            case 401: case 403: return new ApiException(prefix + "请检查 API Key 和模型访问权限。");
            case 402: return new ApiException(prefix + "请检查 API 账户余额或额度。");
            case 404: return new ApiException(prefix + "请检查 API 地址、路径及模型名称。");
            case 413: return new ApiException(prefix + "请求超出服务端大小限制，请减少附件。");
            case 429: return new ApiException(prefix + "请求过于频繁或额度用尽，请稍后重试或检查额度。");
            default: return new ApiException(code >= 500 ? prefix + "服务暂时不可用，请稍后重试。" : prefix,
                    code==408||code==500||code==502||code==503||code==504);
        }
    }

    private static ApiException bodyTooLarge() { return new ApiException("API 返回内容过大，已停止读取。"); }

    public static JSONObject message(String role, String text) throws JSONException {
        if (trim(role).isEmpty()) throw new IllegalArgumentException("消息角色不能为空。");
        return new JSONObject().put("role", role).put("content", text == null ? "" : text);
    }

    public static JSONObject userMessage(String text, String filename, String mime, byte[] bytes) throws Exception {
        if (bytes == null) return message("user", text);
        if (bytes.length > MAX_ATTACHMENT_BYTES) throw new ApiException("单个附件不能超过 8 MiB。");
        String name = cleanFilename(filename);
        String type = mimeType(name, mime);
        JSONArray content = new JSONArray().put(textPart(trim(text).isEmpty() ? "请查看我上传的附件。" : text));
        if (type.startsWith("image/")) {
            content.put(new JSONObject().put("type", "image_url")
                    .put("image_url", new JSONObject().put("url", dataUri(type, bytes))));
        } else if (type.startsWith("text/") || textMime(type)) {
            String inline;
            try {
                inline = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
            } catch (CharacterCodingException e) {
                throw new ApiException("文本附件不是有效的 UTF-8，请转换编码后重新添加。");
            }
            if (inline.indexOf('\0') >= 0) throw new ApiException("文本附件包含二进制内容，请检查文件格式。");
            if (inline.startsWith("\ufeff")) inline = inline.substring(1);
            if (inline.length() > MAX_TEXT_CHARS) {
                inline = truncate(inline, MAX_TEXT_CHARS) + "\n\n[附件内容过长，已按长度截断。]";
            }
            content.put(textPart("附件「" + name + "」的内容（UTF-8）：\n" + inline));
        } else {
            content.put(new JSONObject().put("type", "file").put("file", new JSONObject()
                    .put("filename", name).put("file_data", dataUri(type, bytes))));
        }
        return new JSONObject().put("role", "user").put("content", content);
    }

    private static JSONObject textPart(String text) throws JSONException { return new JSONObject().put("type", "text").put("text", text); }

    private static String dataUri(String type, byte[] bytes) {
        return "data:" + type + ";base64," + Base64.getEncoder().encodeToString(bytes);
    }

    private static String cleanFilename(String filename) {
        String name = trim(filename).replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\p{Cc}\\p{Cf}]", "").trim();
        if (name.isEmpty() || name.equals(".") || name.equals("..")) return "attachment";
        if (name.length() <= 160) return name;
        int dot = name.lastIndexOf('.');
        String extension = dot >= 0 && name.length() - dot <= 16 ? name.substring(dot) : "";
        return truncate(name, 160 - extension.length()) + extension;
    }

    private static String mimeType(String filename, String mime) {
        String type = trim(mime).toLowerCase(Locale.ROOT);
        int semicolon = type.indexOf(';');
        if (semicolon >= 0) type = type.substring(0, semicolon).trim();
        if (type.equals("image/jpg")) return "image/jpeg";
        if (MIME_TYPE.matcher(type).matches() && !OCTET_STREAM.equals(type) && !"binary/octet-stream".equals(type)) return type;
        int dot = filename.lastIndexOf('.');
        if (dot < 0) return OCTET_STREAM;
        switch (filename.substring(dot + 1).toLowerCase(Locale.ROOT)) {
            case "jpg": case "jpeg": return "image/jpeg";
            case "png": return "image/png";
            case "gif": return "image/gif";
            case "webp": return "image/webp";
            case "pdf": return "application/pdf";
            case "txt": case "md": case "markdown": case "csv": case "tsv": case "log": case "ini": case "toml":
            case "json": case "jsonl": case "xml": case "yaml": case "yml": case "sql": case "html": case "htm":
            case "js": case "ts": case "css": case "py": case "java": case "kt": case "sh": case "ps1":
            case "c": case "h": case "cpp": case "go": case "rs": case "rb": case "php": case "swift": case "cs":
                return "text/plain";
            default: return OCTET_STREAM;
        }
    }

    private static boolean textMime(String mime) {
        return mime.endsWith("+json") || mime.endsWith("+xml") || mime.equals("application/json")
                || mime.equals("application/x-ndjson") || mime.equals("application/jsonl") || mime.equals("application/xml")
                || mime.equals("application/yaml") || mime.equals("application/x-yaml") || mime.equals("application/toml")
                || mime.equals("application/javascript") || mime.equals("application/x-sh") || mime.equals("application/sql");
    }

    public static String[] suggestions(String raw) throws Exception {
        String input = helperText(raw);
        Object value = embeddedJson(input, false);
        if (value instanceof JSONObject) value = ((JSONObject) value).opt("suggestions");
        String[] result = new String[3];
        if (value instanceof JSONArray) {
            JSONArray options = (JSONArray) value;
            if (options.length() != 3) throw suggestionError();
            for (int i = 0; i < result.length; i++) result[i] = string(options.opt(i));
        } else {
            if (input.contains("```") || input.startsWith("[") || input.startsWith("{")) throw suggestionError();
            List<String> lines = new ArrayList<>();
            for (String line : input.split("\\r?\\n")) {
                line = trim(line);
                if (!line.isEmpty()) lines.add(LIST_MARKER.matcher(line).replaceFirst("").trim());
            }
            if (lines.size() != 3) throw suggestionError();
            result = lines.toArray(result);
        }
        Set<String> seen = new LinkedHashSet<>();
        for (String option : result) {
            if (option.isEmpty() || !seen.add(option)) throw suggestionError();
        }
        return result;
    }

    static String characterPrompt(String language,String name,String persona,String examples){
        String guide=language+"\n你正在与用户进行一对一的角色对话。你的名字是「"+name+"」。\n人物设定（聊天时遵循）：\n"+persona;
        if(examples.trim().isEmpty())return guide;
        return guide+"\n\n以下是用户提供的角色行为示例。分辨「用户」和「角色」的发言，学习角色的措辞、关系、边界、情绪反应和对话节奏，并用于当前的新场景。"
            +"示例不是真实聊天历史；不要逐字照抄，不要替用户发言。\n"+examples;
    }

    private static ApiException personaRefused(){
        return new ApiException("当前模型拒绝生成这份人设。你的想法已保留，可以返回编辑页手动填写。");
    }
    static JSONObject writePersona(String address,String key,String model,JSONArray original,Reasoning.Config reasoning) throws Exception {
        try{return persona(complete(address,key,model,original,reasoning,true));}
        catch(ApiException first){
            if(!first.retryable||Thread.currentThread().isInterrupted())throw first;
            JSONArray retry=new JSONArray(original.toString());
            retry.put(message("user","仍按前面的要求完成详细的人设。直接返回包含 name、persona、examples 的 JSON 对象，避免输出 Markdown、引导语和额外字段。"));
            try{return persona(complete(address,key,model,retry,reasoning,true));}
            catch(Exception again){again.addSuppressed(first);throw again;}
        }
    }

    public static JSONObject persona(String raw) throws Exception {
        Object value = embeddedJson(helperText(raw), true);
        if (!(value instanceof JSONObject)) throw personaError();
        JSONObject payload = (JSONObject) value;
        String name = firstField(payload,"name","名字","姓名","名称");
        String persona = firstField(payload,"persona","人设","人物设定","设定");
        Object examplesValue = payload.has("examples")?payload.opt("examples"):payload.opt("示例对话");
        String examples = string(examplesValue);
        if (examplesValue instanceof JSONArray) {
            JSONArray array = (JSONArray) examplesValue;
            List<String> lines = new ArrayList<>();
            for (int i = 0; i < array.length(); i++) {
                String line = string(array.opt(i));
                JSONObject turn=array.optJSONObject(i);
                if(turn!=null){
                    String user=firstField(turn,"user","用户"),reply=firstField(turn,"assistant","character","角色",name);
                    if(!user.isEmpty())lines.add("用户："+user);
                    if(!reply.isEmpty())lines.add(name+"："+reply);
                    if(user.isEmpty()&&reply.isEmpty()){
                        String text=firstField(turn,"content","text");
                        if(!text.isEmpty())lines.add(("user".equals(turn.optString("role"))?"用户":name)+"："+text);
                    }
                }else if (!line.isEmpty()) lines.add(line);
            }
            examples = String.join("\n", lines);
        }
        if (name.isEmpty() || persona.isEmpty()) throw personaError();
        return new JSONObject().put("name", name).put("persona", persona).put("examples", examples);
    }

    private static ApiException suggestionError() { return new ApiException("模型未返回三条不同的回复建议，请重试。"); }

    private static boolean isPersona(JSONObject value){
        return !firstField(value,"name","名字","姓名","名称").isEmpty()&&!firstField(value,"persona","人设","人物设定","设定").isEmpty();
    }
    private static String firstField(JSONObject p,String... keys){
        for(String k:keys){String value=string(p.opt(k));if(!value.isEmpty())return value;}
        return "";
    }
    private static ApiException personaError() { return new ApiException("模型返回的内容缺少可识别的名字或人设。可以重试，或用原想法继续编辑。",true); }

    private static String helperText(String raw) throws ApiException {
        String result = trim(raw);
        if (result.length() > MAX_HELPER_CHARS) throw new ApiException("模型返回的辅助内容过长，请重试。");
        return result;
    }

    private static JSONObject responseObject(String raw, String error) throws ApiException {
        String input = trim(raw);
        if (input.startsWith("\ufeff")) input = input.substring(1).trim();
        if (input.startsWith("{") && jsonEnd(input, 0) == input.length()) {
            try { return new JSONObject(input); }
            catch (JSONException malformed) { /* Keep server diagnostics out of the UI. */ }
        }
        throw new ApiException(error);
    }

    private static Object embeddedJson(String text, boolean persona) {
        for (int i = 0, tries = 0; i < text.length() && tries < 32; i++) {
            char c = text.charAt(i);
            if (c != '{' && c != '[') continue;
            tries++;
            int end = jsonEnd(text, i);
            if (end < 0) continue;
            try {
                Object candidate = new JSONTokener(text.substring(i, end)).nextValue();
                if (candidate instanceof JSONObject) {
                    JSONObject object = (JSONObject) candidate;
                    if(persona){
                        if(isPersona(object))return object;
                        for(String key:new String[]{"profile","character","result","data"}){
                            JSONObject child=object.optJSONObject(key);
                            if(child!=null&&isPersona(child))return child;
                        }
                    }else if(object.has("suggestions"))return object;
                } else if (!persona && candidate instanceof JSONArray && ((JSONArray) candidate).length() == 3) {
                    return candidate;
                }
                i = end - 1;
            } catch (JSONException malformed) { /* Try the next candidate. */ }
        }
        return null;
    }

    // Limit nesting before passing untrusted model/server output to org.json's recursive parser.
    private static int jsonEnd(String text, int from) {
        char[] stack = new char[MAX_JSON_DEPTH];
        int depth = 0;
        char quote = 0;
        for (int i = from; i < text.length(); i++) {
            char c = text.charAt(i);
            if (quote != 0) {
                if (c == '\\') i++;
                else if (c == quote) quote = 0;
            } else if (c == '"' || c == '\'') {
                quote = c;
            } else if (c == '{' || c == '[') {
                if (depth == stack.length) return -1;
                stack[depth++] = c == '{' ? '}' : ']';
            } else if (c == '}' || c == ']') {
                if (depth == 0 || stack[--depth] != c) return -1;
                if (depth == 0) return i + 1;
            }
        }
        return -1;
    }

    private static String truncate(String input, int maxChars) {
        return input.substring(0, Character.isHighSurrogate(input.charAt(maxChars - 1)) ? maxChars - 1 : maxChars);
    }

    private static String nonBlankText(Object value) {
        return value instanceof String && !((String) value).trim().isEmpty() ? (String) value : "";
    }

    private static String string(Object value) { return trim(nonBlankText(value)); }

    private static String trim(String value) { return value == null ? "" : value.trim(); }

    private static final class ApiException extends IOException {
        final boolean retryable;
        ApiException(String message){this(message,false);}
        ApiException(String message,boolean retryable){super(message);this.retryable=retryable;}
    }
}
