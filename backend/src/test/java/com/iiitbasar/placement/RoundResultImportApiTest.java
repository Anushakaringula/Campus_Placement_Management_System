package com.iiitbasar.placement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RoundResultImportApiTest extends RoundTestSupport {

    private static final String HEAD = "roll_number,student_name,attendance,result,feedback\n";

    private long round;
    private long interviews;
    private long first;
    private long second;
    private String other;
    private String rollOne;
    private String rollTwo;

    @BeforeEach
    void openARoundWithTwoCandidates() {
        saveProfile("POST", 9.0, 2027);
        jobId = publishedJob(companyA);
        other = eligibleStudent("other");
        first = shortlisted(student);
        second = shortlisted(other);
        round = addRound("APTITUDE", "Aptitude", true);
        interviews = addRound("TECHNICAL_INTERVIEW", "Tech", false);
        assertThat(open(round).status()).isEqualTo(200);
        rollOne = roll(first);
        rollTwo = roll(second);
    }

    private String roll(long application) {
        return jdbc.queryForObject(
            "SELECT s.roll_number FROM applications a JOIN students s ON s.id = a.student_id WHERE a.id = ?",
            String.class, application);
    }

    private String path(String end) {
        return rounds() + "/" + round + "/results-import" + end;
    }

    private Reply send(String end, String token, String rows, Map<String, String> fields) {
        return uploadTo(path(end), token, "results.csv", (HEAD + rows).getBytes(StandardCharsets.UTF_8), fields);
    }

    private JsonNode preview(String rows) {
        Reply reply = send("/preview", companyA, rows, Map.of());
        assertThat(reply.status()).as(reply.raw()).isEqualTo(200);
        return reply.body();
    }

    private Reply confirm(String rows, JsonNode preview) {
        return send("", companyA, rows, Map.of("fingerprint", preview.get("fingerprint").asString()));
    }

    private String status(long application) {
        return candidate(round, application).get("status").asString();
    }

    @Test
    void theFilledTemplateIsSavedAndStaysUnpublished() {
        String template = new String(download(path("/template"), companyA).body(), StandardCharsets.UTF_8);
        assertThat(template.trim().lines()).hasSize(3);
        assertThat(template).contains(rollOne, rollTwo);

        // Before the round has started, the same rule as on the page.
        assertThat(send("/preview", companyA, rollOne + ",,PRESENT,,", Map.of()).status()).isEqualTo(409);
        letStart(round);

        String rows = rollOne + ",,present,Passed,\"Good, clear\"\n" + rollTwo.toLowerCase() + ",,ABSENT,,\n";
        JsonNode preview = preview(rows);
        assertThat(preview.get("valid").asInt()).isEqualTo(2);
        assertThat(status(first)).isEqualTo("PENDING");

        Reply saved = confirm(rows, preview);
        assertThat(saved.status()).as(saved.raw()).isEqualTo(200);
        assertThat(status(first)).isEqualTo("PASSED");
        assertThat(candidate(round, first).get("feedback").asString()).isEqualTo("Good, clear");
        assertThat(status(second)).isEqualTo("ABSENT");
        assertThat(notifications("ROUND_RESULT_PUBLISHED")).isEmpty();
        assertThat(call("GET", "/students/me/applications/" + first + "/rounds", student, null).raw())
            .doesNotContain("PASSED", "Good, clear");
        assertThat(applicationStatus(second)).isEqualTo("SHORTLISTED");
        assertThat(number("SELECT count(*) FROM audit_logs WHERE action = 'ROUND_RESULTS_SAVED'")).isEqualTo(1);

        // Downloading and uploading it again changes nothing.
        String again = new String(download(path("/template"), companyA).body(), StandardCharsets.UTF_8)
            .lines().skip(1).reduce("", (all, line) -> all + line + "\n");
        assertThat(preview(again).get("unchanged").asInt()).isEqualTo(2);

        assertThat(publish(round).status()).isEqualTo(200);
        assertThat(applicationStatus(second)).isEqualTo("REJECTED");
        assertThat(send("/preview", companyA, rows, Map.of()).status()).isEqualTo(409);
        assertThat(download(path("/template"), companyA).statusCode()).isEqualTo(409);
    }

    @Test
    void emptyCellsKeepWhatIsSaved() {
        letStart(round);
        String rows = rollOne + ",,PRESENT,PASSED,Strong\n";
        assertThat(confirm(rows, preview(rows)).status()).isEqualTo(200);

        String change = rollOne + ",,PRESENT,FAILED,\n" + rollTwo + ",,,,\n";
        JsonNode preview = preview(change);
        assertThat(preview.get("rows").get(0).get("note").asString()).isEqualTo("Replaces PASSED");
        assertThat(preview.get("unchanged").asInt()).isEqualTo(1);
        assertThat(confirm(change, preview).status()).isEqualTo(200);
        assertThat(status(first)).isEqualTo("FAILED");
        assertThat(candidate(round, first).get("feedback").asString()).isEqualTo("Strong");
        assertThat(status(second)).isEqualTo("PENDING");
    }

    @Test
    void oneWrongRowStopsTheWholeFile() {
        letStart(round);
        String good = rollOne + ",,PRESENT,PASSED,\n";
        for (String[] wrong : new String[][] {
                {"NOBODY,,PRESENT,,", "does not take part"},
                {",,PRESENT,,", "Roll number is required"},
                {rollTwo + ",,ABSENT,PASSED,", "absent candidate cannot"},
                {rollTwo + ",,,PASSED,", "Add the attendance"},
                {rollTwo + ",,yes,,", "Use PRESENT or ABSENT"},
                {rollTwo + ",,PRESENT,maybe,", "Use PASSED or FAILED"},
                {rollTwo + ",Someone Else,PRESENT,,", "Is the row shifted"},
                {rollTwo + ",,PRESENT,," + "x".repeat(2001), "2,000 characters"},
                {rollOne + ",,ABSENT,,", "also in row"}}) {
            JsonNode preview = preview(good + wrong[0] + "\n");
            assertThat(preview.get("rows").get(1).get("problems").toString()).as(wrong[0]).contains(wrong[1]);
            assertThat(confirm(good + wrong[0] + "\n", preview).status()).isEqualTo(409);
        }
        assertThat(status(first)).isEqualTo("PENDING");

        Reply report = send("/problems", companyA, good + "NOBODY,,PRESENT,,\n", Map.of());
        assertThat(report.raw()).contains("NOBODY", "does not take part").doesNotContain(rollOne);

        // Somebody who left the process.
        assertThat(withdraw(other, second).status()).isEqualTo(200);
        assertThat(preview(rollTwo + ",,PRESENT,,\n").get("rows").get(0).get("problems").toString())
            .contains("no longer in the process");
    }

    @Test
    void aChangeAfterThePreviewIsNoticed() {
        letStart(round);
        String rows = rollOne + ",,PRESENT,PASSED,\n";
        JsonNode preview = preview(rows);
        assertThat(save(round, first, "PRESENT").status()).isEqualTo(200);
        assertThat(confirm(rows, preview).status()).isEqualTo(409);
        assertThat(status(first)).isEqualTo("PRESENT");

        // Without an effect on the outcome or note, the version alone shows the change.
        JsonNode next = preview(rows);
        jdbc.update("UPDATE round_results SET version = version + 1 WHERE application_id = ?", first);
        assertThat(confirm(rows, next).status()).isEqualTo(409);
    }

    @Test
    void aSecondConfirmationWaitsAndIsRefused() {
        letStart(round);
        String rows = rollOne + ",,PRESENT,PASSED,\n";
        JsonNode preview = preview(rows);
        Reply late = whileHolding(
            () -> {
                jdbc.queryForList("SELECT id FROM jobs WHERE id = ? FOR UPDATE", jobId);
                jdbc.update("UPDATE recruitment_rounds SET status = 'PUBLISHED', published_at = now() WHERE id = ?", round);
            },
            () -> confirm(rows, preview));
        assertThat(late.status()).isEqualTo(409);
    }

    @Test
    void interviewRoundsFollowTheInterviews() {
        letStart(round);
        String all = rollOne + ",,PRESENT,PASSED,\n" + rollTwo + ",,PRESENT,PASSED,\n";
        assertThat(confirm(all, preview(all)).status()).isEqualTo(200);
        assertThat(publish(round).status()).isEqualTo(200);
        assertThat(open(interviews).status()).isEqualTo(200);
        round = interviews;
        assertThat(preview(rollOne + ",,PRESENT,PASSED,\n").get("rows").get(0).get("problems").toString())
            .contains("has no completed interview");
    }

    @Test
    void onlyTheOwnerReachesTheRound() {
        letStart(round);
        String rows = rollOne + ",,PRESENT,PASSED,\n";
        for (String end : List.of("", "/preview", "/problems")) {
            assertThat(send(end, companyB, rows, Map.of("fingerprint", "x")).status()).isEqualTo(404);
            for (String token : List.of(student, tpo)) {
                assertThat(send(end, token, rows, Map.of("fingerprint", "x")).status()).isEqualTo(403);
            }
        }
        assertThat(download(path("/template"), companyB).statusCode()).isEqualTo(404);
        assertThat(download(path("/template"), tpo).statusCode()).isEqualTo(403);
    }
}
