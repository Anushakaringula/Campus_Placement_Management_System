package com.iiitbasar.placement.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.NoSuchFileException;
import java.time.Duration;

/**
 * Keeps files in a private bucket of Supabase Storage. Browsers never get an address of the bucket: every
 * file goes through this backend, which checks the user first, exactly as with local files.
 *
 * The secret key can read and write everything in the Supabase project, so it stays on the server, and the
 * project should be used for nothing else.
 */
@Component
@ConditionalOnProperty(name = "app.storage.type", havingValue = "supabase")
public class SupabaseFileStorage implements FileStorage {

    private static final Logger log = LoggerFactory.getLogger(SupabaseFileStorage.class);

    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(10);
    private static final Duration TIMEOUT = Duration.ofSeconds(30);

    private final HttpClient http = HttpClient.newBuilder().connectTimeout(CONNECT_TIMEOUT).build();
    private final JsonMapper json;
    private final String api;
    private final String secretKey;
    private final String bucket;

    public SupabaseFileStorage(
            JsonMapper json,
            @Value("${app.storage.supabase.url}") String url,
            @Value("${app.storage.supabase.secret-key}") String secretKey,
            @Value("${app.storage.supabase.bucket}") String bucket) {

        if (!url.matches("https?://[^\\s/?#]+/?") || secretKey.isBlank() || !bucket.matches("[a-z0-9-]+")) {
            throw new IllegalArgumentException("STORAGE_TYPE=supabase needs SUPABASE_URL such as "
                + "https://abc.supabase.co, SUPABASE_SECRET_KEY and SUPABASE_BUCKET");
        }

        this.json = json;
        this.api = url.replaceAll("/$", "") + "/storage/v1";
        this.secretKey = secretKey;
        this.bucket = bucket;

        requirePrivateBucket();
    }

    /** x-upsert is not sent, so an existing file can never be replaced. */
    @Override
    public void store(String key, byte[] content) throws IOException {

        HttpResponse<InputStream> response = send(request("/object/" + bucket + "/" + StorageKeys.check(key))
                .header("Content-Type", key.endsWith(".pdf") ? "application/pdf" : "application/octet-stream")
                .POST(HttpRequest.BodyPublishers.ofByteArray(content)));

        try (InputStream body = response.body()) {
            if (response.statusCode() != 200) {
                throw failed("store", response.statusCode(), body);
            }
        }
    }

    @Override
    public InputStream open(String key) throws IOException {

        HttpResponse<InputStream> response =
                send(request("/object/authenticated/" + bucket + "/" + StorageKeys.check(key)).GET());

        if (response.statusCode() == 200) {
            return response.body();
        }

        try (InputStream body = response.body()) {
            throw failed("open", response.statusCode(), body);
        }
    }

    @Override
    public void delete(String key) throws IOException {

        HttpResponse<InputStream> response =
                send(request("/object/" + bucket + "/" + StorageKeys.check(key)).DELETE());

        try (InputStream body = response.body()) {
            if (response.statusCode() != 200) {
                throw failed("delete", response.statusCode(), body);
            }
        } catch (NoSuchFileException e) {
            // Already gone, which is what the caller wants.
        }
    }

    /**
     * A public bucket would let anybody with an address read resumes, so the application refuses to start
     * with one. If Supabase does not answer, only uploads and downloads fail until it is back.
     */
    private void requirePrivateBucket() {
        try {
            HttpResponse<InputStream> response = send(request("/bucket/" + bucket).GET());
            try (InputStream body = response.body()) {
                if (response.statusCode() != 200) {
                    throw failed("bucket", response.statusCode(), body);
                }
                if (json.readTree(body).path("public").asBoolean(true)) {
                    throw new IllegalStateException("The Supabase bucket must be private");
                }
            }
        } catch (IOException | JacksonException e) {
            log.error("The Supabase bucket could not be checked: {}. Uploads and downloads will fail", e.getMessage());
        }
    }

    private HttpRequest.Builder request(String path) {

        HttpRequest.Builder request = HttpRequest.newBuilder(URI.create(api + path))
                .timeout(TIMEOUT)
                .header("apikey", secretKey);

        // The older service_role keys are JWTs and are also expected here. The newer sb_secret_ keys must not be.
        if (secretKey.startsWith("eyJ")) {
            request.header("Authorization", "Bearer " + secretKey);
        }
        return request;
    }

    private HttpResponse<InputStream> send(HttpRequest.Builder request) throws IOException {
        try {
            return http.send(request.build(), HttpResponse.BodyHandlers.ofInputStream());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IOException("Interrupted", e);
        }
    }

    /**
     * Supabase answers 400 for many problems and puts the real status into the body, such as
     * {"statusCode":"404","error":"not_found"}. Only numbers go into the message, so it is safe to log.
     */
    private IOException failed(String action, int status, InputStream body) throws IOException {

        String real = "" + status;
        String text = new String(body.readNBytes(2000), StandardCharsets.UTF_8);
        try {
            JsonNode code = json.readTree(text).path("statusCode");
            if (code.isValueNode() && code.asString().matches("\\d{3}")) {
                real = code.asString();
            }
        } catch (JacksonException e) {
            // Not JSON, for example a page of a proxy. The status is enough.
        }

        return real.equals("404") && !action.equals("bucket")
            ? new NoSuchFileException("file")
            : new IOException("Supabase " + action + " answered " + real);
    }
}
