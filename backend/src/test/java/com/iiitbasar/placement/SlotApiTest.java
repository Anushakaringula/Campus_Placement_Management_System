package com.iiitbasar.placement;

import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import tools.jackson.databind.JsonNode;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** The TPO's schedule: creating, editing and blocking slots, and overlaps. */
class SlotApiTest extends ApiTestSupport {

    private static final LocalDate DAY = TODAY.plusDays(10);

    // ---------- Creating ----------

    @Test
    void tpoCreatesASlotThatIsAvailable() {
        Reply created = call("POST", "/tpo/slots", tpo, Map.of(
            "startAt", DAY + "T09:00", "endAt", DAY + "T13:00", "notes", " Main hall ",
            "status", "BOOKED", "createdBy", 999999));

        assertThat(created.status()).isEqualTo(201);
        assertThat(created.text("status")).as("client status is ignored").isEqualTo("AVAILABLE");
        assertThat(created.text("notes")).isEqualTo("Main hall");
        assertThat(created.text("startAt")).startsWith(DAY + "T09:00");
        assertThat(created.body().get("companyName").isNull()).isTrue();
        assertThat(jdbc.queryForObject(
            "SELECT u.email FROM drive_slots s JOIN users u ON u.id = s.created_by", String.class))
            .as("the creator comes from the token").isEqualTo("tpo@example.com");

        Reply shown = call("GET", "/tpo/slots/" + id(created), tpo, null);
        assertThat(shown.text("startAt")).isEqualTo(created.text("startAt"));
        assertThat(call("GET", "/tpo/slots/999999", tpo, null).status()).isEqualTo(404);
    }

    @Test
    void invalidTimesAreRefused() {
        assertThat(errors(Map.of())).containsExactlyInAnyOrder("startAt", "endAt");
        assertThat(errors(times(DAY + "T13:00", DAY + "T09:00"))).containsExactly("endAt");
        assertThat(errors(times(DAY + "T09:00", DAY + "T09:00"))).containsExactly("endAt");
        assertThat(errors(times(DAY + "T20:00", DAY.plusDays(1) + "T02:00"))).containsExactly("endAt");
        // Seconds are dropped before the check, so this is not a slot of 30 seconds.
        assertThat(errors(times(DAY + "T09:00:10", DAY + "T09:00:40"))).containsExactly("endAt");

        LocalDate yesterday = TODAY.minusDays(1);
        assertThat(errors(times(yesterday + "T09:00", yesterday + "T13:00"))).containsExactly("startAt");
        LocalDateTime now = LocalDateTime.now(ZoneId.of("Asia/Kolkata"));
        assertThat(errors(times(now.minusMinutes(1).toString(), now.plusHours(1).toString()))).contains("startAt");

        for (String bad : List.of("2099-02-30T09:00", "2099-01-01T09:00Z", "2099-01-01T09:00+05:30", "2099-01-01", "soon")) {
            assertThat(call("POST", "/tpo/slots", tpo, times(bad, "2099-01-01T13:00")).status()).as(bad).isEqualTo(400);
        }
        assertThat(jdbc.queryForObject("SELECT count(*) FROM drive_slots", Integer.class)).isZero();
    }

    @Test
    void overlappingSlotsAreRefusedButAdjacentOnesAreNot() {
        createSlot(DAY, "10:00", "13:00");

        String[][] overlapping = {
            {"10:00", "13:00"}, {"09:00", "11:00"}, {"12:00", "15:00"},
            {"11:00", "12:00"}, {"09:00", "17:00"}, {"12:59", "14:00"}};
        for (String[] time : overlapping) {
            Reply refused = postSlot(DAY, time[0], time[1]);
            assertThat(refused.status()).as(time[0] + " to " + time[1]).isEqualTo(409);
            assertThat(refused.text("message")).contains("overlaps the slot").contains("10:00 am to 1:00 pm");
        }

        createSlot(DAY, "13:00", "17:00");
        createSlot(DAY, "09:00", "10:00");
        createSlot(DAY.plusDays(1), "10:00", "13:00");
    }

    @Test
    void theDatabaseItselfRefusesOverlappingSlots() {
        createSlot(DAY, "10:00", "13:00");
        String insert = "INSERT INTO drive_slots (start_at, end_at, created_by) SELECT ?, ?, id FROM users WHERE role = 'TPO'";

        assertThatThrownBy(() -> jdbc.update(insert, DAY.atTime(12, 0), DAY.atTime(14, 0)))
            .isInstanceOf(DataIntegrityViolationException.class)
            .hasMessageContaining("no_overlapping_slots");
        assertThat(jdbc.update(insert, DAY.atTime(13, 0), DAY.atTime(14, 0))).isEqualTo(1);
    }

    // ---------- Editing ----------

    @Test
    void onlyAvailableSlotsAreEditableAndStillCannotOverlap() {
        long id = createSlot(DAY, "09:00", "13:00");
        createSlot(DAY, "14:00", "17:00");
        String path = "/tpo/slots/" + id;

        // Overlapping its own old time is fine.
        assertThat(call("PUT", path, tpo, times(DAY + "T10:00", DAY + "T14:00")).text("startAt")).startsWith(DAY + "T10:00");
        assertThat(call("PUT", path, tpo, times(DAY + "T10:00", DAY + "T15:00")).status()).isEqualTo(409);
        assertThat(call("PUT", path, tpo, times(DAY + "T10:00", DAY + "T09:00")).status()).isEqualTo(400);
        assertThat(call("PUT", "/tpo/slots/999999", tpo, times(DAY + "T06:00", DAY + "T07:00")).status()).isEqualTo(404);

        for (String status : List.of("RESERVED", "BOOKED", "BLOCKED")) {
            jdbc.update("UPDATE drive_slots SET status = ?, block_reason = ? WHERE id = ?",
                status, status.equals("BLOCKED") ? "Exam" : null, id);
            assertThat(call("PUT", path, tpo, times(DAY + "T06:00", DAY + "T07:00")).status()).as(status).isEqualTo(409);
        }
    }

    // ---------- Blocking ----------

    @Test
    void blockedSlotsCannotBeBookedUntilUnblocked() {
        long id = createSlot(DAY, "09:00", "13:00");
        assertThat(call("PATCH", "/tpo/slots/" + id + "/block", tpo, Map.of("reason", " ")).status()).isEqualTo(400);

        Reply blocked = block(id);
        assertThat(blocked.text("status")).isEqualTo("BLOCKED");
        assertThat(blocked.text("blockReason")).isEqualTo("Exams");
        assertThat(available(companyA).size()).isZero();
        assertThat(requestSlot(companyA, id).status()).isEqualTo(409);
        assertThat(block(id).status()).as("already blocked").isEqualTo(409);
        assertThat(postSlot(DAY, "09:00", "13:00").status()).as("still occupies its time").isEqualTo(409);

        Reply unblocked = unblock(id);
        assertThat(unblocked.text("status")).isEqualTo("AVAILABLE");
        assertThat(unblocked.body().get("blockReason").isNull()).isTrue();
        assertThat(unblock(id).status()).isEqualTo(409);
        assertThat(requestSlot(companyA, id).status()).isEqualTo(201);
        assertThat(block(id).status()).as("reserved").isEqualTo(409);
        assertThat(unblock(id).status()).as("a pending request is never dropped by unblocking").isEqualTo(409);
    }

    @Test
    void slotsThatHaveStartedCannotBeBookedOrUnblocked() {
        long id = createSlot(DAY, "09:00", "13:00");
        block(id);
        LocalDate yesterday = TODAY.minusDays(1);
        jdbc.update("UPDATE drive_slots SET start_at = ?, end_at = ?", yesterday.atTime(9, 0), yesterday.atTime(13, 0));

        assertThat(unblock(id).status()).isEqualTo(409);
        jdbc.update("UPDATE drive_slots SET status = 'AVAILABLE', block_reason = NULL");
        assertThat(available(companyA).size()).isZero();
        assertThat(requestSlot(companyA, id).status()).isEqualTo(409);
        Map<String, Object> direct = new HashMap<>(Map.of("companyId", companyId("Company A"), "slotId", id,
            "registrationDeadline", TODAY.toString(), "mode", "ONLINE"));
        assertThat(call("POST", "/tpo/drives", tpo, direct).status()).isEqualTo(409);
        assertThat(call("GET", "/tpo/slots/" + id, tpo, null).body().get("started").asBoolean()).isTrue();
    }

    // ---------- Who sees what ----------

    @Test
    void theTpoSeesWhoHoldsEachSlotAndCompaniesSeeOnlyFreeTimes() {
        long free = createSlot(DAY, "09:00", "12:00");
        long reserved = createSlot(DAY, "12:00", "15:00");
        long booked = createSlot(DAY, "15:00", "18:00");
        long bookingId = pendingRequest(companyA, reserved);
        long driveId = confirmedDrive(companyB, booked);

        JsonNode slots = call("GET", "/tpo/slots", tpo, null).body();
        assertThat(slots.size()).isEqualTo(3);
        assertThat(slots.get(0).get("companyName").isNull()).isTrue();
        assertThat(slots.get(1).get("status").asString()).isEqualTo("RESERVED");
        assertThat(slots.get(1).get("companyName").asString()).isEqualTo("Company A");
        assertThat(slots.get(1).get("bookingRequestId").asLong()).isEqualTo(bookingId);
        assertThat(slots.get(2).get("status").asString()).isEqualTo("BOOKED");
        assertThat(slots.get(2).get("companyName").asString()).isEqualTo("Company B");
        assertThat(slots.get(2).get("driveId").asLong()).isEqualTo(driveId);

        JsonNode open = available(companyA);
        assertThat(open.size()).isEqualTo(1);
        assertThat(open.get(0).get("id").asLong()).isEqualTo(free);
        assertThat(new ArrayList<>(open.get(0).propertyNames())).containsExactlyInAnyOrder("id", "startAt", "endAt");

        JsonNode counts = call("GET", "/tpo/dashboard", tpo, null).body().get("slots");
        assertThat(counts.get("available").asLong()).isEqualTo(1);
        assertThat(counts.get("pending").asLong()).isEqualTo(1);
        assertThat(counts.get("booked").asLong()).isEqualTo(1);
        assertThat(counts.get("blocked").asLong()).isZero();
        assertThat(call("GET", "/company/dashboard", companyA, null).body().get("pendingBookings").asLong()).isEqualTo(1);
        assertThat(call("GET", "/company/dashboard", companyB, null).body().get("pendingBookings").asLong()).isZero();
    }

    // ---------- Helpers ----------

    private long id(Reply reply) {
        return reply.body().get("id").asLong();
    }

    private Map<String, Object> times(String startAt, String endAt) {
        return Map.of("startAt", startAt, "endAt", endAt);
    }

    private List<String> errors(Map<String, Object> request) {
        Reply reply = call("POST", "/tpo/slots", tpo, request);
        assertThat(reply.status()).as(reply.raw()).isEqualTo(400);
        return new ArrayList<>(reply.body().get("errors").propertyNames());
    }

    private Reply block(long id) {
        return call("PATCH", "/tpo/slots/" + id + "/block", tpo, Map.of("reason", " Exams "));
    }

    private Reply unblock(long id) {
        return call("PATCH", "/tpo/slots/" + id + "/unblock", tpo, null);
    }

    private JsonNode available(String token) {
        return call("GET", "/company/slots/available", token, null).body();
    }
}
