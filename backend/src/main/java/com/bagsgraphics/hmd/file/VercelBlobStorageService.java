package com.bagsgraphics.hmd.file;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.URLEncoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import com.bagsgraphics.hmd.common.ApiException;

/**
 * Stores files in a PRIVATE Vercel Blob store (STORAGE_DRIVER=vercel-blob, BLOB_READ_WRITE_TOKEN from the store).
 * Students' photos are never public links: uploads are private, and reads go through this server with the store token,
 * after the app's own access checks. Requests follow the official @vercel/blob SDK (API version 13).
 */
@Service
@ConditionalOnProperty(name = "app.storage.driver", havingValue = "vercel-blob")
public class VercelBlobStorageService implements StorageService {

    static final String API_VERSION = "13";
    private static final String PREFIX = "hmd/";

    private final String token;
    private final String storeId;
    private final String apiUrl;
    private final String blobBase;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @Autowired
    public VercelBlobStorageService(@Value("${BLOB_READ_WRITE_TOKEN:}") String token) {
        this(token, "https://vercel.com/api/blob", null);
    }

    /** apiUrl and blobBase are overridable for tests; blobBase null = the store's private host. */
    VercelBlobStorageService(String token, String apiUrl, String blobBase) {
        if (token == null || token.isBlank()) {
            throw new IllegalStateException("STORAGE_DRIVER=vercel-blob needs BLOB_READ_WRITE_TOKEN (from the Vercel Blob store).");
        }
        this.token = token.strip();
        String[] parts = this.token.split("_");
        this.storeId = parts.length > 3 ? parts[3] : "";
        if (storeId.isEmpty()) {
            throw new IllegalStateException("BLOB_READ_WRITE_TOKEN doesn't look like a Vercel Blob read-write token.");
        }
        this.apiUrl = apiUrl;
        this.blobBase = blobBase != null ? blobBase : "https://" + storeId + ".private.blob.vercel-storage.com";
    }

    private HttpRequest.Builder api(String path) {
        return HttpRequest.newBuilder(URI.create(apiUrl + path))
                .timeout(Duration.ofSeconds(30))
                .header("authorization", "Bearer " + token)
                .header("x-api-version", API_VERSION)
                .header("x-vercel-blob-store-id", storeId);
    }

    String blobUrl(String key) {
        return blobBase + "/" + PREFIX + key;
    }

    @Override
    public void put(String key, byte[] bytes) {
        String pathname = URLEncoder.encode(PREFIX + key, StandardCharsets.UTF_8);
        HttpRequest req = api("/?pathname=" + pathname)
                .header("x-vercel-blob-access", "private")
                .header("x-add-random-suffix", "0")
                .header("x-allow-overwrite", "1")
                .header("x-content-type", "application/octet-stream")
                .PUT(HttpRequest.BodyPublishers.ofByteArray(bytes))
                .build();
        send(req, "store the file");
    }

    @Override
    public InputStream get(String key) {
        HttpRequest req = HttpRequest.newBuilder(URI.create(blobUrl(key)))
                .timeout(Duration.ofSeconds(30))
                .header("authorization", "Bearer " + token)
                .GET().build();
        try {
            HttpResponse<InputStream> res = http.send(req, HttpResponse.BodyHandlers.ofInputStream());
            if (res.statusCode() == 404) {
                res.body().close();
                throw ApiException.notFound("File");
            }
            if (res.statusCode() / 100 != 2) {
                res.body().close();
                throw new IllegalStateException("Vercel Blob read failed: " + res.statusCode());
            }
            return res.body();
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    @Override
    public void delete(String key) {
        String body = "{\"urls\":[\"" + blobUrl(key).replace("\\", "\\\\").replace("\"", "\\\"") + "\"]}";
        HttpRequest req = api("/delete")
                .header("content-type", "application/json")
                .POST(HttpRequest.BodyPublishers.ofString(body))
                .build();
        send(req, "delete the file");
    }

    private void send(HttpRequest req, String what) {
        for (int attempt = 1; ; attempt++) {
            try {
                HttpResponse<String> res = http.send(req, HttpResponse.BodyHandlers.ofString());
                if (res.statusCode() / 100 == 2) {
                    return;
                }
                if (res.statusCode() < 500 || attempt == 3) {
                    throw new IllegalStateException("Vercel Blob couldn't " + what + ": " + res.statusCode());
                }
            } catch (IOException e) {
                if (attempt == 3) throw new UncheckedIOException(e);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
            try {
                Thread.sleep(300L * attempt);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new IllegalStateException(e);
            }
        }
    }
}
