package com.kkai.mobile;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.File;
import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

public final class UpdateSmoke {
    private interface Action { void run() throws Exception; }
    private static final String SHA = "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad";
    private static int passed;

    public static void main(String[] args) throws Exception {
        Updates.validateManifestUrl("https://updates.example/latest.json");
        Updates.validateManifestUrl("http://192.168.1.5:8888/latest.json");
        Updates.validateManifestUrl("http://[::1]/latest.json");
        Updates.validateManifestUrl("http://[fd12:3456::5]/latest.json");
        Updates.validateManifestUrl(Updates.PUBLIC);
        passed += 5;
        fails("public host only accepts the pinned manifest path",()->Updates.validateManifestUrl(Updates.PUBLIC.replace("latest.json","kkAI-1.0.3.apk")));
        fails("wrong public port",()->Updates.validateManifestUrl(Updates.PUBLIC.replace(":10000",":10001")));
        fails("public manifest rejects unsigned payload",()->Updates.authenticated("{}".getBytes(StandardCharsets.UTF_8)));
        for (String url : new String[] {
                "http://8.8.8.8/latest.json",
                "http://updates.example/latest.json",
                "http://127.000.000.001/latest.json",
                "http://[::ffff:127.0.0.1]/latest.json",
                "https://name:pass@updates.example/latest.json",
                "https://updates.example:65536/latest.json",
                "https://updates.example/latest.json#fragment",
                "file:///latest.json"
        }) fails("reject " + url, () -> Updates.validateManifestUrl(url));

        AtomicReference<String> manifest = new AtomicReference<>(manifest("2", "kkai-2.apk", "kkai-2.apk", SHA));
        AtomicReference<byte[]> apkBody = new AtomicReference<>("abc".getBytes(StandardCharsets.UTF_8));
        AtomicInteger redirectTargetHits = new AtomicInteger();
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/feed/latest.json", x -> send(x, manifest.get().getBytes(StandardCharsets.UTF_8)));
        server.createContext("/feed/kkai-2.apk", x -> send(x, apkBody.get()));
        server.createContext("/feed/redirect.apk", x -> {
            x.getResponseHeaders().set("Location", "redirect-target.apk");
            x.sendResponseHeaders(302, -1);
            x.close();
        });
        server.createContext("/feed/redirect-target.apk", x -> {
            redirectTargetHits.incrementAndGet();
            send(x, apkBody.get());
        });
        server.start();
        File scratch = new File(args[0], "download.part");
        try {
            String url = "http://127.0.0.1:" + server.getAddress().getPort() + "/feed/latest.json";
            Updates.Release release = Updates.check(url, 1);
            verify("new release with Chinese notes", release != null && release.versionCode == 2
                    && "2.0".equals(release.versionName) && "修复聊天\n新增检查更新".equals(release.notes));
            verify("current release notes remain readable", Updates.latest(url).versionCode == 2 && Updates.latest(url).notes.equals(release.notes));
            verify("up to date", Updates.check(url, 2) == null);
            verify("no downgrade", Updates.check(url, 3) == null);

            Updates.downloadBytes(release, scratch);
            verify("literal digest matches downloaded bytes",
                    Arrays.equals(Files.readAllBytes(scratch.toPath()), new byte[] {97, 98, 99}));
            apkBody.set(new byte[] {97, 98, 100});
            fails("reject SHA-256 mismatch", () -> Updates.downloadBytes(release, scratch));

            for (String version : new String[] {"\"2\"", "2.0", "-1", "0", "9223372036854775808"}) {
                manifest.set(manifest(version, "kkai-2.apk", "kkai-2.apk", SHA));
                fails("reject invalid numeric version " + version, () -> Updates.check(url, 1));
            }
            for (String target : new String[] {
                    "http://127.0.0.1:1234/feed/kkai-2.apk",
                    "//localhost:" + server.getAddress().getPort() + "/feed/kkai-2.apk",
                    "https://127.0.0.1:" + server.getAddress().getPort() + "/feed/kkai-2.apk",
                    "another.apk"
            }) {
                manifest.set(manifest("2", target, "kkai-2.apk", SHA));
                fails("reject different origin or APK filename " + target, () -> Updates.check(url, 1));
            }
            manifest.set(manifest("2", "kkai-2.apk", "kkai-2.apk", "bad-sha"));
            fails("reject malformed SHA-256", () -> Updates.check(url, 1));

            manifest.set(manifest("2", "redirect.apk", "redirect.apk", SHA));
            Updates.Release redirected = Updates.check(url, 1);
            fails("do not follow APK redirect", () -> Updates.downloadBytes(redirected, scratch));
            verify("redirect endpoint was never reached", redirectTargetHits.get() == 0);

            manifest.set(manifest("2", "kkai-2.apk", "kkai-2.apk", SHA) + "{}");
            fails("reject trailing JSON", () -> Updates.check(url, 1));
            manifest.set(manifest("2", "kkai-2.apk", "kkai-2.apk", SHA) + "\0{}");
            fails("reject document containing a raw null", () -> Updates.check(url, 1));
            String normal = manifest("2", "kkai-2.apk", "kkai-2.apk", SHA);
            manifest.set(normal.substring(0, normal.length() - 1) + ",\"extra\":{\"value\":1}}");
            fails("reject nested metadata in flat manifest", () -> Updates.check(url, 1));
        } finally {
            server.stop(0);
            Files.deleteIfExists(scratch.toPath());
        }
        System.out.println("UpdateSmoke: " + passed + " checks passed");
    }

    private static String manifest(String version, String url, String filename, String sha) {
        return "{\"versionCode\":" + version + ",\"versionName\":\"2.0\",\"notes\":\"修复聊天\\n新增检查更新\","
                + "\"apkUrl\":\"" + url + "\",\"apkFileName\":\"" + filename + "\",\"sha256\":\"" + sha + "\"}";
    }

    private static void send(HttpExchange exchange, byte[] bytes) throws IOException {
        exchange.sendResponseHeaders(200, bytes.length);
        try (java.io.OutputStream output = exchange.getResponseBody()) {
            output.write(bytes);
        }
    }

    private static void fails(String name, Action action) throws Exception {
        try {
            action.run();
        } catch (IllegalArgumentException | IOException expected) {
            passed++;
            return;
        }
        throw new AssertionError(name);
    }

    private static void verify(String name, boolean value) {
        if (!value) throw new AssertionError(name);
        passed++;
    }
}
