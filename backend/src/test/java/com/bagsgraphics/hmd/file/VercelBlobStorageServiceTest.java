package com.bagsgraphics.hmd.file;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;

import com.sun.net.httpserver.HttpServer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.bagsgraphics.hmd.common.ApiException;

/** Against a fake Blob API: private uploads, token on every call, reads and deletes by the store URL. */
class VercelBlobStorageServiceTest {

    static final String TOKEN = "vercel_blob_rw_storeABC_secret123";

    HttpServer server;
    final Map<String, byte[]> blobs = new ConcurrentHashMap<>();
    final List<String> seen = new CopyOnWriteArrayList<>();
    VercelBlobStorageService svc;

    @BeforeEach
    void start() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/api/blob", ex -> {
            String auth = ex.getRequestHeaders().getFirst("authorization");
            seen.add(ex.getRequestMethod() + " " + ex.getRequestURI() + " access=" + ex.getRequestHeaders().getFirst("x-vercel-blob-access")
                    + " version=" + ex.getRequestHeaders().getFirst("x-api-version") + " store=" + ex.getRequestHeaders().getFirst("x-vercel-blob-store-id"));
            byte[] body = ex.getRequestBody().readAllBytes();
            int status = ("Bearer " + TOKEN).equals(auth) ? 200 : 403;
            if (status == 200 && "PUT".equals(ex.getRequestMethod())) {
                String pathname = java.net.URLDecoder.decode(ex.getRequestURI().getQuery().replace("pathname=", ""), StandardCharsets.UTF_8);
                blobs.put(pathname, body);
            } else if (status == 200 && ex.getRequestURI().getPath().endsWith("/delete")) {
                String json = new String(body, StandardCharsets.UTF_8);
                blobs.keySet().removeIf(k -> json.contains("/" + k));
            }
            ex.sendResponseHeaders(status, -1);
            ex.close();
        });
        server.createContext("/store", ex -> {
            String key = ex.getRequestURI().getPath().substring("/store/".length());
            byte[] b = ("Bearer " + TOKEN).equals(ex.getRequestHeaders().getFirst("authorization")) ? blobs.get(key) : null;
            if (b == null) {
                ex.sendResponseHeaders(404, -1);
            } else {
                ex.sendResponseHeaders(200, b.length);
                ex.getResponseBody().write(b);
            }
            ex.close();
        });
        server.start();
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        svc = new VercelBlobStorageService(TOKEN, base + "/api/blob", base + "/store");
    }

    @AfterEach
    void stop() {
        server.stop(0);
    }

    @Test
    void storesPrivatelyReadsBackAndDeletes() throws Exception {
        svc.put("2026/12/abc", "photo-bytes".getBytes(StandardCharsets.UTF_8));
        assertThat(seen.get(0)).contains("PUT /api/blob/?pathname=hmd%2F2026%2F12%2Fabc").contains("access=private")
                .contains("version=" + VercelBlobStorageService.API_VERSION).contains("store=storeABC");
        try (var in = svc.get("2026/12/abc")) {
            assertThat(new String(in.readAllBytes(), StandardCharsets.UTF_8)).isEqualTo("photo-bytes");
        }
        svc.delete("2026/12/abc");
        assertThat(blobs).isEmpty();
        assertThatThrownBy(() -> svc.get("2026/12/abc")).isInstanceOf(ApiException.class);
    }

    @Test
    void refusesMissingOrMalformedTokensAndReportsApiErrors() {
        assertThatThrownBy(() -> new VercelBlobStorageService("", "x", "y")).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new VercelBlobStorageService("not-a-token", "x", "y")).isInstanceOf(IllegalStateException.class);
        String base = "http://127.0.0.1:" + server.getAddress().getPort();
        var wrong = new VercelBlobStorageService("vercel_blob_rw_storeABC_wrong", base + "/api/blob", base + "/store");
        assertThatThrownBy(() -> wrong.put("k", new byte[] {1})).isInstanceOf(IllegalStateException.class).hasMessageContaining("403");
        assertThat(new VercelBlobStorageService(TOKEN).blobUrl("a/b")).isEqualTo("https://storeABC.private.blob.vercel-storage.com/hmd/a/b");
    }
}
