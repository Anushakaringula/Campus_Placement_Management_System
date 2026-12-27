package com.iiitbasar.placement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RoundApiTest extends RoundTestSupport {

    private static final String SECRET = "Weak in SQL, keep as backup";

    @BeforeEach
    void publishAJob() {
        saveProfile("POST", 9.0, 2027);
        jobId = publishedJob(companyA);
    }

    // ---------- Planning ----------

    @Test
    void companyPlansRoundsInOrder() {
        addRound("APTITUDE", "  Aptitude   test ", true);
        Reply reply = call("POST", rounds(), companyA, Map.of("type", "HR_INTERVIEW", "name", "HR", "mandatory", false));

        assertThat(reply.status()).isEqualTo(201);
        assertThat(reply.body().get("lockedReason").isNull()).isTrue();
        JsonNode first = reply.body().get("rounds").get(0);
        assertThat(first.get("name").asString()).isEqualTo("Aptitude test");
        assertThat(first.get("sequenceNumber").asInt()).isEqualTo(1);
        assertThat(first.get("status").asString()).isEqualTo("PLANNED");
        assertThat(first.get("instructions").asString()).isEqualTo("Bring your ID card");
        assertThat(first.get("eligible").asInt()).isZero();
        JsonNode second = reply.body().get("rounds").get(1);
        assertThat(second.get("sequenceNumber").asInt()).isEqualTo(2);
        assertThat(second.get("scheduledAt").isNull()).isTrue();
        assertThat(second.get("openProblem").asString()).contains("Aptitude test is mandatory");
        assertThat(call("GET", rounds(), companyA, null).body().get("rounds")).hasSize(2);
    }

    @Test
    void roundsCanBeEditedMovedAndDeletedBeforeRecruitmentStarts() {
        long a = addRound("APTITUDE", "A", true);
        long b = addRound("CODING", "B", true);
        long c = addRound("CUSTOM", "C", false);

        Reply moved = call("PATCH", rounds() + "/order", companyA, Map.of("roundIds", List.of(c, a, b)));
        assertThat(moved.status()).as(moved.raw()).isEqualTo(200);
        assertThat(names()).containsExactly("C", "A", "B");

        assertThat(call("PUT", rounds() + "/" + a, companyA, round("TECHNICAL_MCQ", "MCQ", false)).status()).isEqualTo(200);
        assertThat(call("DELETE", rounds() + "/" + c, companyA, null).status()).isEqualTo(200);
        assertThat(names()).containsExactly("MCQ", "B");
        assertThat(jdbc.queryForList("SELECT sequence_number FROM recruitment_rounds ORDER BY 1", Integer.class))
            .containsExactly(1, 2);

        // A list that is not exactly the current one is refused.
        for (List<Long> wrong : List.of(List.of(a), List.of(a, a), List.of(a, c), List.<Long>of())) {
            assertThat(call("PATCH", rounds() + "/order", companyA, Map.of("roundIds", wrong)).status()).isEqualTo(409);
        }
        assertThat(jdbc.queryForList("SELECT action FROM audit_logs WHERE action LIKE '%ROUND%' ORDER BY id", String.class))
            .containsExactly("ROUND_ADDED", "ROUND_ADDED", "ROUND_ADDED", "JOB_ROUNDS_REORDERED", "ROUND_UPDATED", "ROUND_DELETED");
    }

    @Test
    void invalidRoundsAreRefused() {
        addRound("APTITUDE", "Aptitude", true);
        Reply empty = call("POST", rounds(), companyA, Map.of());
        assertThat(empty.status()).isEqualTo(400);
        assertThat(empty.body().get("errors").propertyNames()).contains("type", "name", "mandatory");

        Map<String, Map<String, Object>> cases = Map.of(
            "name", Map.of("name", " aptitude "),
            "scheduledAt", Map.of("scheduledAt", "2020-01-01T10:00"),
            "venue", Map.of("venue", " "),
            "meetingLink", Map.of("mode", "ONLINE", "venue", ""));
        cases.forEach((field, change) -> {
            Map<String, Object> request = round("CODING", "Coding", true);
            request.putAll(change);
            Reply reply = call("POST", rounds(), companyA, request);
            assertThat(reply.status()).as(field).isEqualTo(400);
            assertThat(reply.body().get("errors").has(field)).as(reply.raw()).isTrue();
        });
        Map<String, Object> badLink = round("CODING", "Coding", true);
        badLink.put("mode", "ONLINE");
        badLink.remove("venue");
        badLink.put("meetingLink", "javascript:alert(1)");
        assertThat(call("POST", rounds(), companyA, badLink).status()).isEqualTo(400);
        assertThat(call("POST", rounds(), companyA, round("QUIZ", "Quiz", true)).status()).isEqualTo(400);
        assertThat(names()).containsExactly("Aptitude");
    }

    @Test
    void aJobHasAtMostFifteenRounds() {
        for (int i = 1; i <= 15; i++) {
            addRound("CUSTOM", "Round " + i, false);
        }
        assertThat(call("POST", rounds(), companyA, round("CUSTOM", "One more", false)).status()).isEqualTo(409);
    }

    @Test
    void afterTheStartOnlyTheScheduleCanChange() {
        long first = addRound("APTITUDE", "Aptitude", true);
        long second = addRound("CODING", "Coding", true);
        shortlisted(student);
        assertThat(open(first).status()).isEqualTo(200);

        assertThat(call("GET", rounds(), companyA, null).text("lockedReason")).contains("Recruitment has started");
        assertThat(call("POST", rounds(), companyA, round("CUSTOM", "Late", true)).status()).isEqualTo(409);
        assertThat(call("DELETE", rounds() + "/" + second, companyA, null).status()).isEqualTo(409);
        assertThat(call("PATCH", rounds() + "/order", companyA, Map.of("roundIds", List.of(second, first))).status()).isEqualTo(409);
        assertThat(call("PUT", rounds() + "/" + second, companyA, round("CODING", "Coding", false)).status()).isEqualTo(409);
        assertThat(call("PUT", rounds() + "/" + second, companyA, round("CUSTOM", "Coding", true)).status()).isEqualTo(409);
        assertThat(call("PUT", rounds() + "/" + second, companyA, round("CODING", "Renamed", true)).status()).isEqualTo(409);

        Map<String, Object> newVenue = round("APTITUDE", "Aptitude", true);
        newVenue.put("venue", "Lab 9");
        assertThat(call("PUT", rounds() + "/" + first, companyA, newVenue).status()).isEqualTo(200);
        // The same request again changes nothing, so nobody is told twice.
        assertThat(call("PUT", rounds() + "/" + first, companyA, newVenue).status()).isEqualTo(200);
        assertThat(notifications("ROUND_CHANGED")).singleElement().asString().contains("new details", "Lab 9");

        Map<String, Object> noDate = round("APTITUDE", "Aptitude", true);
        noDate.remove("scheduledAt");
        assertThat(call("PUT", rounds() + "/" + first, companyA, noDate).status()).isEqualTo(409);
        assertThat(names()).containsExactly("Aptitude", "Coding");
    }

    @Test
    void theDateIsFixedOnceAttendanceIsRecorded() {
        long id = addRound("APTITUDE", "Aptitude", true);
        long application = shortlisted(student);
        open(id);
        letStart(id);
        assertThat(save(id, application, "PRESENT").status()).isEqualTo(200);
        assertThat(call("PUT", rounds() + "/" + id, companyA, round("APTITUDE", "Aptitude", true)).status()).isEqualTo(409);
    }

    @Test
    void aNewDateOfAPlannedRoundIsAnnouncedToShortlistedStudentsOnly() {
        long id = addRound("APTITUDE", "Aptitude", true);
        shortlisted(student);
        apply(eligibleStudent("waiting"));
        Map<String, Object> later = round("APTITUDE", "Aptitude", true);
        later.put("scheduledAt", TODAY.plusDays(4) + "T10:00");
        assertThat(call("PUT", rounds() + "/" + id, companyA, later).status()).isEqualTo(200);
        assertThat(notifications("ROUND_CHANGED")).singleElement().asString().contains("no longer on");
    }

    @Test
    void aJobThatWorksWithoutRoundsKeepsWorkingThatWay() {
        long application = shortlisted(student);
        Reply interview = call("POST", "/company/applications/" + application + "/interviews", companyA, offline("HR"));
        assertThat(interview.status()).isEqualTo(201);
        assertThat(number("SELECT count(*) FROM interviews WHERE round_id IS NULL")).isEqualTo(1);

        assertThat(call("POST", rounds(), companyA, round("CODING", "Coding", true)).raw()).contains("continues without rounds");
        assertThat(timeline(student, application)).isEmpty();
        assertThat(decide(application, "select").status()).isEqualTo(200);
        assertThat(call("POST", rounds(), companyA, round("CODING", "Coding", true)).raw()).contains("selected applicant");
    }

    // ---------- Running a round ----------

    @Test
    void openingInvitesShortlistedApplicantsOnly() {
        long id = addRound("APTITUDE", "Aptitude", true);
        apply(eligibleStudent("applied"));
        assertThat(open(id).status()).isEqualTo(409); // nobody is shortlisted
        long application = shortlisted(student);

        Reply reply = open(id);

        assertThat(reply.status()).as(reply.raw()).isEqualTo(200);
        assertThat(reply.body().get("rounds").get(0).get("counts").get("candidates").asInt()).isEqualTo(1);
        assertThat(candidates(id)).hasSize(1);
        assertThat(candidate(id, application).get("status").asString()).isEqualTo("PENDING");
        assertThat(notifications("ROUND_OPENED")).singleElement().asString().contains("Aptitude", "Venue: Lab 1");
        assertThat(number("SELECT resource_id FROM notifications WHERE type = 'ROUND_OPENED'")).isEqualTo((int) application);
        assertThat(open(id).status()).isEqualTo(409);
    }

    @Test
    void aRoundNeedsAFutureDateToOpen() {
        Map<String, Object> request = round("CODING", "Coding", true);
        List.of("scheduledAt", "mode", "venue").forEach(request::remove);
        long id = call("POST", rounds(), companyA, request).body().get("rounds").get(0).get("id").asLong();
        shortlisted(student);
        assertThat(open(id).raw()).contains("Add the date");
        assertThat(call("PUT", rounds() + "/" + id, companyA, round("CODING", "Coding", true)).status()).isEqualTo(200);
        letStart(id);
        assertThat(open(id).raw()).contains("date has passed");
    }

    @Test
    void roundsRunInOrderAndOnlyOptionalOnesAreSkipped() {
        long first = addRound("APTITUDE", "Aptitude", true);
        long optional = addRound("GROUP_DISCUSSION", "Discussion", false);
        long last = addRound("CODING", "Coding", true);
        long application = shortlisted(student);

        assertThat(open(last).raw()).contains("Aptitude is mandatory");
        assertThat(open(optional).status()).isEqualTo(409);
        assertThat(open(first).status()).isEqualTo(200);
        assertThat(open(last).raw()).contains("Publish the results of Aptitude first");
        letStart(first);
        save(first, application, "PASSED");
        assertThat(publish(first).status()).isEqualTo(200);

        assertThat(open(last).status()).isEqualTo(200);
        assertThat(open(optional).status()).isEqualTo(409);
        assertThat(timeline(student, application)).containsExactly("PASSED", "NOT_HELD", "SCHEDULED");
    }

    @Test
    void resultsNeedAnOpenRoundThatHasStarted() {
        long id = addRound("APTITUDE", "Aptitude", true);
        long application = shortlisted(student);
        assertThat(save(id, List.of(item(application, "PASSED", 0, null))).status()).isEqualTo(409);
        open(id);
        assertThat(save(id, application, "PASSED").raw()).contains("can be recorded from");
        letStart(id);
        assertThat(save(id, application, "PASSED").status()).isEqualTo(200);
        // A mistake can be corrected before publishing, in any direction.
        for (String status : List.of("ABSENT", "PENDING", "PRESENT", "PASSED")) {
            assertThat(save(id, application, status).status()).isEqualTo(200);
        }
        assertThat(publish(id).status()).isEqualTo(200);
        assertThat(save(id, application, "FAILED").raw()).contains("Correct one result at a time");
        assertThat(publish(id).status()).isEqualTo(409);
    }

    @Test
    void bulkResultsAreAllOrNothing() {
        long id = addRound("APTITUDE", "Aptitude", true);
        String gone = eligibleStudent("gone");
        long a = shortlisted(student);
        long b = shortlisted(gone);
        long c = shortlisted(eligibleStudent("third"));
        open(id);
        letStart(id);
        withdraw(gone, b);

        Reply refused = save(id, List.of(item(a, "PASSED", 0, null), item(b, "FAILED", 0, null), item(c, "ABSENT", 0, null)));
        assertThat(refused.status()).isEqualTo(409);
        assertThat(refused.raw()).contains("Nothing was saved", "GONE", "no longer in the process");
        assertThat(number("SELECT count(*) FROM round_results WHERE status = 'PENDING'")).isEqualTo(3);

        assertThat(save(id, List.of(item(a, "PASSED", 0, null), item(a, "FAILED", 0, null))).status()).isEqualTo(400);
        assertThat(save(id, List.of()).status()).isEqualTo(400);
        assertThat(save(id, List.of(item(999_999, "PASSED", 0, null))).status()).isEqualTo(409);
        assertThat(save(id, List.of(item(a, "BRILLIANT", 0, null))).status()).isEqualTo(400);

        Reply saved = save(id, List.of(item(a, "PASSED", 0, SECRET), item(c, "ABSENT", 0, null)));
        assertThat(saved.status()).as(saved.raw()).isEqualTo(200);
        assertThat(candidate(id, a).get("version").asInt()).isEqualTo(1);
        assertThat(candidate(id, a).get("feedback").asString()).isEqualTo(SECRET);
    }

    @Test
    void anOldPageCannotOverwriteANewerResult() {
        long id = addRound("APTITUDE", "Aptitude", true);
        long application = shortlisted(student);
        open(id);
        letStart(id);
        assertThat(save(id, List.of(item(application, "PASSED", 0, null))).status()).isEqualTo(200);
        Reply old = save(id, List.of(item(application, "FAILED", 0, null)));
        assertThat(old.status()).isEqualTo(409);
        assertThat(old.raw()).contains("changed by someone else");
        assertThat(candidate(id, application).get("status").asString()).isEqualTo("PASSED");
    }

    @Test
    void publishingNeedsEveryResultAndIgnoresWhoLeft() {
        long id = addRound("APTITUDE", "Aptitude", true);
        String gone = eligibleStudent("gone");
        long a = shortlisted(student);
        long b = shortlisted(gone);
        open(id);
        letStart(id);
        save(id, a, "PASSED");
        assertThat(publish(id).raw()).contains("One candidate has no result yet");
        save(id, b, "PRESENT");
        assertThat(publish(id).status()).isEqualTo(409);

        withdraw(gone, b);
        Reply published = publish(id);
        assertThat(published.status()).isEqualTo(200);
        assertThat(published.body().get("rounds").get(0).get("counts").get("left").asInt()).isEqualTo(1);
        assertThat(applicationStatus(b)).isEqualTo("WITHDRAWN");
        assertThat(timeline(gone, b)).containsExactly("NOT_TAKEN");
        assertThat(notifications("ROUND_RESULT_PUBLISHED")).hasSize(1);
    }

    @Test
    void failingOrMissingAMandatoryRoundEndsTheApplication() {
        long id = addRound("APTITUDE", "Aptitude", true);
        addRound("CODING", "Coding", true);
        String failed = eligibleStudent("failed");
        String absent = eligibleStudent("absent");
        long a = shortlisted(student);
        long b = shortlisted(failed);
        long c = shortlisted(absent);
        open(id);
        letStart(id);
        save(id, List.of(item(a, "PASSED", 0, null), item(b, "FAILED", 0, SECRET), item(c, "ABSENT", 0, null)));
        assertThat(applicationStatus(b)).as("nothing happens before publishing").isEqualTo("SHORTLISTED");

        assertThat(publish(id).status()).isEqualTo(200);

        assertThat(List.of(applicationStatus(a), applicationStatus(b), applicationStatus(c)))
            .containsExactly("SHORTLISTED", "REJECTED", "REJECTED");
        assertThat(timeline(student, a)).containsExactly("PASSED", "UPCOMING");
        assertThat(timeline(failed, b)).containsExactly("FAILED", "NOT_TAKEN");
        assertThat(timeline(absent, c)).containsExactly("ABSENT", "NOT_TAKEN");
        // One message each, and none of them has the feedback.
        assertThat(notifications("ROUND_RESULT_PUBLISHED")).hasSize(3)
            .anyMatch(text -> text.contains("You passed") && text.contains("next round is Coding"))
            .anyMatch(text -> text.contains("did not pass") && text.contains("application has ended"))
            .anyMatch(text -> text.contains("marked absent"))
            .noneMatch(text -> text.contains(SECRET));
        assertThat(notifications("APPLICATION_REJECTED")).isEmpty();
        assertThat(number("SELECT count(*) FROM audit_logs WHERE action = 'APPLICATION_REJECTED' AND new_state->>'reason' LIKE '%Aptitude%'"))
            .isEqualTo(2);
    }

    @Test
    void anOptionalRoundNeverEndsAnApplication() {
        long optional = addRound("GROUP_DISCUSSION", "Discussion", false);
        long last = addRound("CODING", "Coding", true);
        long application = shortlisted(student);
        finish(optional, "FAILED", application);
        assertThat(applicationStatus(application)).isEqualTo("SHORTLISTED");
        assertThat(notifications("ROUND_RESULT_PUBLISHED")).singleElement().asString().contains("optional", "Coding");
        finish(last, "PASSED", application);
        assertThat(decide(application, "select").status()).isEqualTo(200);
        assertThat(timeline(student, application)).containsExactly("FAILED", "PASSED");
    }

    // ---------- Applications ----------

    @Test
    void selectionNeedsAPublishedPassInEveryMandatoryRound() {
        long first = addRound("APTITUDE", "Aptitude", true);
        long second = addRound("CODING", "Coding", true);
        addRound("CUSTOM", "Lunch talk", false);
        long application = shortlisted(student);
        assertThat(decide(application, "select").raw()).contains("Aptitude, Coding").doesNotContain("Lunch");

        finish(first, "PASSED", application);
        assertThat(open(second).status()).isEqualTo(200);
        letStart(second);
        save(second, application, "PASSED");
        Reply unpublished = decide(application, "select");
        assertThat(unpublished.status()).isEqualTo(409);
        assertThat(unpublished.raw()).contains("Coding");

        assertThat(publish(second).status()).isEqualTo(200);
        assertThat(decide(application, "select").status()).isEqualTo(200);
        assertThat(timeline(student, application)).containsExactly("PASSED", "PASSED", "NOT_TAKEN");
    }

    @Test
    void lateApplicantsJoinTheOpenRoundButNotAfterIt() {
        long id = addRound("APTITUDE", "Aptitude", true);
        long a = shortlisted(student);
        open(id);
        long b = shortlisted(eligibleStudent("late"));
        assertThat(candidate(id, b).get("status").asString()).isEqualTo("PENDING");
        assertThat(notifications("ROUND_OPENED")).hasSize(2);
        letStart(id);
        save(id, a, "PASSED");
        save(id, b, "PASSED");
        publish(id);

        long c = apply(eligibleStudent("toolate"));
        Reply refused = decide(c, "shortlist");
        assertThat(refused.status()).isEqualTo(409);
        assertThat(refused.raw()).contains("Aptitude is mandatory and already finished");
        assertThat(decide(c, "reject").status()).isEqualTo(200);
    }

    @Test
    void manyApplicantsAreShortlistedAtOnceOrNotAtAll() {
        long id = addRound("APTITUDE", "Aptitude", true);
        long a = shortlisted(student);
        open(id);
        long b = apply(eligibleStudent("two"));
        long c = apply(eligibleStudent("three"));
        String path = "/company/jobs/" + jobId + "/applications/shortlist";

        Reply mixed = call("PATCH", path, companyA, Map.of("applicationIds", List.of(a, b, c)));
        assertThat(mixed.status()).isEqualTo(409);
        assertThat(applicationStatus(b)).isEqualTo("APPLIED");
        assertThat(call("PATCH", path, companyA, Map.of("applicationIds", List.of(b, 999_999))).status()).isEqualTo(404);
        assertThat(call("PATCH", path, companyA, Map.of("applicationIds", List.of())).status()).isEqualTo(400);
        assertThat(call("PATCH", path, companyB, Map.of("applicationIds", List.of(b, c))).status()).isEqualTo(404);
        assertThat(call("PATCH", path, tpo, Map.of("applicationIds", List.of(b))).status()).isEqualTo(403);

        Reply reply = call("PATCH", path, companyA, Map.of("applicationIds", List.of(b, c)));
        assertThat(reply.status()).as(reply.raw()).isEqualTo(200);
        assertThat(reply.body()).hasSize(3);
        assertThat(candidates(id)).hasSize(3);
        assertThat(notifications("APPLICATION_SHORTLISTED")).hasSize(3);
    }

    // ---------- Interview rounds ----------

    @Test
    void interviewsBelongToTheOpenInterviewRound() {
        long test = addRound("APTITUDE", "Aptitude", true);
        long hr = addRound("HR_INTERVIEW", "HR", true);
        long application = shortlisted(student);
        assertThat(schedule(application, "Early").raw()).contains("only while an interview round is open");
        open(test);
        assertThat(schedule(application, "Early").status()).isEqualTo(409);
        letStart(test);
        save(test, application, "PASSED");
        publish(test);
        open(hr);

        Reply interview = schedule(application, "HR panel");
        assertThat(interview.status()).as(interview.raw()).isEqualTo(201);
        long id = interview.body().get("id").asLong();
        assertThat(number("SELECT round_id FROM interviews WHERE id = ?", id)).isEqualTo((int) hr);
        assertThat(candidate(hr, application).get("interviews").get(0).get("name").asString()).isEqualTo("HR panel");

        assertThat(save(hr, application, "PASSED").raw()).contains("no completed interview");
        assertThat(save(hr, application, "ABSENT").raw()).contains("has not missed an interview");
        startNow(id);
        assertThat(call("PATCH", "/company/interviews/" + id + "/complete", companyA, Map.of("feedback", SECRET)).status()).isEqualTo(200);
        assertThat(save(hr, application, "ABSENT").raw()).contains("cannot be absent");
        assertThat(save(hr, application, "PASSED").status()).isEqualTo(200);
        assertThat(schedule(application, "Another").raw()).contains("already recorded");
        assertThat(publish(hr).status()).isEqualTo(200);
        assertThat(decide(application, "select").status()).isEqualTo(200);
    }

    @Test
    void anAbsentCandidatesInterviewIsCancelledWhenTheResultsArePublished() {
        long optional = addRound("TECHNICAL_INTERVIEW", "Mock interview", false);
        addRound("CODING", "Coding", true);
        long application = shortlisted(student);
        open(optional);
        assertThat(save(optional, application, "ABSENT").status()).as("no interview yet").isEqualTo(409);
        long id = schedule(application, "Mock").body().get("id").asLong();
        startNow(id);
        assertThat(save(optional, application, "ABSENT").status()).isEqualTo(200);
        // The result decides. It has to be set back before the interview can change.
        assertThat(call("PUT", "/company/interviews/" + id, companyA, offline("Mock")).status()).isEqualTo(409);
        assertThat(call("PATCH", "/company/interviews/" + id + "/complete", companyA, Map.of()).status()).isEqualTo(409);
        assertThat(publish(optional).status()).isEqualTo(200);
        assertThat(jdbc.queryForObject("SELECT status FROM interviews WHERE id = ?", String.class, id)).isEqualTo("CANCELLED");
        assertThat(applicationStatus(application)).isEqualTo("SHORTLISTED");
        assertThat(notifications("INTERVIEW_CANCELLED")).isEmpty();
    }

    // ---------- Who sees what ----------

    @Test
    void studentsNeverSeeUnpublishedResultsOrFeedback() {
        long id = addRound("APTITUDE", "Aptitude", true);
        Map<String, Object> online = round("CODING", "Coding", true);
        online.put("mode", "ONLINE");
        online.put("meetingLink", "https://test.example.com/secret-room");
        online.remove("venue");
        call("POST", rounds(), companyA, online);
        long application = shortlisted(student);
        String path = "/students/me/applications/" + application + "/rounds";
        assertThat(timeline(student, application)).containsExactly("UPCOMING", "UPCOMING");
        // The link of a round is shown only to students who are invited to it.
        assertThat(call("GET", path, student, null).raw()).doesNotContain("secret-room").contains("Lab 1");
        open(id);
        assertThat(timeline(student, application)).containsExactly("SCHEDULED", "UPCOMING");
        letStart(id);
        String before = call("GET", path, student, null).raw();
        for (String status : List.of("PRESENT", "ABSENT", "FAILED")) {
            save(id, List.of(item(application, status, candidate(id, application).get("version").asInt(), SECRET)));
            assertThat(call("GET", path, student, null).raw()).as("exactly the same answer").isEqualTo(before);
        }
        assertThat(before).contains("AWAITING_RESULT").doesNotContain("feedback");
        publish(id);
        assertThat(call("GET", path, student, null).raw()).contains("FAILED").doesNotContain(SECRET);
        assertThat(call("GET", "/tpo/recruitment/" + jobId, tpo, null).raw()).doesNotContain(SECRET);
        assertThat(jdbc.queryForList("SELECT new_state::text FROM audit_logs", String.class)).noneMatch(text -> text.contains(SECRET));
    }

    @Test
    void theAuditLogDoesNotRevealUnpublishedResults() {
        long id = addRound("APTITUDE", "Aptitude", true);
        long application = shortlisted(student);
        open(id);
        letStart(id);
        save(id, application, "FAILED");
        save(id, application, "FAILED"); // no change, so no second record
        String state = jdbc.queryForObject("SELECT new_state::text FROM audit_logs WHERE action = 'ROUND_RESULTS_SAVED'", String.class);
        assertThat(state).contains("B200001").doesNotContain("FAILED");
    }

    @Test
    void onlyTheOwningCompanyReachesARound() {
        long id = addRound("APTITUDE", "Aptitude", true);
        long application = shortlisted(student);
        String path = rounds() + "/" + id;
        long otherJob = publishedJob(companyB);
        List<Object[]> requests = List.of(
            new Object[]{"GET", rounds(), null},
            new Object[]{"POST", rounds(), round("CODING", "Coding", true)},
            new Object[]{"PUT", path, round("APTITUDE", "Mine", true)},
            new Object[]{"DELETE", path, null},
            new Object[]{"PATCH", rounds() + "/order", Map.of("roundIds", List.of(id))},
            new Object[]{"PATCH", path + "/open", null},
            new Object[]{"GET", path + "/candidates", null},
            new Object[]{"PATCH", path + "/results", Map.of("results", List.of(item(application, "PASSED", 0, null)))},
            new Object[]{"PATCH", path + "/publish", null});
        for (Object[] r : requests) {
            String method = (String) r[0];
            String url = (String) r[1];
            assertThat(call(method, url, companyB, r[2]).status()).as("other company " + method + " " + url).isEqualTo(404);
            assertThat(call(method, url, student, r[2]).status()).as("student " + url).isEqualTo(403);
            assertThat(call(method, url, tpo, r[2]).status()).as("tpo " + url).isEqualTo(403);
            assertThat(call(method, url, null, r[2]).status()).as("nobody " + url).isEqualTo(401);
        }
        // An own job does not open the door to somebody else's round.
        assertThat(call("PATCH", "/company/jobs/" + otherJob + "/rounds/" + id + "/open", companyB, null).status()).isEqualTo(404);
        assertThat(call("GET", "/company/jobs/" + otherJob + "/rounds/" + id + "/candidates", companyB, null).status()).isEqualTo(404);
        String other = eligibleStudent("other");
        assertThat(call("GET", "/students/me/applications/" + application + "/rounds", other, null).status()).isEqualTo(404);
        assertThat(names()).containsExactly("Aptitude");
    }

    @Test
    void theTpoFollowsTheNumbersButChangesNothing() {
        long first = addRound("APTITUDE", "Aptitude", true);
        addRound("CODING", "Coding", true);
        publishedJob(companyB); // without rounds, so it is not listed
        long a = shortlisted(student);
        long b = shortlisted(eligibleStudent("two"));
        long c = shortlisted(eligibleStudent("three"));
        open(first);
        letStart(first);
        save(first, List.of(item(a, "PASSED", 0, null), item(b, "FAILED", 0, null), item(c, "ABSENT", 0, null)));

        JsonNode before = call("GET", "/tpo/recruitment/" + jobId, tpo, null).body().get("rounds").get(0);
        assertThat(before.get("attended").asInt()).isEqualTo(2);
        assertThat(before.get("absent").asInt()).isEqualTo(1);
        assertThat(before.get("passed").isNull()).as("not published yet").isTrue();
        assertThat(before.get("failed").isNull()).isTrue();

        publish(first);
        JsonNode all = call("GET", "/tpo/recruitment", tpo, null).body();
        assertThat(all).hasSize(1);
        assertThat(all.get(0).get("completedRounds").asInt()).isEqualTo(1);
        assertThat(all.get(0).get("applications").get("shortlisted").asInt()).isEqualTo(1);
        assertThat(all.get(0).get("applications").get("rejected").asInt()).isEqualTo(2);
        JsonNode after = call("GET", "/tpo/recruitment/" + jobId, tpo, null).body().get("rounds").get(0);
        assertThat(after.get("passed").asInt()).isEqualTo(1);
        assertThat(after.get("failed").asInt()).isEqualTo(1);

        assertThat(call("PATCH", "/tpo/recruitment/" + jobId, tpo, Map.of()).status()).isEqualTo(403);
        assertThat(call("GET", "/tpo/recruitment", companyA, null).status()).isEqualTo(403);
        assertThat(call("GET", "/tpo/recruitment", student, null).status()).isEqualTo(403);
        assertThat(call("GET", "/tpo/recruitment/999999", tpo, null).status()).isEqualTo(404);
    }

    private Reply schedule(long application, String name) {
        return call("POST", "/company/applications/" + application + "/interviews", companyA, offline(name));
    }

    private List<String> names() {
        List<String> names = new ArrayList<>();
        call("GET", rounds(), companyA, null).body().get("rounds").forEach(r -> names.add(r.get("name").asString()));
        return names;
    }
}
