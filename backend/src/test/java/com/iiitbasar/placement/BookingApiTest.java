package com.iiitbasar.placement;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Booking requests, the drives they become, and what happens to both later. */
class BookingApiTest extends ApiTestSupport {

    private static final LocalDate DAY = TODAY.plusDays(10);

    private long slotId;

    @BeforeEach
    void openSlot() {
        slotId = createSlot(DAY, "09:00", "13:00");
    }

    // ---------- Requesting ----------

    @Test
    void aRequestReservesTheSlotAndIsHiddenFromStudents() {
        Map<String, Object> request = booking(slotId);
        request.putAll(Map.of("companyId", companyId("Company B"), "status", "APPROVED", "startAt", "2099-01-01T09:00"));
        Reply created = call("POST", "/company/booking-requests", companyA, request);

        assertThat(created.status()).isEqualTo(201);
        assertThat(created.text("status")).as("client status is ignored").isEqualTo("PENDING");
        assertThat(created.text("companyName")).as("the company comes from the token").isEqualTo("Company A");
        assertThat(created.text("driveTitle")).isEqualTo("Campus drive");
        assertThat(created.text("requestedStartAt")).startsWith(DAY + "T09:00");
        assertThat(created.body().get("drive").isNull()).isTrue();
        assertThat(slotStatus(slotId)).isEqualTo("RESERVED");
        assertThat(count("placement_drives")).isZero();
        assertThat(call("GET", "/drives", student, null).body().size()).isZero();

        Reply second = requestSlot(companyB, slotId);
        assertThat(second.status()).isEqualTo(409);
        assertThat(second.raw()).as("does not say who has it").doesNotContain("Company A");
    }

    @Test
    void requestsAreValidatedAndARefusedOneLeavesTheSlotFree() {
        assertThat(errors(Map.of())).containsExactlyInAnyOrder("slotId", "driveTitle", "mode",
            "expectedParticipants", "registrationDeadline", "recruitmentRounds");

        Map<String, Object> bad = Map.of(
            "driveTitle", "x".repeat(151), "expectedParticipants", 0, "recruitmentRounds", " ",
            "additionalNotes", "x".repeat(2001), "infrastructureRequirements", "x".repeat(2001));
        bad.forEach((field, value) -> {
            Map<String, Object> request = booking(slotId);
            request.put(field, value);
            assertThat(errors(request)).as(field).containsExactly(field);
        });
        for (LocalDate deadline : List.of(TODAY.minusDays(1), DAY.plusDays(1))) {
            Map<String, Object> request = booking(slotId);
            request.put("registrationDeadline", deadline.toString());
            assertThat(errors(request)).containsExactly("registrationDeadline");
        }

        assertThat(requestSlot(companyA, 999999).status()).isEqualTo(404);
        assertThat(slotStatus(slotId)).isEqualTo("AVAILABLE");
        assertThat(count("drive_booking_requests")).isZero();
    }

    // ---------- Reviewing ----------

    @Test
    void approvalCreatesTheDriveAndBooksTheSlot() {
        Map<String, Object> request = booking(slotId);
        request.put("mode", "OFFLINE");
        long id = call("POST", "/company/booking-requests", companyA, request).body().get("id").asLong();
        String path = "/tpo/booking-requests/" + id + "/approve";

        Reply noVenue = call("PATCH", path, tpo, Map.of("registrationDeadline", TODAY.toString()));
        assertThat(noVenue.status()).isEqualTo(400);
        assertThat(noVenue.body().get("errors").has("venue")).isTrue();
        assertThat(bookingStatus(id)).isEqualTo("PENDING");

        Reply approved = call("PATCH", path, tpo, Map.of(
            "registrationDeadline", TODAY.plusDays(4).toString(), "venue", " Main hall ", "reviewedBy", 999999));
        assertThat(approved.status()).isEqualTo(200);
        assertThat(approved.text("status")).isEqualTo("APPROVED");
        assertThat(slotStatus(slotId)).isEqualTo("BOOKED");
        assertThat(jdbc.queryForObject(
            "SELECT u.email FROM drive_booking_requests b JOIN users u ON u.id = b.reviewed_by", String.class))
            .isEqualTo("tpo@example.com");

        JsonNode drive = approved.body().get("drive");
        assertThat(drive.get("companyName").asString()).isEqualTo("Company A");
        assertThat(drive.get("title").asString()).isEqualTo("Campus drive");
        assertThat(drive.get("status").asString()).isEqualTo("SCHEDULED");
        assertThat(drive.get("startAt").asString()).startsWith(DAY + "T09:00");
        assertThat(drive.get("endAt").asString()).startsWith(DAY + "T13:00");
        assertThat(drive.get("venue").asString()).isEqualTo("Main hall");
        assertThat(drive.get("registrationDeadline").asString()).isEqualTo(TODAY.plusDays(4).toString());

        long driveId = drive.get("id").asLong();
        assertThat(call("GET", "/company/booking-requests/" + id, companyA, null).body().get("drive").get("id").asLong()).isEqualTo(driveId);
        assertThat(call("GET", "/company/drives/" + driveId, companyA, null).status()).isEqualTo(200);
        Reply seen = call("GET", "/drives/" + driveId, student, null);
        assertThat(seen.status()).isEqualTo(200);
        assertThat(seen.raw()).as("students see no booking details").doesNotContain("booking", "slot", "expectedParticipants");
    }

    @Test
    void rejectionKeepsTheReasonAndReleasesTheSlot() {
        long id = pendingRequest(companyA, slotId);
        assertThat(call("PATCH", "/tpo/booking-requests/" + id + "/reject", tpo, Map.of("reason", " ")).status()).isEqualTo(400);

        assertThat(reject(id).text("status")).isEqualTo("REJECTED");
        assertThat(slotStatus(slotId)).isEqualTo("AVAILABLE");
        assertThat(call("GET", "/company/booking-requests/" + id, companyA, null).text("rejectionReason")).isEqualTo("Exams that week");
        assertThat(count("placement_drives")).isZero();

        pendingRequest(companyB, slotId);
        assertThat(count("drive_booking_requests")).as("history is kept").isEqualTo(2);
    }

    @Test
    void aCompanyCancelsOnlyItsPendingRequests() {
        long id = pendingRequest(companyA, slotId);
        assertThat(cancelRequest(companyA, id).text("status")).isEqualTo("CANCELLED");
        assertThat(slotStatus(slotId)).isEqualTo("AVAILABLE");

        long approved = pendingRequest(companyA, slotId);
        approve(approved);
        assertThat(cancelRequest(companyA, approved).status()).isEqualTo(409);
        assertThat(slotStatus(slotId)).isEqualTo("BOOKED");
    }

    @Test
    void reviewedRequestsCannotBeReviewedAgain() {
        long id = pendingRequest(companyA, slotId);
        for (String status : List.of("REJECTED", "CANCELLED", "APPROVED")) {
            jdbc.update("""
                UPDATE drive_booking_requests SET status = ?, rejection_reason = ?, reviewed_at = now(),
                    reviewed_by = (SELECT id FROM users WHERE role = 'TPO')""",
                status, status.equals("REJECTED") ? "No" : null);
            assertThat(approve(id).status()).as("approve " + status).isEqualTo(409);
            assertThat(reject(id).status()).as("reject " + status).isEqualTo(409);
            assertThat(cancelRequest(companyA, id).status()).as("cancel " + status).isEqualTo(409);
            assertThat(bookingStatus(id)).isEqualTo(status);
        }
        assertThat(count("placement_drives")).isZero();
        assertThat(approve(999999).status()).isEqualTo(404);
        assertThat(reject(999999).status()).isEqualTo(404);
    }

    @Test
    void aRequestWhoseSlotHasStartedCanOnlyBeRejected() {
        long id = pendingRequest(companyA, slotId);
        LocalDate yesterday = TODAY.minusDays(1);
        jdbc.update("UPDATE drive_slots SET start_at = ?, end_at = ?", yesterday.atTime(9, 0), yesterday.atTime(13, 0));

        assertThat(approve(id).status()).isEqualTo(409);
        assertThat(reject(id).status()).isEqualTo(200);
        assertThat(requestSlot(companyB, slotId).status()).as("released, but in the past").isEqualTo(409);
    }

    @Test
    void ifTheDriveCannotBeSavedNothingChanges() {
        long id = pendingRequest(companyA, slotId);
        jdbc.execute("ALTER TABLE placement_drives ADD CONSTRAINT test_failure CHECK (title <> 'Campus drive')");
        try {
            assertThat(approve(id).status()).as("an unexpected failure, not a conflict").isEqualTo(500);
        } finally {
            jdbc.execute("ALTER TABLE placement_drives DROP CONSTRAINT test_failure");
        }

        assertThat(bookingStatus(id)).isEqualTo("PENDING");
        assertThat(slotStatus(slotId)).isEqualTo("RESERVED");
        assertThat(count("placement_drives")).isZero();
        assertThat(approve(id).status()).as("can be tried again").isEqualTo(200);
    }

    // ---------- Access ----------

    @Test
    void companiesCannotReachEachOthersRequests() {
        long id = pendingRequest(companyA, slotId);

        assertThat(call("GET", "/company/booking-requests", companyB, null).body().size()).isZero();
        Reply foreign = call("GET", "/company/booking-requests/" + id, companyB, null);
        assertThat(foreign.status()).isEqualTo(404);
        assertThat(foreign.raw()).as("gives nothing away")
            .isEqualTo(call("GET", "/company/booking-requests/999999", companyB, null).raw());
        assertThat(cancelRequest(companyB, id).status()).isEqualTo(404);
        assertThat(bookingStatus(id)).isEqualTo("PENDING");
    }

    @Test
    void endpointsRejectWrongRolesAndAnonymousUsers() {
        long id = pendingRequest(companyA, slotId);
        String[][] rules = {
            {"POST", "/tpo/slots", "TPO"},
            {"GET", "/tpo/slots", "TPO"},
            {"GET", "/tpo/slots/" + slotId, "TPO"},
            {"PUT", "/tpo/slots/" + slotId, "TPO"},
            {"PATCH", "/tpo/slots/" + slotId + "/block", "TPO"},
            {"PATCH", "/tpo/slots/" + slotId + "/unblock", "TPO"},
            {"GET", "/tpo/booking-requests", "TPO"},
            {"GET", "/tpo/booking-requests/" + id, "TPO"},
            {"PATCH", "/tpo/booking-requests/" + id + "/approve", "TPO"},
            {"PATCH", "/tpo/booking-requests/" + id + "/reject", "TPO"},
            {"GET", "/company/slots/available", "COMPANY"},
            {"POST", "/company/booking-requests", "COMPANY"},
            {"GET", "/company/booking-requests", "COMPANY"},
            {"GET", "/company/booking-requests/" + id, "COMPANY"},
            {"PATCH", "/company/booking-requests/" + id + "/cancel", "COMPANY"},
            // Nobody may do these.
            {"POST", "/company/slots", ""},
            {"PATCH", "/company/booking-requests/" + id + "/approve", ""},
            {"PUT", "/company/booking-requests/" + id, ""},
            {"DELETE", "/company/booking-requests/" + id, ""},
        };
        Map<String, String> tokens = Map.of("TPO", tpo, "COMPANY", companyA, "STUDENT", student);

        for (String[] rule : rules) {
            String name = rule[0] + " " + rule[1];
            Object body = rule[0].startsWith("P") ? Map.of() : null;

            assertThat(call(rule[0], rule[1], null, body).status()).as(name + " anonymous").isEqualTo(401);
            tokens.forEach((role, token) -> {
                int status = call(rule[0], rule[1], token, body).status();
                if (role.equals(rule[2])) {
                    assertThat(status).as(name + " as " + role).isNotIn(401, 403);
                } else {
                    assertThat(status).as(name + " as " + role).isEqualTo(403);
                }
            });
        }
    }

    // ---------- Confirmed drives ----------

    @Test
    void theTpoCannotPlaceADriveOnATakenOrBlockedSlot() {
        Map<String, Object> request = new HashMap<>(Map.of("companyId", companyId("Company B"), "slotId", slotId,
            "registrationDeadline", TODAY.toString(), "mode", "ONLINE"));

        for (String status : List.of("RESERVED", "BOOKED", "BLOCKED")) {
            jdbc.update("UPDATE drive_slots SET status = ?, block_reason = ?", status, status.equals("BLOCKED") ? "Exam" : null);
            assertThat(call("POST", "/tpo/drives", tpo, request).status()).as(status).isEqualTo(409);
        }
        request.put("slotId", 999999);
        assertThat(call("POST", "/tpo/drives", tpo, request).status()).isEqualTo(404);
        assertThat(count("placement_drives")).isZero();

        jdbc.update("UPDATE drive_slots SET status = 'AVAILABLE', block_reason = NULL");
        request.put("slotId", slotId);
        assertThat(call("POST", "/tpo/drives", tpo, request).status()).isEqualTo(201);
        assertThat(slotStatus(slotId)).isEqualTo("BOOKED");
        assertThat(requestSlot(companyA, slotId).status()).isEqualTo(409);
    }

    @Test
    void cancellingADriveReleasesTheSlotAndKeepsEverythingElse() {
        long driveId = driveWithInterview();
        List<Map<String, Object>> before = recruitment();

        assertThat(call("PATCH", "/tpo/drives/" + driveId + "/cancel", tpo, null).text("status")).isEqualTo("CANCELLED");

        assertThat(slotStatus(slotId)).isEqualTo("AVAILABLE");
        assertThat(recruitment()).as("job, application and interview").isEqualTo(before);
        JsonNode history = call("GET", "/company/booking-requests", companyA, null).body().get(0);
        assertThat(history.get("status").asString()).isEqualTo("CANCELLED");
        assertThat(history.get("reviewedAt").isNull()).as("still shows it was approved").isFalse();
        assertThat(history.get("drive").get("status").asString()).isEqualTo("CANCELLED");

        // The slot can be used again, and its old drive is still there.
        confirmedDrive(companyB, slotId);
        assertThat(count("placement_drives")).isEqualTo(2);
    }

    @Test
    void completingADriveKeepsItsSlot() {
        long driveId = confirmedDrive(companyA, slotId);
        call("PATCH", "/tpo/drives/" + driveId + "/start", tpo, null);
        assertThat(rescheduleDrive(driveId, createSlot(DAY.plusDays(1), "09:00", "13:00")).status()).as("ongoing").isEqualTo(409);
        call("PATCH", "/tpo/drives/" + driveId + "/complete", tpo, null);

        assertThat(slotStatus(slotId)).isEqualTo("BOOKED");
        assertThat(requestSlot(companyB, slotId).status()).isEqualTo(409);
    }

    @Test
    void reschedulingMovesTheDriveAndKeepsEverythingElse() {
        long driveId = driveWithInterview();
        List<Map<String, Object>> before = recruitment();
        long other = createSlot(DAY.plusDays(1), "14:00", "17:00");

        Reply moved = rescheduleDrive(driveId, other);
        assertThat(moved.status()).as(moved.raw()).isEqualTo(200);
        assertThat(moved.text("driveDate")).isEqualTo(DAY.plusDays(1).toString());
        assertThat(moved.text("startAt")).startsWith(DAY.plusDays(1) + "T14:00");
        assertThat(slotStatus(slotId)).isEqualTo("AVAILABLE");
        assertThat(slotStatus(other)).isEqualTo("BOOKED");
        assertThat(recruitment()).isEqualTo(before);

        JsonNode history = call("GET", "/company/booking-requests", companyA, null).body().get(0);
        assertThat(history.get("status").asString()).isEqualTo("APPROVED");
        assertThat(history.get("requestedStartAt").asString()).as("what was asked for").startsWith(DAY + "T09:00");
        assertThat(history.get("drive").get("startAt").asString()).startsWith(DAY.plusDays(1) + "T14:00");

        // Back to the first slot, so both id orders are used.
        assertThat(rescheduleDrive(driveId, slotId).status()).isEqualTo(200);
        assertThat(slotStatus(other)).isEqualTo("AVAILABLE");
    }

    @Test
    void aRefusedRescheduleChangesNothing() {
        long driveId = confirmedDrive(companyA, slotId);
        long taken = createSlot(DAY.plusDays(1), "09:00", "13:00");
        pendingRequest(companyB, taken);
        long early = createSlot(TODAY.plusDays(1), "09:00", "13:00");

        assertThat(rescheduleDrive(driveId, taken).status()).isEqualTo(409);
        assertThat(rescheduleDrive(driveId, slotId).status()).as("its own slot").isEqualTo(409);
        assertThat(rescheduleDrive(driveId, 999999).status()).isEqualTo(404);
        assertThat(rescheduleDrive(driveId, early).status()).as("deadline after the new date").isEqualTo(400);

        assertThat(slotStatus(slotId)).isEqualTo("BOOKED");
        assertThat(slotStatus(taken)).isEqualTo("RESERVED");
        assertThat(slotStatus(early)).isEqualTo("AVAILABLE");
        assertThat(jdbc.queryForObject("SELECT slot_id FROM placement_drives", Long.class)).isEqualTo(slotId);
    }

    // ---------- Drives from before slots existed ----------

    @Test
    void olderActiveDrivesHoldTheirDateUntilTheyGetASlot() {
        long first = legacyDrive("SCHEDULED");
        long second = legacyDrive("SCHEDULED");
        long afternoon = createSlot(DAY, "14:00", "17:00");

        assertThat(call("GET", "/tpo/drives/" + first, tpo, null).body().get("drive").get("startAt").isNull()).isTrue();
        assertThat(call("GET", "/drives", student, null).body().size()).as("still shown to students").isEqualTo(2);
        assertThat(call("GET", "/company/slots/available", companyA, null).body().size()).isZero();
        assertThat(requestSlot(companyB, slotId).status()).isEqualTo(409);

        Map<String, Object> edit = Map.of("registrationDeadline", TODAY.toString(), "mode", "ONLINE");
        assertThat(call("PUT", "/tpo/drives/" + first, tpo, edit).status()).isEqualTo(409);
        assertThat(call("PATCH", "/tpo/drives/" + first + "/start", tpo, null).text("message")).contains("Assign a slot");

        assertThat(rescheduleDrive(first, slotId).text("startAt")).startsWith(DAY + "T09:00");
        assertThat(requestSlot(companyB, afternoon).status()).as("the second drive still holds the day").isEqualTo(409);
        assertThat(call("PATCH", "/tpo/drives/" + second + "/cancel", tpo, null).status()).isEqualTo(200);
        assertThat(requestSlot(companyB, afternoon).status()).isEqualTo(201);
        assertThat(call("PUT", "/tpo/drives/" + first, tpo, edit).status()).isEqualTo(200);
        assertThat(call("PATCH", "/tpo/drives/" + first + "/start", tpo, null).status()).isEqualTo(200);
    }

    @Test
    void olderOngoingDrivesCanStillBeCompleted() {
        long id = legacyDrive("ONGOING");
        assertThat(call("PATCH", "/tpo/drives/" + id + "/complete", tpo, null).text("status")).isEqualTo("COMPLETED");
        assertThat(requestSlot(companyA, slotId).status()).as("no longer holds the day").isEqualTo(201);
    }

    // ---------- Helpers ----------

    /** A drive as it was before migration 003. The check only accepts rows that were there first. */
    private long legacyDrive(String status) {
        jdbc.execute("ALTER TABLE placement_drives DROP CONSTRAINT chk_active_drive_has_slot");
        try {
            return jdbc.queryForObject("""
                INSERT INTO placement_drives (company_id, drive_date, registration_deadline, mode, status)
                VALUES (?, ?, ?, 'ONLINE', ?) RETURNING id""",
                Long.class, companyId("Company A"), DAY, TODAY.plusDays(2), status);
        } finally {
            jdbc.execute("""
                ALTER TABLE placement_drives ADD CONSTRAINT chk_active_drive_has_slot CHECK (
                    slot_id IS NOT NULL OR status IN ('COMPLETED', 'CANCELLED')) NOT VALID""");
        }
    }

    /** A confirmed drive with a job, a shortlisted application and an interview. */
    private long driveWithInterview() {
        saveProfile("POST", 9.0, 2027);
        long driveId = confirmedDrive(companyA, slotId);
        Map<String, Object> request = job(TODAY.plusDays(5));
        request.put("driveId", driveId);
        long jobId = createJob(companyA, request);
        call("PATCH", "/company/jobs/" + jobId + "/publish", companyA, null);
        long application = call("POST", "/jobs/" + jobId + "/apply", student, null).body().get("id").asLong();
        String path = "/company/applications/" + application;
        assertThat(call("PATCH", path + "/shortlist", companyA, null).status()).isEqualTo(200);
        assertThat(call("POST", path + "/interviews", companyA, online("Round 1")).status()).isEqualTo(201);
        return driveId;
    }

    private List<Map<String, Object>> recruitment() {
        List<Map<String, Object>> rows = new ArrayList<>();
        for (String table : List.of("jobs", "applications", "interviews")) {
            List<Map<String, Object>> found = jdbc.queryForList("SELECT * FROM " + table);
            assertThat(found).as(table).hasSize(1);
            rows.addAll(found);
        }
        return rows;
    }

    private int count(String table) {
        return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }

    private List<String> errors(Map<String, Object> request) {
        Reply reply = call("POST", "/company/booking-requests", companyA, request);
        assertThat(reply.status()).as(reply.raw()).isEqualTo(400);
        return new ArrayList<>(reply.body().get("errors").propertyNames());
    }
}
