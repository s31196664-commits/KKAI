package com.kkai.mobile;

import android.app.Activity;
import android.content.ClipData;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.content.pm.Signature;
import android.net.Uri;
import android.os.Build;

import org.json.JSONException;
import org.json.JSONObject;
import org.json.JSONTokener;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.Proxy;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

public final class Updates {
    private static final int MAX_MANIFEST_BYTES = 128 * 1024;
    private static final long MAX_APK_BYTES = 256L * 1024 * 1024;
    private static final long NANOS_PER_SECOND = 1_000_000_000L;
    private static final Pattern APK_FILENAME = Pattern.compile("[A-Za-z0-9][A-Za-z0-9._-]{0,115}\\.apk");
    private static final Pattern SHA256 = Pattern.compile("[A-Fa-f0-9]{64}");

    static final String HTTPS="https://kkshuma.top/kkai-updates/latest.json";
    static final String PUBLIC="http://8.137.216.136:10000/kkai-updates/latest.json";
    static final String LAN="http://192.168.10.100:8788/kkai/latest.json";
    private static final String KEY="MIIBojANBgkqhkiG9w0BAQEFAAOCAY8AMIIBigKCAYEAv5cAo0IvOoNuHAco7aoBQqDWqyoLsfxg+rbcmWezVGs15jMKPkzzO1vzN6J30wb7j2Y32IPqzjcWMueABSJEWkTXzmvt1ObWOqL45LoaKbNYDOT3dnwOk9oNqyUE+ryr1c0raJdnG6uYa/HFEOETo2QzfvyXZLsZmm6JbWXlN2gns9HyuwrUUREKGnQJn+HeSM2+AYQroPu2XTIFEuoW8ZaXgeZeaRC20Nbq/DgEFHNJj6Z2H2BSakgk4Bj7RZfhYxqQXb5uSU9FBkWmOmNefZMJc3FErYTvk1Q0fXpfwLKtn5IfKOg5CTEifVWkTF44Pd721zvQAZqU1mdOe0rMGPvdJO9I+ISQVJSkKeIOsJJV2eb6mBj7WV926o9HWDxMzB9X6lH7pFy6OFX+pp3D4W65qWI/qoWi33g0ssSN/GQ1fhXGYt+942nzA4hjh4G9g5/wLN3U+0QpTrFs2RctQz9L6dj4hFgfMGFXGcwMThBpZds/BCo4vVDwav962ymBAgMBAAE=";
    private Updates() {}
    static Release channel() throws Exception {
        try{return latest(HTTPS);}
        catch(java.net.SocketException | java.net.SocketTimeoutException | java.net.UnknownHostException | FeedUnavailable network){
            // Old public route and the LAN mirror carry the same signed feed.
        }
        try{return latest(PUBLIC);}
        catch(java.net.SocketException | java.net.SocketTimeoutException network){
            return latest(LAN);
        }catch(FeedUnavailable network){return latest(LAN);}
    }
    static final class FeedUnavailable extends IOException {FeedUnavailable(String message){super(message);}}
    static byte[] authenticated(byte[] data) throws IOException {
        try{
            String outer=new String(data,StandardCharsets.UTF_8);requireFlatManifest(outer);
            JSONObject envelope=new JSONObject(outer);
            byte[] signed=java.util.Base64.getDecoder().decode(envelope.getString("signed"));
            java.security.Signature check=java.security.Signature.getInstance("SHA256withRSA");
            check.initVerify(java.security.KeyFactory.getInstance("RSA").generatePublic(new java.security.spec.X509EncodedKeySpec(java.util.Base64.getDecoder().decode(KEY))));
            check.update(signed);
            if(check.verify(java.util.Base64.getDecoder().decode(envelope.getString("signature"))))return signed;
        }catch(Exception invalid){/* Fail closed, including malformed or legacy unsigned feeds. */}
        throw new IOException("更新清单签名校验失败，请稍后重试。");
    }

    public static final class Release {
        public final long versionCode;
        public final String versionName;
        public final String notes;
        private final URI apk;
        private final String sha256;

        private Release(long versionCode, String versionName, String notes, URI apk, String sha256) {
            this.versionCode = versionCode;
            this.versionName = versionName;
            this.notes = notes;
            this.apk = apk;
            this.sha256 = sha256;
        }
    }

    public static void validateManifestUrl(String url) throws Exception {
        manifestUri(url);
    }

    /** Returns null unless the manifest advertises a version newer than the installed version. */
    public static Release check(String manifestUrl, long installedVersion) throws Exception {
        Release current=latest(manifestUrl);
        return current.versionCode>installedVersion?current:null;
    }

    /** Returns validated metadata even when there is nothing to install. */
    public static Release latest(String manifestUrl) throws Exception {
        URI source = manifestUri(manifestUrl);
        byte[] bytes = fetchManifest(source);
        if(HTTPS.equals(source.toString()) || PUBLIC.equals(source.toString()) || LAN.equals(source.toString()))bytes=authenticated(bytes);
        String text = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(bytes)).toString();
        requireFlatManifest(text);
        try {
            JSONTokener reader = new JSONTokener(text);
            Object parsed = reader.nextValue();
            if (!(parsed instanceof JSONObject) || reader.nextClean() != '\0') {
                throw new IOException("更新清单必须是单个 JSON 对象。");
            }
            JSONObject json = (JSONObject) parsed;
            Object value = json.opt("versionCode");
            if (!(value instanceof Integer) && !(value instanceof Long)) {
                throw new IOException("更新清单的 versionCode 必须是正整数。");
            }
            long code = ((Number) value).longValue();
            if (code < 1) throw new IOException("更新清单的 versionCode 必须是正整数。");

            String versionName = getString(json, "versionName", 100).trim();
            if (versionName.isEmpty() || versionName.matches("(?s).*[\\x00-\\x1F\\x7F].*")) {
                throw new IOException("更新清单的 versionName 无效。");
            }
            String notes = getString(json, "notes", 16000);
            String filename = getString(json, "apkFileName", 120);
            if (!APK_FILENAME.matcher(filename).matches()) throw new IOException("更新清单的 APK 文件名无效。");
            String sha256 = getString(json, "sha256", 64);
            if (!SHA256.matcher(sha256).matches()) throw new IOException("更新清单的 SHA-256 无效。");
            URI apk;
            try {
                apk = source.resolve(new URI(getString(json, "apkUrl", 2048))).parseServerAuthority();
            } catch (URISyntaxException | IllegalArgumentException invalid) {
                throw new IOException("更新清单的 APK 地址无效。");
            }
            requireWebUri(apk);
            if (!sameOrigin(source, apk)) {
                throw new IOException("APK 必须与更新清单使用同一协议、主机和端口。");
            }
            String path = apk.getPath();
            if (path == null || !filename.equals(path.substring(path.lastIndexOf('/') + 1))) {
                throw new IOException("APK 地址与更新清单中的文件名不一致。");
            }
            return new Release(code, versionName, notes, apk, sha256.toLowerCase(Locale.ROOT));
        } catch (JSONException invalid) {
            throw new IOException("更新清单不是有效的 JSON。");
        }
    }

    /** Fetches and verifies a release. Run it on a background thread. */
    public static File download(Context context, Release release) throws Exception {
        if (release == null) throw new IllegalArgumentException("缺少待下载的更新。");
        File directory = UpdateProvider.cacheDirectory(context);
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory()) {
            throw new IOException("创建更新缓存失败。");
        }
        File temporary = File.createTempFile("download-", ".apk", directory);
        try {
            downloadBytes(release, temporary);
            verifyApk(context, temporary, release.versionCode);
            File verified = new File(directory, "update-" + release.sha256 + ".apk");
            if (!temporary.renameTo(verified)) throw new IOException("保存已校验的 APK 失败。");
            return verified;
        } finally {
            if (temporary.exists()) temporary.delete();
        }
    }

    static void downloadBytes(Release release, File temporary) throws Exception {
        MessageDigest digest = MessageDigest.getInstance("SHA-256");
        long started = System.nanoTime();
        HttpURLConnection connection = open(release.apk, MAX_APK_BYTES);
        try (InputStream body = connection.getInputStream(); FileOutputStream output = new FileOutputStream(temporary)) {
            byte[] buffer = new byte[32 * 1024];
            long total = 0;
            for (int read; (read = body.read(buffer)) != -1;) {
                total += read;
                if (total > MAX_APK_BYTES) throw new IOException("APK 超过 256 MiB。");
                if (System.nanoTime() - started > 600 * NANOS_PER_SECOND) throw new IOException("下载 APK 超时。");
                digest.update(buffer, 0, read);
                output.write(buffer, 0, read);
            }
            if (total == 0) throw new IOException("下载的 APK 是空文件。");
        } finally {
            connection.disconnect();
        }
        if (!MessageDigest.isEqual(digest.digest(), decodeSha256(release.sha256))) {
            throw new IOException("APK 的 SHA-256 与更新清单不符。");
        }
    }

    /** Hands the verified cache file to a system package installer, granting read access only. */
    public static void install(Activity activity, File apk) throws Exception {
        PackageManager packages = activity.getPackageManager();
        if (!packages.canRequestPackageInstalls()) throw new IOException("请先允许 kkAI 安装未知应用。");
        Uri uri = UpdateProvider.uriFor(activity, apk);
        Intent intent = new Intent(Intent.ACTION_VIEW);
        intent.setDataAndType(uri, UpdateProvider.APK_MIME);
        List<ResolveInfo> installers = packages.queryIntentActivities(intent,
                PackageManager.MATCH_DEFAULT_ONLY | PackageManager.MATCH_SYSTEM_ONLY);
        if (installers.isEmpty()) throw new IOException("没有找到可用的系统 APK 安装器。");
        ResolveInfo installer = installers.get(0);
        intent.setComponent(new ComponentName(installer.activityInfo.packageName, installer.activityInfo.name));
        intent.setClipData(ClipData.newRawUri("kkAI APK", uri));
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        activity.startActivity(intent);
    }

    @SuppressWarnings("deprecation")
    private static void verifyApk(Context context, File apk, long expectedVersion) throws Exception {
        PackageManager packages = context.getPackageManager();
        int flags = Build.VERSION.SDK_INT >= 28
                ? PackageManager.GET_SIGNING_CERTIFICATES : PackageManager.GET_SIGNATURES;
        String name = context.getPackageName();
        PackageInfo current = packages.getPackageInfo(name, flags);
        PackageInfo candidate = packages.getPackageArchiveInfo(apk.getAbsolutePath(), flags);
        if (candidate == null || !name.equals(candidate.packageName)) {
            throw new IOException("下载的 APK 无效，或包名与 kkAI 不一致。");
        }
        if (versionCode(candidate) != expectedVersion || versionCode(candidate) <= versionCode(current)) {
            throw new IOException("APK 版本号与更新清单不符，或不高于当前版本。");
        }
        Signature[] installedSigners = signatures(current);
        Signature[] newSigners = signatures(candidate);
        if (installedSigners == null || installedSigners.length == 0 || newSigners == null
                || !new HashSet<>(Arrays.asList(installedSigners)).equals(new HashSet<>(Arrays.asList(newSigners)))) {
            throw new IOException("APK 的签名证书与当前安装的 kkAI 不一致。");
        }
    }

    @SuppressWarnings("deprecation")
    private static long versionCode(PackageInfo info) {
        return Build.VERSION.SDK_INT >= 28 ? info.getLongVersionCode() : info.versionCode;
    }

    @SuppressWarnings("deprecation")
    private static Signature[] signatures(PackageInfo info) {
        if (Build.VERSION.SDK_INT < 28) return info.signatures;
        return info.signingInfo == null ? null : info.signingInfo.getApkContentsSigners();
    }

    private static URI manifestUri(String url) throws Exception {
        if (url == null || url.trim().isEmpty()) throw new IOException("请填写更新清单地址。");
        url = url.trim();
        if (url.length() > 2048) throw new IOException("更新清单地址过长。");
        try {
            URI candidate=requireWebUri(new URI(url).parseServerAuthority());
            if ("http".equalsIgnoreCase(candidate.getScheme())&&"8.137.216.136".equals(candidate.getHost())&&!PUBLIC.equals(candidate.toString()))
                throw new IOException("公网清单路径不正确。");
            return candidate;
        } catch (URISyntaxException invalid) {
            throw new IOException("更新清单地址格式无效。");
        }
    }

    private static URI requireWebUri(URI uri) throws IOException {
        String host = uri.getHost();
        boolean secure = "https".equalsIgnoreCase(uri.getScheme());
        boolean plain = "http".equalsIgnoreCase(uri.getScheme());
        int port = uri.getPort();
        String authority = port == -1 ? host : host + ":" + port;
        if ((!secure && !plain) || host == null || host.isEmpty() || uri.getRawUserInfo() != null
                || uri.getRawQuery() != null || uri.getRawFragment() != null || port == 0 || port > 65535
                || !authority.equals(uri.getRawAuthority())) {
            throw new IOException("更新地址须为不含账号、参数或片段的 HTTPS 或局域网 HTTP 地址。");
        }
        boolean pinnedPublic="8.137.216.136".equals(host)&&port==10000&&uri.getRawPath()!=null
                &&uri.getRawPath().matches("/kkai-updates/(latest[.]json|kkAI-[0-9]+[.][0-9]+[.][0-9]+[.]apk)");
        if (plain && !pinnedPublic && !privateIpLiteral(host)) {
            throw new IOException("HTTP 更新地址只允许使用局域网私有 IP 或回环 IP。");
        }
        return uri;
    }

    private static boolean privateIpLiteral(String host) {
        if (host.startsWith("[") && host.endsWith("]")) {
            String literal = host.substring(1, host.length() - 1);
            if (!literal.contains(":") || !literal.matches("[a-fA-F0-9:]+")) return false;
            try {
                InetAddress address = InetAddress.getByName(literal);
                return address instanceof Inet6Address
                        && (address.isLoopbackAddress() || (address.getAddress()[0] & 0xfe) == 0xfc);
            } catch (IOException invalid) {
                return false;
            }
        }
        String[] parts = host.split("\\.", -1);
        if (parts.length != 4) return false;
        int[] address = new int[4];
        for (int i = 0; i < 4; i++) {
            if (!parts[i].matches("0|[1-9][0-9]{0,2}")) return false;
            address[i] = Integer.parseInt(parts[i]);
            if (address[i] > 255) return false;
        }
        return address[0] == 10 || address[0] == 127
                || (address[0] == 192 && address[1] == 168)
                || (address[0] == 172 && address[1] >= 16 && address[1] <= 31)
                || (address[0] == 169 && address[1] == 254);
    }

    private static boolean sameOrigin(URI first, URI second) {
        return first.getScheme().equalsIgnoreCase(second.getScheme())
                && first.getHost().equalsIgnoreCase(second.getHost()) && effectivePort(first) == effectivePort(second);
    }

    private static int effectivePort(URI uri) {
        if (uri.getPort() != -1) return uri.getPort();
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private static HttpURLConnection open(URI uri, long maxBytes) throws IOException {
        HttpURLConnection connection = (HttpURLConnection) ("http".equalsIgnoreCase(uri.getScheme())
                ? uri.toURL().openConnection(Proxy.NO_PROXY) : uri.toURL().openConnection());
        boolean opened = false;
        try {
            connection.setInstanceFollowRedirects(false);
            connection.setUseCaches(false);
            connection.setConnectTimeout(maxBytes==MAX_MANIFEST_BYTES?3500:10000);
            connection.setReadTimeout(maxBytes==MAX_MANIFEST_BYTES?5500:15000);
            connection.setRequestProperty("Accept-Encoding", "identity");
            connection.setRequestProperty("Cache-Control", "no-cache");
            int status = connection.getResponseCode();
            if (status != HttpURLConnection.HTTP_OK) {
                throw new FeedUnavailable("更新服务器返回 HTTP " + status + "（不接受重定向）。");
            }
            if (connection.getContentLengthLong() > maxBytes) throw new IOException("更新文件超出大小限制。");
            String encoding = connection.getContentEncoding();
            if (encoding != null && !"identity".equalsIgnoreCase(encoding)) {
                throw new IOException("更新服务器应直接返回原始文件。");
            }
            opened = true;
            return connection;
        } finally {
            if (!opened) connection.disconnect();
        }
    }

    private static byte[] fetchManifest(URI source) throws IOException {
        long started = System.nanoTime();
        HttpURLConnection connection = open(source, MAX_MANIFEST_BYTES);
        try (InputStream body = connection.getInputStream();
             ByteArrayOutputStream output = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[4096];
            for (int read; (read = body.read(buffer)) != -1;) {
                if (output.size() + read > MAX_MANIFEST_BYTES) throw new IOException("更新清单超过 128 KiB。");
                if (System.nanoTime() - started > 30 * NANOS_PER_SECOND) throw new IOException("获取更新清单超时。");
                output.write(buffer, 0, read);
            }
            return output.toByteArray();
        } finally {
            connection.disconnect();
        }
    }

    private static String getString(JSONObject json, String name, int maximum) throws IOException {
        Object value = json.opt(name);
        if (!(value instanceof String) || ((String) value).length() > maximum) {
            throw new IOException("更新清单字段无效：" + name);
        }
        return (String) value;
    }

    // Android's JSONTokener accepts extensions such as comments and recursively parses
    // collections. This feed only needs one flat object with string and integer values.
    private static void requireFlatManifest(String text) throws IOException {
        boolean inString = false;
        boolean escaped = false;
        boolean sawBrace = false;
        for (int i = 0; i < text.length(); i++) {
            char c = text.charAt(i);
            if (inString) {
                if (c < ' ' || (escaped && "\"\\/bfnrtu".indexOf(c) < 0)) throw invalidManifest();
                if (escaped) escaped = false;
                else if (c == '\\') escaped = true;
                else if (c == '"') inString = false;
            } else if (c == '"') {
                inString = true;
            } else if (c == '{') {
                if (sawBrace) throw invalidManifest();
                sawBrace = true;
            } else if (c >= '0' && c <= '9') {
                if (c == '0' && (i == 0 || !isDigit(text.charAt(i - 1)))
                        && i + 1 < text.length() && isDigit(text.charAt(i + 1))) throw invalidManifest();
            } else if ("} ,:\t\r\n".indexOf(c) < 0) {
                throw invalidManifest();
            }
        }
    }

    private static boolean isDigit(char c) {
        return c >= '0' && c <= '9';
    }

    private static IOException invalidManifest() {
        return new IOException("更新清单必须是仅含字符串和正整数的 JSON 对象。");
    }

    private static byte[] decodeSha256(String text) {
        byte[] result = new byte[32];
        for (int i = 0; i < result.length; i++) {
            int position = i * 2;
            result[i] = (byte) ((Character.digit(text.charAt(position), 16) << 4)
                    | Character.digit(text.charAt(position + 1), 16));
        }
        return result;
    }
}
