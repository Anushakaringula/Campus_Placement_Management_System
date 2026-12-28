package com.iiitbasar.placement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Cancelling a round, correcting a published result, and selecting several applicants at once. */
class RoundChangesApiTest extends RoundTestSupport {

    private long first;
    private long second;
    private long application;

    @BeforeEach
    void planTwoRounds() {
        saveProfile("POST", 9.0, 2027);
        jobId = publishedJob(companyA);
        first = addRound("APTITUDE", "Aptitude", true);
        second = addRound("CODING", "Coding", true);
        application = shortlisted(student);
    }

    // ---------- Cancelling ----------

    @Test
    void aCancelledMandatoryRoundIsRepeatedAndCannotBeBypassed() {
        open(first);
        letStart(first);
        save(first, application, "PASSED");

        Reply reply = cancel(first, Map.of("reason", " Power cut in the lab "));

        assertThat(reply.status()).as(reply.raw()).isEqualTo(200);
        JsonNode all = reply.body().get("rounds");
        assertThat(all).hasSize(3);
        assertThat(all.get(0).get("status").asString()).isEqualTo("CANCELLED");
        assertThat(all.get(0).get("cancelReason").asString()).isEqualTo("Power cut in the lab");
        JsonNode again = all.get(1);
        assertThat(again.get("replacement").asBoolean()).isTrue();
        assertThat(again.get("name").asString()).isEqualTo("Aptitude");
        assertThat(again.get("mandatory").asBoolean()).isTrue();
        assertThat(again.get("status").asString()).isEqualTo("PLANNED");
        assertThat(again.get("scheduledAt").isNull()).isTrue();
        assertThat(all.get(2).get("sequenceNumber").asInt()).isEqualTo(3);

        // The unpublished pass counts for nothing, and the next round has to wait for the replacement.
        assertThat(applicationStatus(application)).isEqualTo("SHORTLISTED");
        assertThat(decide(application, "select").raw()).contains("Aptitude, Coding");
        assertThat(selectMany(application).status()).isEqualTo(409);
        assertThat(open(second).raw()).contains("Aptitude is mandatory and comes first");
        assertThat(timeline(student, application)).containsExactly("CANCELLED", "UPCOMING", "UPCOMING");

        long repeated = replacementOf(first);
        assertThat(open(repeated).raw()).contains("Add the date");
        // It can be rescheduled, but not removed or made optional.
        assertThat(call("DELETE", rounds() + "/" + repeated, companyA, null).status()).isEqualTo(409);
        assertThat(call("PUT", rounds() + "/" + repeated, companyA, round("APTITUDE", "Aptitude", false)).status()).isEqualTo(409);
        assertThat(call("PUT", rounds() + "/" + repeated, companyA, round("APTITUDE", "Aptitude", true)).status()).isEqualTo(200);
        finish(repeated, "PASSED", application);
        finish(second, "PASSED", application);
        assertThat(decide(application, "select").status()).isEqualTo(200);
    }

    @Test
    void cancellingTellsTheCandidatesAndIsAudited() {
        String gone = eligibleStudent("gone");
        long left = shortlisted(gone);
        open(first);
        withdraw(gone, left);

        cancel(first, Map.of("reason", "Power cut"));

        assertThat(notifications("ROUND_CANCELLED")).singleElement().asString()
            .contains("Aptitude", "Reason: Power cut", "held again");
        assertThat(number("SELECT resource_id FROM notifications WHERE type = 'ROUND_CANCELLED'")).isEqualTo((int) application);
        assertThat(jdbc.queryForObject("SELECT new_state::text FROM audit_logs WHERE action = 'ROUND_CANCELLED'", String.class))
            .contains("Power cut", "CANCELLED");
        assertThat(number("SELECT count(*) FROM audit_logs WHERE action = 'ROUND_ADDED' AND resource_id = ?", replacementOf(first)))
            .isEqualTo(1);
        JsonNode summary = call("GET", "/tpo/recruitment", tpo, null).body().get(0);
        assertThat(summary.get("rounds").asInt()).as("the cancelled one is not counted").isEqualTo(2);
    }

    @Test
    void onlyAnOpenRoundCanBeCancelledAndOnlyWithAReason() {
        assertThat(cancel(first, Map.of("reason", "Early")).status()).isEqualTo(409);
        open(first);
        assertThat(cancel(first, Map.of()).body().get("errors").has("reason")).isTrue();
        assertThat(cancel(first, Map.of("reason", "  ")).status()).isEqualTo(400);
        assertThat(cancel(first, Map.of("reason", "x".repeat(501))).status()).isEqualTo(400);
        Reply dropped = cancel(first, Map.of("reason", "Not needed", "replace", false));
        assertThat(dropped.status()).isEqualTo(400);
        assertThat(dropped.body().get("errors").has("replace")).isTrue();
        assertThat(number("SELECT count(*) FROM recruitment_rounds WHERE status = 'OPEN'")).isEqualTo(1);

        assertThat(cancel(first, Map.of("reason", "Power cut")).status()).isEqualTo(200);
        assertThat(cancel(first, Map.of("reason", "Again")).status()).isEqualTo(409);
        assertThat(publish(first).status()).isEqualTo(409);
        assertThat(save(first, application, "PASSED").status()).isEqualTo(409);
        assertThat(call("PUT", rounds() + "/" + first, companyA, round("APTITUDE", "Aptitude", true)).status()).isEqualTo(409);
    }

    @Test
    void aReplacementCanBeCancelledAgain() {
        for (long round = first, i = 0; i < 2; i++, round = replacementOf(round)) {
            if (i > 0) {
                call("PUT", rounds() + "/" + round, companyA, round("APTITUDE", "Aptitude", true));
            }
            assertThat(open(round).status()).isEqualTo(200);
            assertThat(cancel(round, Map.of("reason", "Power cut")).status()).isEqualTo(200);
        }
        assertThat(timeline(student, application)).containsExactly("CANCELLED", "CANCELLED", "UPCOMING", "UPCOMING");
        assertThat(decide(application, "select").raw()).contains("Aptitude, Coding");
    }

    @Test
    void anOptionalRoundCanBeCancelledWithOrWithoutReplacement() {
        jobId = publishedJob(companyA);
        long talk = addRound("CUSTOM", "Talk", false);
        long quiz = addRound("CUSTOM", "Quiz", false);
        long id = shortlisted(student);
        open(talk);
        assertThat(cancel(talk, Map.of("reason", "Speaker is ill")).body().get("rounds")).hasSize(2);
        assertThat(notifications("ROUND_CANCELLED").getLast()).contains("not be repeated");
        open(quiz);
        assertThat(cancel(quiz, Map.of("reason", "No room", "replace", true)).body().get("rounds")).hasSize(3);
        assertThat(decide(id, "select").status()).as("nothing mandatory is missing").isEqualTo(200);
    }

    @Test
    void cancellingAnInterviewRoundCallsOffItsInterviews() {
        jobId = publishedJob(companyA);
        long hr = addRound("HR_INTERVIEW", "HR", true);
        long id = shortlisted(student);
        open(hr);
        long interview = schedule(id);

        assertThat(cancel(hr, Map.of("reason", "Panel is ill")).status()).isEqualTo(200);

        assertThat(interviewStatus(interview)).isEqualTo("CANCELLED");
        assertThat(notifications("INTERVIEW_CANCELLED")).hasSize(1);
        assertThat(open(replacementOf(hr)).status()).isEqualTo(200);
        assertThat(schedule(id)).isNotEqualTo(interview);
    }

    // ---------- Correcting ----------

    @Test
    void correctingAFailureReopensTheApplication() {
        finish(first, "FAILED", application);
        assertThat(applicationStatus(application)).isEqualTo("REJECTED");
        Reply rejected = call("GET", "/company/applications/" + application, companyA, null);
        assertThat(rejected.text("rejectionReason")).isNotBlank();
        assertThat(rejected.text("rejectedByName")).isNotBlank();
        assertThat(rejected.text("rejectedAt")).isNotBlank();

        Reply reply = correct(first, application, "PASSED");

        assertThat(reply.status()).as(reply.raw()).isEqualTo(200);
        assertThat(applicationStatus(application)).isEqualTo("SHORTLISTED");
        assertThat(number("""
            SELECT count(*) FROM applications
            WHERE num_nonnulls(rejection_reason, rejected_by, rejected_at) > 0""")).isZero();
        JsonNode correction = reply.body().get(0).get("corrections").get(0);
        assertThat(correction.get("from").asString()).isEqualTo("FAILED");
        assertThat(correction.get("to").asString()).isEqualTo("PASSED");
        assertThat(correction.get("reason").asString()).isEqualTo(REASON);
        assertThat(timeline(student, application)).containsExactly("PASSED", "UPCOMING");
        // The student learns the result and its effect, but not the internal reason.
        assertThat(notifications("ROUND_RESULT_CORRECTED")).singleElement().asString()
            .contains("from not passed to passed", "open again").doesNotContain(REASON);
        assertThat(number("SELECT count(*) FROM audit_logs WHERE action = 'ROUND_RESULT_CORRECTED' AND new_state->>'reason' = ?", REASON))
            .isEqualTo(1);
        assertThat(number("SELECT count(*) FROM audit_logs WHERE action = 'APPLICATION_REOPENED'")).isEqualTo(1);

        finish(second, "PASSED", application);
        assertThat(decide(application, "select").status()).isEqualTo(200);
    }

    @Test
    void correctingAPassEndsTheApplicationAndCanBeTakenBack() {
        finish(first, "PASSED", application);
        assertThat(correct(first, application, "ABSENT").status()).isEqualTo(200);
        assertThat(applicationStatus(application)).isEqualTo("REJECTED");
        assertThat(notifications("ROUND_RESULT_CORRECTED").getLast()).contains("your application has ended");
        assertThat(notifications("APPLICATION_REJECTED")).as("one message is enough").isEmpty();

        // Between failed and absent only the result changes.
        assertThat(correct(first, application, "FAILED").status()).isEqualTo(200);
        assertThat(applicationStatus(application)).isEqualTo("REJECTED");

        Reply back = correct(first, application, "PASSED");
        assertThat(back.status()).isEqualTo(200);
        assertThat(back.body().get(0).get("corrections")).hasSize(3);
        assertThat(applicationStatus(application)).isEqualTo("SHORTLISTED");
    }

    @Test
    void aPassThatLaterDecisionsDependOnStays() {
        finish(first, "PASSED", application);
        open(second);
        Reply taking = correct(first, application, "FAILED");
        assertThat(taking.status()).isEqualTo(409);
        assertThat(taking.raw()).contains("already takes part in Coding", "cancel that round first");

        // The way out that the message names: nothing depends on the result any more.
        cancel(second, Map.of("reason", "Wrong list"));
        assertThat(correct(first, application, "FAILED").status()).isEqualTo(200);
        assertThat(correct(first, application, "PASSED").status()).isEqualTo(200);

        long repeated = replacementOf(second);
        call("PUT", rounds() + "/" + repeated, companyA, round("CODING", "Coding", true));
        finish(repeated, "PASSED", application);
        assertThat(correct(first, application, "FAILED").raw()).contains("published result in Coding");
        assertThat(correct(repeated, application, "FAILED").status()).as("the last round").isEqualTo(200);
        assertThat(correct(repeated, application, "PASSED").status()).isEqualTo(200);
        decide(application, "select");
        assertThat(correct(repeated, application, "FAILED").raw()).contains("already selected");
        assertThat(applicationStatus(application)).isEqualTo("SELECTED");
        assertThat(number("SELECT count(*) FROM result_corrections")).isEqualTo(4);
    }

    @Test
    void aReopenedApplicantJoinsTheOpenRoundUnlessItHasStarted() {
        long other = shortlisted(eligibleStudent("other"));
        open(first);
        letStart(first);
        save(first, List.of(item(application, "FAILED", 0, null), item(other, "PASSED", 0, null)));
        publish(first);
        open(second);
        letStart(second);

        Reply late = correct(first, application, "PASSED");
        assertThat(late.status()).isEqualTo(409);
        assertThat(late.raw()).contains("already taken place", "Cancel it first");
        assertThat(applicationStatus(application)).isEqualTo("REJECTED");

        jdbc.update("UPDATE recruitment_rounds SET scheduled_at = ? WHERE id = ?", TODAY.plusDays(3).atTime(10, 0), second);
        assertThat(correct(first, application, "PASSED").status()).isEqualTo(200);
        assertThat(candidates(second)).hasSize(2);
        assertThat(timeline(student, application)).containsExactly("PASSED", "SCHEDULED");
    }

    @Test
    void nobodyIsReopenedAfterMissingAMandatoryRound() {
        long other = shortlisted(eligibleStudent("other"));
        open(first);
        letStart(first);
        save(first, List.of(item(application, "FAILED", 0, null), item(other, "PASSED", 0, null)));
        publish(first);
        finish(second, "PASSED", other);
        Reply reply = correct(first, application, "PASSED");
        assertThat(reply.status()).isEqualTo(409);
        assertThat(reply.raw()).contains("Coding is mandatory and already finished");
        assertThat(applicationStatus(application)).isEqualTo("REJECTED");
    }

    @Test
    void aRejectionForAnotherReasonIsNotTakenBack() {
        finish(first, "PASSED", application);
        decide(application, "reject");
        assertThat(correct(first, application, "FAILED").status()).isEqualTo(200);
        assertThat(call("GET", "/company/applications/" + application, companyA, null).text("rejectionReason"))
            .as("the company's own reason stays").isEqualTo("Not a match");
        assertThat(correct(first, application, "PASSED").raw()).contains("ended for another reason");
        assertThat(applicationStatus(application)).isEqualTo("REJECTED");
    }

    @Test
    void invalidCorrectionsAreRefused() {
        open(first);
        assertThat(correct(first, application, "PASSED").raw()).contains("Only a published result");
        letStart(first);
        save(first, application, "PASSED");
        publish(first);
        String path = rounds() + "/" + first + "/results/" + application + "/correct";
        assertThat(call("PATCH", path, companyA, Map.of("status", "FAILED", "version", 1)).body().get("errors").has("reason")).isTrue();
        assertThat(correct(first, application, "PENDING").status()).isEqualTo(400);
        assertThat(correct(first, application, "PASSED").raw()).contains("already has this result");
        assertThat(correct(first, application, "FAILED", 0).raw()).contains("changed by someone else");
        assertThat(correct(first, 999_999, "FAILED", 0).status()).isEqualTo(404);
        withdraw(student, application);
        assertThat(correct(first, application, "FAILED").raw()).contains("withdrawn");
        assertThat(number("SELECT count(*) FROM result_corrections")).isZero();
    }

    @Test
    void aCorrectedInterviewResultMustFitTheInterviews() {
        jobId = publishedJob(companyA);
        long hr = addRound("HR_INTERVIEW", "HR", true);
        long id = shortlisted(student);
        open(hr);
        long interview = schedule(id);
        startNow(interview);
        call("PATCH", "/company/interviews/" + interview + "/complete", companyA, Map.of());
        save(hr, id, "FAILED");
        publish(hr);
        assertThat(correct(hr, id, "ABSENT").raw()).contains("cannot be absent");
        assertThat(correct(hr, id, "PASSED").status()).isEqualTo(200);
    }

    @Test
    void anOptionalResultCanBeCorrectedEvenAfterSelection() {
        jobId = publishedJob(companyA);
        long talk = addRound("GROUP_DISCUSSION", "Discussion", false);
        long id = shortlisted(student);
        finish(talk, "FAILED", id);
        decide(id, "select");
        assertThat(correct(talk, id, "PASSED").status()).isEqualTo(200);
        assertThat(applicationStatus(id)).isEqualTo("SELECTED");
        assertThat(notifications("ROUND_RESULT_CORRECTED").getLast()).contains("does not change your application");
    }

    // ---------- Selecting several ----------

    @Test
    void manyQualifiedApplicantsAreSelectedAtOnceOrNotAtAll() {
        long two = shortlisted(eligibleStudent("two"));
        finish(first, "PASSED", application, two);
        open(second);
        letStart(second);
        save(second, List.of(item(application, "PASSED", 0, null), item(two, "PASSED", 0, null)));
        Reply early = selectMany(application, two);
        assertThat(early.status()).as("not published yet").isEqualTo(409);
        assertThat(early.raw()).contains("Nobody was selected", "TWO", "has not passed every mandatory round");
        assertThat(ready(application)).isFalse();
        publish(second);
        assertThat(ready(application)).isTrue();

        long three = apply(eligibleStudent("three"));
        assertThat(selectMany(application, two, three).raw()).contains("Nobody was selected", "THREE");
        assertThat(selectMany(application, 999_999).status()).isEqualTo(404);
        assertThat(selectMany().status()).isEqualTo(400);
        assertThat(applicationStatus(application)).isEqualTo("SHORTLISTED");

        Reply reply = selectMany(application, two);
        assertThat(reply.status()).as(reply.raw()).isEqualTo(200);
        assertThat(reply.body()).hasSize(3);
        assertThat(List.of(applicationStatus(application), applicationStatus(two), applicationStatus(three)))
            .containsExactly("SELECTED", "SELECTED", "APPLIED");
        assertThat(notifications("APPLICATION_SELECTED")).hasSize(2);
        assertThat(number("SELECT count(*) FROM audit_logs WHERE action = 'APPLICATION_SELECTED'")).isEqualTo(2);
        assertThat(selectMany(application).status()).isEqualTo(409);
        assertThat(ready(application)).isFalse();
    }

    @Test
    void aJobWithoutRoundsNeedsOnlyTheShortlist() {
        jobId = publishedJob(companyA);
        long id = apply(student);
        assertThat(ready(id)).isFalse();
        assertThat(selectMany(id).status()).isEqualTo(409);
        decide(id, "shortlist");
        assertThat(ready(id)).isTrue();
        assertThat(selectMany(id).status()).isEqualTo(200);
    }

    @Test
    void anApplicationOfAnotherJobIsNotSelected() {
        finish(first, "PASSED", application);
        finish(second, "PASSED", application);
        jobId = publishedJob(companyA);
        assertThat(selectMany(application).status()).isEqualTo(404);
        assertThat(applicationStatus(application)).isEqualTo("SHORTLISTED");
    }

    // ---------- Access ----------

    @Test
    void onlyTheOwningCompanyMakesTheseChanges() {
        String round = rounds() + "/" + first;
        Map<String, Object> requests = Map.of(
            round + "/cancel", Map.of("reason", "Mine"),
            round + "/results/" + application + "/correct", Map.of("status", "FAILED", "reason", "Mine", "version", 0),
            "/company/jobs/" + jobId + "/applications/select", Map.of("applicationIds", List.of(application)));
        requests.forEach((url, body) -> {
            assertThat(call("PATCH", url, companyB, body).status()).as("other company " + url).isEqualTo(404);
            assertThat(call("PATCH", url, student, body).status()).as("student " + url).isEqualTo(403);
            assertThat(call("PATCH", url, tpo, body).status()).as("tpo " + url).isEqualTo(403);
            assertThat(call("PATCH", url, null, body).status()).as("nobody " + url).isEqualTo(401);
        });
        // An own job does not open the door to somebody else's round.
        long otherJob = publishedJob(companyB);
        assertThat(call("PATCH", "/company/jobs/" + otherJob + "/rounds/" + first + "/cancel", companyB,
            Map.of("reason", "Mine")).status()).isEqualTo(404);
    }

    private boolean ready(long id) {
        for (JsonNode applicant : call("GET", "/company/jobs/" + jobId + "/applications", companyA, null).body()) {
            if (applicant.get("id").asLong() == id) {
                return applicant.get("readyToSelect").asBoolean();
            }
        }
        throw new AssertionError("no applicant " + id);
    }

    private long schedule(long id) {
        Reply reply = call("POST", "/company/applications/" + id + "/interviews", companyA, offline("HR"));
        assertThat(reply.status()).as(reply.raw()).isEqualTo(201);
        return reply.body().get("id").asLong();
    }

    private String interviewStatus(long id) {
        return jdbc.queryForObject("SELECT status FROM interviews WHERE id = ?", String.class, id);
    }
}
