package com.iiitbasar.placement.storage;

import com.iiitbasar.placement.FakeHttpService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.json.JsonMapper;

import java.io.IOException;
import java.nio.file.NoSuchFileException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SupabaseFileStorageTest {

    private static final String KEY = "resumes/0f8fad5b-d9cb-469f-a165-70867728950e.pdf";
    private static final String OBJECT = "/storage/v1/object/resumes/" + KEY;
    private static final String READ = "/storage/v1/object/authenticated/resumes/" + KEY;
    private static final String MISSING = "{\"statusCode\":\"404\",\"error\":\"not_found\",\"message\":\"Object not found\"}";

    private FakeHttpService supabase;

    @BeforeEach
    void start() throws IOException {
        supabase = new FakeHttpService().answer("GET /storage/v1/bucket/resumes", 200, "{\"public\":false}");
    }

    @AfterEach
    void stop() {
        supabase.close();
    }

    @Test
    void storesReadsAndDeletes() throws IOException {
        supabase.answer("POST " + OBJECT, 200, "{}").answer("GET " + READ, 200, "content").answer("DELETE " + OBJECT, 200, "{}");
        SupabaseFileStorage storage = storage("sb_secret_abc");

        storage.store(KEY, new byte[]{1, 2, 3});
        FakeHttpService.Request upload = supabase.requests.getLast();
        assertThat(upload.body()).containsExactly(1, 2, 3);
        assertThat(upload.header("Content-Type")).isEqualTo("application/pdf");
        assertThat(upload.header("apikey")).isEqualTo("sb_secret_abc");
        assertThat(upload.header("Authorization")).as("only for the older keys").isNull();

        try (var content = storage.open(KEY)) {
            assertThat(new String(content.readAllBytes())).isEqualTo("content");
        }
        storage.delete(KEY);
        assertThat(supabase.requests.getLast().line()).isEqualTo("DELETE " + OBJECT);
    }

    @Test
    void anOlderJwtKeyIsAlsoSentAsAToken() {
        storage("eyJabc");
        assertThat(supabase.requests.getLast().header("Authorization")).isEqualTo("Bearer eyJabc");
    }

    @Test
    void aMissingFileIsRecognisedInBothForms() throws IOException {
        SupabaseFileStorage storage = storage("sb_secret_abc");
        for (int status : new int[]{400, 404}) {
            supabase.answer("GET " + READ, status, MISSING).answer("DELETE " + OBJECT, status, MISSING);
            assertThatThrownBy(() -> storage.open(KEY)).isInstanceOf(NoSuchFileException.class);
            storage.delete(KEY);
        }
    }

    @Test
    void otherFailuresAreErrorsWithoutTheKey() {
        SupabaseFileStorage storage = storage("sb_secret_abc");
        supabase.answer("POST " + OBJECT, 400, "{\"statusCode\":\"409\",\"error\":\"Duplicate\"}");
        assertThatThrownBy(() -> storage.store(KEY, new byte[1]))
            .isInstanceOf(IOException.class).isNotInstanceOf(NoSuchFileException.class)
            .hasMessage("Supabase store answered 409");
        supabase.answer("DELETE " + OBJECT, 503, "<html>");
        assertThatThrownBy(() -> storage.delete(KEY)).hasMessage("Supabase delete answered 503");
        assertThatThrownBy(() -> storage.open("../secret")).isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void refusesAPublicBucketButSurvivesAnOutage() {
        supabase.answer("GET /storage/v1/bucket/resumes", 200, "{\"public\":true}");
        assertThatThrownBy(() -> storage("sb_secret_abc")).hasMessageContaining("must be private");

        supabase.answer("GET /storage/v1/bucket/resumes", 503, "");
        storage("sb_secret_abc");
        assertThatThrownBy(() -> new SupabaseFileStorage(new JsonMapper(), supabase.url(), "", "resumes"))
            .hasMessageContaining("SUPABASE_SECRET_KEY");
    }

    private SupabaseFileStorage storage(String key) {
        return new SupabaseFileStorage(new JsonMapper(), supabase.url() + "/", key, "resumes");
    }
}
