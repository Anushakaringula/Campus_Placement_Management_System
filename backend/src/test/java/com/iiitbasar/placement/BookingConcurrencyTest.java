package com.iiitbasar.placement;

import com.iiitbasar.placement.dto.ApproveBookingRequest;
import com.iiitbasar.placement.dto.BookingRequest;
import com.iiitbasar.placement.dto.RescheduleDriveRequest;
import com.iiitbasar.placement.dto.SlotRequest;
import com.iiitbasar.placement.enums.DriveMode;
import com.iiitbasar.placement.service.BookingService;
import com.iiitbasar.placement.service.PlacementDriveService;
import com.iiitbasar.placement.service.SlotService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Slots, booking requests and confirmed drives changed at the same time. */
class BookingConcurrencyTest extends ConcurrencyTestSupport {

    private static final LocalDate DAY = TODAY.plusDays(10);

    @Autowired
    private SlotService slotService;

    @Autowired
    private BookingService bookingService;

    @Autowired
    private PlacementDriveService driveService;

    private long slotId;
    private long tpoUser;
    private long companyUser;

    @BeforeEach
    void openSlot() {
        slotId = createSlot(DAY, "09:00", "13:00");
        tpoUser = userId("tpo@example.com");
        companyUser = userId("a@example.com");
    }

    // ---------- Creating slots ----------

    @Test
    void overlappingSlotsCreatedTogetherLeaveOnlyOne() throws Exception {
        // Each pair overlaps, but no two are equal.
        List<Integer> statuses = race(8, i -> () -> postSlot(DAY, "14:0" + i, "15:0" + i).status());

        assertThat(statuses).containsOnlyOnce(201);
        assertThat(statuses.stream().filter(status -> status == 409)).hasSize(7);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM drive_slots", Integer.class)).isEqualTo(2);
    }

    @Test
    void aSecondOverlappingSlotWaitsAndGetsTheFriendlyMessage() {
        Reply second = whileHolding(
            () -> slotService.createSlot(tpoUser, new SlotRequest(DAY.atTime(14, 0), DAY.atTime(17, 0), null)),
            () -> postSlot(DAY, "16:00", "18:00"));

        assertThat(second.status()).isEqualTo(409);
        assertThat(second.text("message")).contains("2:00 pm to 5:00 pm");
    }

    @Test
    void theDatabaseConstraintIsAConflictToo() {
        // Inserted without the schedule lock, so the friendly check cannot see it.
        Reply second = whileHolding(
            () -> jdbc.update("INSERT INTO drive_slots (start_at, end_at, created_by) VALUES (?, ?, ?)",
                DAY.atTime(14, 0), DAY.atTime(17, 0), tpoUser),
            () -> postSlot(DAY, "16:00", "18:00"));

        assertThat(second.status()).isEqualTo(409);
        assertThat(second.raw()).as("no database details").doesNotContain("no_overlapping_slots", "constraint");
    }

    // ---------- Requesting ----------

    @Test
    void manyRequestsForOneSlotLeaveOnlyOne() throws Exception {
        List<Integer> statuses = race(8, i -> () -> requestSlot(i % 2 == 0 ? companyA : companyB, slotId).status());

        assertThat(statuses).containsOnlyOnce(201);
        assertThat(statuses.stream().filter(status -> status == 409)).hasSize(7);
        assertThat(jdbc.queryForObject("SELECT count(*) FROM drive_booking_requests", Integer.class)).isEqualTo(1);
    }

    @Test
    void theSecondCompanyWaitsForTheFirstAndIsRefused() {
        BookingRequest request = new BookingRequest(slotId, "First", DriveMode.ONLINE, 50, TODAY, "Test", null, null);

        Reply second = whileHolding(
            () -> bookingService.requestSlot(companyUser, request),
            () -> requestSlot(companyB, slotId));

        assertThat(second.status()).isEqualTo(409);
        assertThat(second.text("message")).contains("no longer available");
    }

    @Test
    void aRequestWaitsForTheSlotToBeBlocked() {
        Reply request = whileHolding(
            () -> slotService.blockSlot(tpoUser, slotId, "Exams"),
            () -> requestSlot(companyA, slotId));

        assertThat(request.status()).isEqualTo(409);
        assertThat(slotStatus(slotId)).isEqualTo("BLOCKED");
    }

    @Test
    void aSlotCannotBeEditedWhileItIsBeingRequested() {
        BookingRequest request = new BookingRequest(slotId, "First", DriveMode.ONLINE, 50, TODAY, "Test", null, null);

        Reply edit = whileHolding(
            () -> bookingService.requestSlot(companyUser, request),
            () -> call("PUT", "/tpo/slots/" + slotId, tpo,
                Map.of("startAt", DAY + "T06:00", "endAt", DAY + "T07:00")));

        assertThat(edit.status()).isEqualTo(409);
    }

    // ---------- Reviewing ----------

    @Test
    void aRejectionOrCancellationWaitsForTheApprovalAndIsRefused() {
        long first = pendingRequest(companyA, slotId);
        assertThat(whileHolding(() -> approveDirectly(first), () -> reject(first)).status()).isEqualTo(409);
        assertBooked(first);

        long otherSlot = createSlot(DAY.plusDays(1), "09:00", "13:00");
        long second = pendingRequest(companyA, otherSlot);
        assertThat(whileHolding(() -> approveDirectly(second), () -> cancelRequest(companyA, second)).status()).isEqualTo(409);
        assertThat(bookingStatus(second)).isEqualTo("APPROVED");
        assertThat(slotStatus(otherSlot)).isEqualTo("BOOKED");
    }

    @Test
    void anApprovalWaitsForACancellationAndIsRefused() {
        long id = pendingRequest(companyA, slotId);

        Reply approval = whileHolding(() -> bookingService.cancelRequest(companyUser, id), () -> approve(id));

        assertThat(approval.status()).isEqualTo(409);
        assertThat(bookingStatus(id)).isEqualTo("CANCELLED");
        assertThat(slotStatus(slotId)).isEqualTo("AVAILABLE");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM placement_drives", Integer.class)).isZero();
    }

    @Test
    void approveRejectAndCancelTogetherLeaveOneConsistentResult() throws Exception {
        for (int round = 0; round < 5; round++) {
            long slot = createSlot(DAY.plusDays(2 + round), "09:00", "13:00");
            long id = pendingRequest(companyA, slot);

            List<Integer> statuses = race(6, i -> () -> switch (i % 3) {
                case 0 -> approve(id).status();
                case 1 -> reject(id).status();
                default -> cancelRequest(companyA, id).status();
            });

            assertThat(statuses).containsOnlyOnce(200);
            assertThat(statuses.stream().filter(status -> status == 409)).hasSize(5);
            boolean approved = bookingStatus(id).equals("APPROVED");
            assertThat(slotStatus(slot)).isEqualTo(approved ? "BOOKED" : "AVAILABLE");
            assertThat(jdbc.queryForObject("SELECT count(*) FROM placement_drives WHERE booking_request_id = ?",
                Integer.class, id)).isEqualTo(approved ? 1 : 0);
        }
    }

    // ---------- Confirmed drives ----------

    @Test
    void aRequestForTheNewSlotWaitsForTheRescheduleAndIsRefused() {
        long driveId = confirmedDrive(companyA, slotId);
        long other = createSlot(DAY.plusDays(1), "09:00", "13:00");

        Reply request = whileHolding(
            () -> driveService.rescheduleDrive(tpoUser, driveId, new RescheduleDriveRequest(other, TODAY)),
            () -> requestSlot(companyB, other));

        assertThat(request.status()).isEqualTo(409);
        assertThat(requestSlot(companyB, slotId).status()).as("the old slot is free").isEqualTo(201);
    }

    @Test
    void aRescheduleWaitsForACancellationAndIsRefused() {
        long driveId = confirmedDrive(companyA, slotId);
        long other = createSlot(DAY.plusDays(1), "09:00", "13:00");

        Reply reschedule = whileHolding(() -> driveService.cancelDrive(tpoUser, driveId), () -> rescheduleDrive(driveId, other));

        assertThat(reschedule.status()).isEqualTo(409);
        assertThat(slotStatus(slotId)).isEqualTo("AVAILABLE");
        assertThat(slotStatus(other)).isEqualTo("AVAILABLE");
    }

    @Test
    void drivesMovingToEachOthersOrTheSameSlotNeverDeadlock() throws Exception {
        long secondSlot = createSlot(DAY.plusDays(1), "09:00", "13:00");
        long free = createSlot(DAY.plusDays(2), "09:00", "13:00");
        long first = confirmedDrive(companyA, slotId);
        long second = confirmedDrive(companyB, secondSlot);

        for (int round = 0; round < 5; round++) {
            assertThat(race(2, i -> () -> rescheduleDrive(i == 0 ? first : second, i == 0 ? secondSlot : slotId).status()))
                .as("both slots are taken").containsOnly(409);
        }

        assertThat(race(2, i -> () -> rescheduleDrive(i == 0 ? first : second, free).status()))
            .containsExactlyInAnyOrder(200, 409);
        assertThat(slotStatus(free)).isEqualTo("BOOKED");
        assertThat(jdbc.queryForObject("SELECT count(*) FROM drive_slots WHERE status = 'BOOKED'", Integer.class)).isEqualTo(2);
    }

    private void approveDirectly(long id) {
        bookingService.approve(tpoUser, id, new ApproveBookingRequest(TODAY, null));
    }

    private void assertBooked(long bookingId) {
        assertThat(bookingStatus(bookingId)).isEqualTo("APPROVED");
        assertThat(slotStatus(slotId)).isEqualTo("BOOKED");
    }
}
