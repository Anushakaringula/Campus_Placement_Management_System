package com.iiitbasar.placement;

import com.iiitbasar.placement.config.FileCleanupWorker;
import com.iiitbasar.placement.dto.ApplicationRequest;
import com.iiitbasar.placement.repository.ApplicationRepository;
import com.iiitbasar.placement.repository.ResumeRepository;
import com.iiitbasar.placement.repository.StudentRepository;
import com.iiitbasar.placement.service.ApplicationService;
import com.iiitbasar.placement.service.AuditService;
import com.iiitbasar.placement.service.ResumeService;
import com.iiitbasar.placement.storage.FileStorage;
import com.iiitbasar.placement.storage.StoredFiles;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationContext;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.util.FileSystemUtils;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Uploading, choosing, submitting and reading resumes, and keeping files and database in step. */
class ResumeApiTest extends ConcurrencyTestSupport {

    private static final String MINE = "/students/me/resumes";

    @Autowired
    private StoredFiles storedFiles;

    @Autowired
    private FileStorage storage;

    @Autowired
    private ApplicationService applicationService;

    @Autowired
    private ResumeRepository resumeRepository;

    @Autowired
    private StudentRepository studentRepository;

    @Autowired
    private ApplicationRepository applicationRepository;

    @Autowired
    private AuditService auditService;

    @Autowired
    private PlatformTransactionManager transactionManager;

    @Autowired
    private Clock clock;

    @Autowired
    private ApplicationContext context;

    @Value("${app.storage.local-directory}")
    private Path folder;

    @BeforeEach
    void startEmpty() throws IOException {
        assertThat(folder).isEqualTo(Path.of("target/test-storage"));
        FileSystemUtils.deleteRecursively(folder);
        jdbc.execute("TRUNCATE pending_file_deletions");
        saveProfile("POST", 9.0, 2027);
    }

    private long uploaded(String text) {
        Reply reply = upload(student, text + ".pdf", pdf(text), false);
        assertThat(reply.status()).as(reply.raw()).isEqualTo(201);
        return reply.body().get("id").asLong();
    }

    private Reply applyWith(String token, long job, Object resumeId) {
        return call("POST", "/jobs/" + job + "/apply", token, Map.of("resumeId", resumeId));
    }

    private long applied(long resume) {
        Reply reply = applyWith(student, publishedJob(companyA), resume);
        assertThat(reply.status()).as(reply.raw()).isEqualTo(201);
        return reply.body().get("id").asLong();
    }

    private long files() {
        try {
            if (!Files.exists(folder.resolve("resumes"))) {
                return 0;
            }
            try (var all = Files.list(folder.resolve("resumes"))) {
                return all.count();
            }
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    private long defaultId() {
        return jdbc.queryForObject("SELECT id FROM resumes WHERE is_default", Long.class);
    }


    // ---------- The student's own resumes ----------

    @Test
    void versionsAndTheDefault() {
        long first = uploaded("one");
        long second = uploaded("two");
        assertThat(defaultId()).isEqualTo(first);

        Reply third = upload(student, "three.pdf", pdf("three"), true);
        assertThat(third.body().get("version").asInt()).isEqualTo(3);
        assertThat(third.body().get("isDefault").asBoolean()).isTrue();
        assertThat(third.raw()).doesNotContain("resumes/", "storage", "sha256");

        assertThat(call("PATCH", MINE + "/" + second + "/default", student, null).body().get("isDefault").asBoolean())
            .isTrue();
        assertThat(defaultId()).isEqualTo(second);

        Reply list = call("GET", MINE, student, null);
        assertThat(list.body().get(0).get("fileName").asString()).isEqualTo("three.pdf");
        assertThat(list.body().get(2).get("version").asInt()).isEqualTo(1);
        assertThat(list.body().get(2).get("sizeBytes").asInt()).isEqualTo(pdf("one").length);
    }

    @Test
    void downloadReturnsTheSameBytesAsAPrivatePdf() {
        long id = uploaded("one");
        HttpResponse<byte[]> file = download(MINE + "/" + id + "/file", student);

        assertThat(file.statusCode()).isEqualTo(200);
        assertThat(file.body()).isEqualTo(pdf("one"));
        assertThat(file.headers().firstValue("Content-Type")).contains("application/pdf");
        assertThat(file.headers().firstValue("Content-Disposition").orElseThrow()).startsWith("attachment").contains("one.pdf");
        assertThat(file.headers().firstValue("X-Content-Type-Options")).contains("nosniff");
        assertThat(file.headers().firstValue("Cache-Control").orElseThrow()).contains("no-store");
    }

    @Test
    void deletingRemovesTheFileAfterwardsAndNeverReusesAVersion() {
        long first = uploaded("one");
        long second = uploaded("two");

        Reply refused = call("DELETE", MINE + "/" + first, student, null);
        assertThat(refused.status()).isEqualTo(409);
        assertThat(refused.text("message")).contains("default");
        assertThat(count("resumes")).isEqualTo(2);
        assertThat(count("pending_file_deletions")).isZero();

        assertThat(call("DELETE", MINE + "/" + second, student, null).status()).isEqualTo(204);
        assertThat(call("DELETE", MINE + "/" + second, student, null).status()).isEqualTo(404);
        assertThat(download(MINE + "/" + second + "/file", student).statusCode()).isEqualTo(404);
        storedFiles.deleteDue();
        assertThat(files()).isEqualTo(1);
        assertThat(count("pending_file_deletions")).isZero();

        // The deleted file can be uploaded again, with a new number.
        assertThat(upload(student, "two.pdf", pdf("two"), false).body().get("version").asInt()).isEqualTo(3);

        // The last one can go, although it is the default.
        long third = jdbc.queryForObject("SELECT id FROM resumes WHERE version = 3", Long.class);
        assertThat(call("DELETE", MINE + "/" + third, student, null).status()).isEqualTo(204);
        assertThat(call("DELETE", MINE + "/" + first, student, null).status()).isEqualTo(204);
        storedFiles.deleteDue();
        assertThat(files()).isZero();
    }

    @Test
    void invalidUploadsLeaveNothingBehind() {
        assertThat(upload(student, "cv.pdf", "<html>".getBytes(), false).body().get("errors").get("file").asString())
            .isEqualTo("This is not a PDF file");
        assertThat(upload(student, "cv.exe", pdf("x"), false).status()).isEqualTo(400);
        assertThat(upload(student, "cv.pdf", new byte[0], false).status()).isEqualTo(400);
        assertThat(upload(student, "cv.pdf", null, false).status()).isEqualTo(400);
        assertThat(call("POST", MINE, student, Map.of("file", "x")).status()).isEqualTo(415);

        for (int megabytes : List.of(5, 9)) {
            Reply large = upload(student, "cv.pdf", new byte[megabytes * 1024 * 1024 + 1], false);
            assertThat(large.status()).isEqualTo(413);
            assertThat(large.text("message")).isEqualTo("The file must be 5 MB or smaller");
        }
        assertThat(files()).isZero();
        assertThat(count("pending_file_deletions")).isZero();
    }

    @Test
    void theSameFileAndTooManyFilesAreRefused() {
        uploaded("0");
        Reply again = upload(student, "other name.pdf", pdf("0"), false);
        assertThat(again.status()).isEqualTo(409);
        assertThat(again.text("message")).contains("version 1");

        for (int i = 1; i < 10; i++) {
            uploaded("" + i);
        }
        assertThat(upload(student, "11.pdf", pdf("11"), false).text("message")).contains("Delete one first");

        // A submitted one cannot be deleted, so it does not count.
        applied(defaultId());
        assertThat(upload(student, "11.pdf", pdf("11"), false).status()).isEqualTo(201);
    }

    @Test
    void aProfileIsNeededFirst() {
        register("new@example.com");
        String token = login("new@example.com");
        assertThat(upload(token, "cv.pdf", pdf("x"), false).status()).isEqualTo(422);
        assertThat(call("GET", MINE, token, null).body().size()).isZero();
    }


    // ---------- Applying ----------

    @Test
    void anApplicationKeepsItsExactVersion() {
        long first = uploaded("one");
        long application = applied(first);
        upload(student, "newer.pdf", pdf("newer"), true);

        Reply mine = call("GET", "/students/me/applications/" + application, student, null);
        assertThat(mine.body().get("resume").get("version").asInt()).isEqualTo(1);
        assertThat(mine.body().get("resume").get("fileName").asString()).isEqualTo("one.pdf");
        assertThat(call("GET", MINE, student, null).body().get(1).get("applications").asInt()).isEqualTo(1);
        assertThat(download("/company/applications/" + application + "/resume", companyA).body()).isEqualTo(pdf("one"));

        // Not even after a withdrawal, because the company has seen it.
        assertThat(call("PATCH", "/students/me/applications/" + application + "/withdraw", student, null).status())
            .isEqualTo(200);
        Reply refused = call("DELETE", MINE + "/" + first, student, null);
        assertThat(refused.status()).isEqualTo(409);
        assertThat(refused.text("message")).contains("submitted");
        storedFiles.deleteDue();
        assertThat(files()).isEqualTo(2);
    }

    @Test
    void onlyOwnResumesCanBeSubmitted() {
        long mine = uploaded("one");
        String other = eligibleStudent("other");
        long job = publishedJob(companyA);

        for (Object id : List.of(mine, 999999)) {
            Reply reply = applyWith(other, job, id);
            assertThat(reply.status()).isEqualTo(400);
            assertThat(reply.body().get("errors").has("resumeId")).isTrue();
        }
        assertThat(call("POST", "/jobs/" + job + "/apply", student,
            Map.of("resumeId", mine, "resumeUrl", "https://example.com/cv.pdf")).status()).isEqualTo(400);
        assertThat(count("applications")).isZero();
    }

    @Test
    void linksStillWork() {
        long id = call("POST", "/jobs/" + publishedJob(companyA) + "/apply", student,
            Map.of("resumeUrl", "https://example.com/cv.pdf")).body().get("id").asLong();

        for (Reply reply : List.of(
                call("GET", "/company/applications/" + id, companyA, null),
                call("GET", "/tpo/applications/" + id, tpo, null))) {
            assertThat(reply.text("resumeUrl")).isEqualTo("https://example.com/cv.pdf");
            assertThat(reply.body().get("resumeFileName").isNull()).isTrue();
        }
        assertThat(download("/company/applications/" + id + "/resume", companyA).statusCode()).isEqualTo(404);
    }


    // ---------- Access ----------

    @Test
    void onlyTheRightPeopleCanReadAResume() {
        long resume = uploaded("for-other-company");
        long application = applied(resume);
        String other = eligibleStudent("other");
        String own = MINE + "/" + resume + "/file";
        String company = "/company/applications/" + application + "/resume";
        String office = "/tpo/applications/" + application + "/resume";

        for (Map.Entry<String, String> allowed : Map.of(own, student, company, companyA, office, tpo).entrySet()) {
            assertThat(download(allowed.getKey(), allowed.getValue()).body()).isEqualTo(pdf("for-other-company"));
        }
        // The student's own file name stays private.
        assertThat(download(company, companyA).headers().firstValue("Content-Disposition").orElseThrow())
            .contains("B200001-resume.pdf").doesNotContain("other-company");
        Reply applicant = call("GET", "/company/applications/" + application, companyA, null);
        assertThat(applicant.text("resumeFileName")).isEqualTo("B200001-resume.pdf");
        assertThat(applicant.raw()).doesNotContain("other-company", "resumes/");

        assertThat(download(company, companyB).statusCode()).isEqualTo(404);
        assertThat(download(own, other).statusCode()).isEqualTo(404);
        assertThat(call("PATCH", MINE + "/" + resume + "/default", other, null).status()).isEqualTo(404);
        assertThat(call("DELETE", MINE + "/" + resume, other, null).status()).isEqualTo(404);

        for (String token : List.of(companyA, tpo)) {
            assertThat(download(own, token).statusCode()).isEqualTo(403);
            assertThat(call("GET", MINE, token, null).status()).isEqualTo(403);
            assertThat(upload(token, "cv.pdf", pdf("x"), false).status()).isEqualTo(403);
        }
        assertThat(download(office, companyA).statusCode()).isEqualTo(403);
        assertThat(download(company, student).statusCode()).isEqualTo(403);
        assertThat(call("DELETE", office, tpo, null).status()).isEqualTo(403);
        for (String path : List.of(own, company, office)) {
            assertThat(download(path, null).statusCode()).isEqualTo(401);
        }
        assertThat(upload(null, "cv.pdf", pdf("x"), false).status()).isEqualTo(401);
    }


    // ---------- Audit ----------

    @Test
    void theAuditLogKnowsTheVersionButNotTheContent() {
        long first = uploaded("secret-name");
        long second = uploaded("two");
        applied(second);
        call("PATCH", MINE + "/" + second + "/default", student, null);
        call("PATCH", MINE + "/" + second + "/default", student, null);
        call("DELETE", MINE + "/" + first, student, null);

        assertThat(jdbc.queryForList("SELECT action FROM audit_logs WHERE resource_type = 'RESUME' ORDER BY id", String.class))
            .containsExactly("RESUME_UPLOADED", "RESUME_UPLOADED", "RESUME_MADE_DEFAULT", "RESUME_DELETED");
        assertThat(jdbc.queryForObject("SELECT new_state::text FROM audit_logs WHERE action = 'APPLICATION_SUBMITTED'",
            String.class)).contains("\"resumeVersion\": 2");
        assertThat(jdbc.queryForObject("SELECT string_agg(a::text, ' ') FROM audit_logs a", String.class))
            .contains("Test User (B200001), version 1")
            .doesNotContain("secret-name", "resumes/", "%PDF");
    }


    // ---------- Files and database in step ----------

    /** Like the real service, but with a storage that misbehaves. */
    private ResumeService serviceWith(FileStorage broken) {
        return new ResumeService(resumeRepository, studentRepository, applicationRepository, storedFiles, broken,
            auditService, transactionManager, clock);
    }

    private class Storage implements FileStorage {

        @Override
        public void store(String key, byte[] content) throws IOException {
            storage.store(key, content);
        }

        @Override
        public InputStream open(String key) throws IOException {
            return storage.open(key);
        }

        @Override
        public void delete(String key) throws IOException {
            storage.delete(key);
        }
    }

    private void uploadWith(FileStorage broken) {
        serviceWith(broken).upload(userId("student@example.com"),
            new MockMultipartFile("file", "cv.pdf", "application/pdf", pdf("x")), false);
    }

    @Test
    void aStorageFailureSavesNothing() {
        assertThatThrownBy(() -> uploadWith(new Storage() {
            @Override
            public void store(String key, byte[] content) throws IOException {
                throw new IOException("disk full");
            }
        })).isInstanceOfSatisfying(ResponseStatusException.class,
            e -> assertThat(e.getStatusCode().value()).isEqualTo(503));

        assertThat(count("resumes")).isZero();
        storedFiles.deleteDue();
        assertThat(count("pending_file_deletions")).isZero();
    }

    @Test
    void aDatabaseFailureAfterStoringRemovesTheFile() {
        // Saved by another request while this one was storing its file.
        assertThatThrownBy(() -> uploadWith(new Storage() {
            @Override
            public void store(String key, byte[] content) throws IOException {
                super.store(key, content);
                assertThat(upload(student, "same.pdf", pdf("x"), false).status()).isEqualTo(201);
            }
        })).isInstanceOf(ResponseStatusException.class);

        assertThat(files()).isEqualTo(2);
        storedFiles.deleteDue();
        assertThat(files()).isEqualTo(1);
        assertThat(count("resumes")).isEqualTo(1);
        assertThat(download(MINE + "/" + defaultId() + "/file", student).statusCode()).isEqualTo(200);
    }

    @Test
    void aCrashDuringAnUploadIsCleanedUpLater() throws IOException {
        // What is left if the application stops after storing the file.
        String[] key = new String[1];
        inTransaction(() -> key[0] = storedFiles.reserve("resumes", "pdf"));
        storage.store(key[0], pdf("x"));

        storedFiles.deleteDue();
        assertThat(files()).as("the upload could still be running").isEqualTo(1);

        // From the moment it is due, the upload cannot be saved, even before the file is gone.
        jdbc.update("UPDATE pending_file_deletions SET delete_after = '2020-01-01'");
        assertThatThrownBy(() -> inTransaction(() -> storedFiles.keep(key[0]))).hasMessageContaining("too long");
        storedFiles.deleteDue();
        assertThat(files()).isZero();
        // If it was only very slow, it now fails instead of pointing to a missing file.
        assertThatThrownBy(() -> inTransaction(() -> storedFiles.keep(key[0]))).hasMessageContaining("too long");
    }

    @Test
    void aFailedDeletionIsTriedAgainAndStopsNoOther() {
        uploaded("one");
        for (String name : List.of("two", "three")) {
            call("DELETE", MINE + "/" + uploaded(name), student, null);
        }
        int[] calls = {0};
        new StoredFiles(jdbc, new Storage() {
            @Override
            public void delete(String key) throws IOException {
                if (calls[0]++ == 0) {
                    throw new IOException("not now");
                }
                super.delete(key);
            }
        }, clock).deleteDue();

        assertThat(calls[0]).isEqualTo(2);
        assertThat(files()).isEqualTo(2);
        assertThat(count("pending_file_deletions")).isEqualTo(1);
        jdbc.update("UPDATE pending_file_deletions SET delete_after = '2020-01-01'");
        storedFiles.deleteDue();
        assertThat(files()).isEqualTo(1);
    }

    @Test
    void aMissingFileIsAClearError() throws IOException {
        long id = uploaded("one");
        FileSystemUtils.deleteRecursively(folder);
        HttpResponse<byte[]> reply = download(MINE + "/" + id + "/file", student);
        assertThat(reply.statusCode()).isEqualTo(404);
        assertThat(new String(reply.body())).contains("missing");
    }

    @Test
    void testsNeverRunTheBackgroundTask() {
        assertThat(context.getBeanNamesForType(FileCleanupWorker.class)).isEmpty();
    }


    // ---------- At the same moment ----------

    @Test
    void uploadsAtTheSameMomentGetDifferentVersionsAndOneDefault() throws Exception {
        List<Integer> statuses = race(6, i -> () -> upload(student, i + ".pdf", pdf("" + i), true).status());

        assertThat(statuses).containsOnly(201);
        assertThat(jdbc.queryForList("SELECT version FROM resumes ORDER BY version", Integer.class))
            .containsExactly(1, 2, 3, 4, 5, 6);
        assertThat(defaultId()).isPositive();
        assertThat(files()).isEqualTo(6);
    }

    @Test
    void theSameUploadTwiceIsSavedOnce() throws Exception {
        List<Integer> statuses = race(6, i -> () -> upload(student, "cv.pdf", pdf("x"), false).status());

        assertThat(statuses).containsOnlyOnce(201).containsOnly(201, 409);
        assertThat(count("resumes")).isEqualTo(1);
        storedFiles.deleteDue();
        assertThat(files()).isEqualTo(1);
        assertThat(count("pending_file_deletions")).isZero();
    }

    @Test
    void aResumeCannotBeDeletedWhileItIsSubmitted() {
        uploaded("one");
        long resume = uploaded("two");
        long job = publishedJob(companyA);
        long user = userId("student@example.com");

        Reply deletion = whileHolding(
            () -> applicationService.apply(user, job, new ApplicationRequest(resume, null)),
            () -> call("DELETE", MINE + "/" + resume, student, null));

        assertThat(deletion.status()).isEqualTo(409);
        assertThat(count("resumes")).isEqualTo(2);
    }
}
