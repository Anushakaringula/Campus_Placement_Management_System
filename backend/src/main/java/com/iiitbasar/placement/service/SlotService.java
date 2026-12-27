package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.AvailableSlotResponse;
import com.iiitbasar.placement.dto.SlotRequest;
import com.iiitbasar.placement.dto.SlotResponse;
import com.iiitbasar.placement.entity.DriveBookingRequest;
import com.iiitbasar.placement.entity.DriveSlot;
import com.iiitbasar.placement.entity.PlacementDrive;
import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.enums.BookingStatus;
import com.iiitbasar.placement.enums.SlotStatus;
import com.iiitbasar.placement.exception.InvalidFieldsException;
import com.iiitbasar.placement.repository.DriveBookingRequestRepository;
import com.iiitbasar.placement.repository.DriveSlotRepository;
import com.iiitbasar.placement.repository.PlacementDriveRepository;
import com.iiitbasar.placement.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.iiitbasar.placement.service.DisplayTime.DATE;
import static com.iiitbasar.placement.service.DisplayTime.TIME;

/**
 * The institute's schedule. Every drive gets its time here, through allocate().
 *
 * Locking rules:
 * - Creating or editing a slot takes the schedule lock first, so overlaps are checked one
 *   request at a time. The database constraint is the final guard.
 * - Every use or status change of a slot locks its row. So two companies asking for the same
 *   slot run one after the other, and the second sees that it is taken.
 * - The order is always drive, schedule, slot, booking request. Two slots are locked by id.
 */
@Service
public class SlotService {

    private final DriveSlotRepository slotRepository;
    private final DriveBookingRequestRepository bookingRepository;
    private final PlacementDriveRepository driveRepository;
    private final UserRepository userRepository;
    private final AuditService auditService;
    private final Clock clock;

    public SlotService(
            DriveSlotRepository slotRepository,
            DriveBookingRequestRepository bookingRepository,
            PlacementDriveRepository driveRepository,
            UserRepository userRepository,
            AuditService auditService,
            Clock clock) {

        this.slotRepository = slotRepository;
        this.bookingRepository = bookingRepository;
        this.driveRepository = driveRepository;
        this.userRepository = userRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    // TPO

    @Transactional
    public SlotResponse createSlot(Long userId, SlotRequest request) {

        slotRepository.lockSchedule();

        DriveSlot slot = new DriveSlot(userRepository.getReferenceById(userId), now());

        updateTimes(slot, request);
        slotRepository.saveAndFlush(slot);

        auditService.recordCreated(
            userId, AuditAction.SLOT_CREATED, slot.getId(), auditLabel(slot), auditState(slot)
        );

        return toResponse(slot);
    }

    @Transactional
    public SlotResponse updateSlot(Long userId, Long id, SlotRequest request) {

        slotRepository.lockSchedule();

        DriveSlot slot = lock(id);

        if (slot.getStatus() != SlotStatus.AVAILABLE) {
            throw conflict("Only available slots can be edited. This slot is " + label(slot.getStatus()));
        }

        AuditState before = auditState(slot);

        updateTimes(slot, request);
        slotRepository.saveAndFlush(slot);

        auditService.recordChange(
            userId, AuditAction.SLOT_UPDATED, id, auditLabel(slot), before, auditState(slot)
        );

        return toResponse(slot);
    }

    @Transactional
    public SlotResponse blockSlot(Long userId, Long id, String reason) {

        DriveSlot slot = lock(id);

        requireMove(slot, SlotStatus.BLOCKED);

        AuditState before = auditState(slot);

        slot.changeStatus(SlotStatus.BLOCKED, reason.trim(), now());

        auditService.recordChange(
            userId, AuditAction.SLOT_BLOCKED, id, auditLabel(slot), before, auditState(slot)
        );

        return toResponse(slot);
    }

    @Transactional
    public SlotResponse unblockSlot(Long userId, Long id) {

        DriveSlot slot = lock(id);

        if (slot.getStatus() != SlotStatus.BLOCKED) {
            throw conflict("This slot is " + label(slot.getStatus()) + ", not blocked");
        }

        requireNotStarted(slot);

        AuditState before = auditState(slot);

        slot.changeStatus(SlotStatus.AVAILABLE, null, now());

        auditService.recordChange(
            userId, AuditAction.SLOT_UNBLOCKED, id, auditLabel(slot), before, auditState(slot)
        );

        return toResponse(slot);
    }

    @Transactional(readOnly = true)
    public List<SlotResponse> getAllSlots() {

        // Loaded once each, instead of one query per slot.
        Map<Long, DriveBookingRequest> pending = bookingRepository
                .findAllByStatus(BookingStatus.PENDING)
                .stream()
                .collect(Collectors.toMap(booking -> booking.getSlot().getId(), Function.identity()));

        Map<Long, PlacementDrive> drives = driveRepository
                .findAllHoldingSlots()
                .stream()
                .collect(Collectors.toMap(drive -> drive.getSlot().getId(), Function.identity()));

        LocalDateTime now = now();

        return slotRepository.findAllByOrderByStartAt()
                .stream()
                .map(slot -> SlotResponse.of(
                    slot, now, pending.get(slot.getId()), drives.get(slot.getId())
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public SlotResponse getSlot(Long id) {

        return toResponse(orNotFound(slotRepository.findById(id)));
    }

    // Company

    @Transactional(readOnly = true)
    public List<AvailableSlotResponse> getBookableSlots() {

        Set<LocalDate> heldDates = driveRepository.findDatesHeldWithoutSlot();

        return slotRepository.findBookable(now())
                .stream()
                .filter(slot -> !heldDates.contains(slot.getStartAt().toLocalDate()))
                .map(slot -> new AvailableSlotResponse(
                    slot.getId(), slot.getStartAt(), slot.getEndAt()
                ))
                .toList();
    }

    // For PlacementDriveService and BookingService. MANDATORY: the caller's transaction also
    // saves the drive or request, so the slot can never change alone.

    /** Locks the slot, checks that it can be used and marks it RESERVED or BOOKED. */
    @Transactional(propagation = Propagation.MANDATORY)
    public DriveSlot allocate(Long id, SlotStatus next) {

        DriveSlot slot = lock(id);

        requireNotHeld(slot);

        return take(slot, next);
    }

    /**
     * Gives a drive created before slots existed its first slot. Other drives like it on the same
     * date do not matter here, because each of them also has to take a slot of its own.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public DriveSlot allocateToUnscheduledDrive(Long id) {

        return take(lock(id), SlotStatus.BOOKED);
    }

    /** Books the new slot and releases the old one. Locks both in id order. */
    @Transactional(propagation = Propagation.MANDATORY)
    public DriveSlot move(Long oldId, Long newId) {

        if (oldId < newId) {
            lock(oldId);
        }

        DriveSlot slot = allocate(newId, SlotStatus.BOOKED);

        release(oldId);

        return slot;
    }

    /** The slot can be booked again, unless it has already started. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void release(Long id) {
        lock(id).changeStatus(SlotStatus.AVAILABLE, null, now());
    }

    @Transactional(propagation = Propagation.MANDATORY)
    public DriveSlot lock(Long id) {
        return orNotFound(slotRepository.findByIdForUpdate(id));
    }

    void requireNotStarted(DriveSlot slot) {

        if (slot.hasStarted(now())) {
            throw conflict("This slot has already started");
        }
    }

    // Rules

    private DriveSlot take(DriveSlot slot, SlotStatus next) {

        if (slot.getStatus() != SlotStatus.AVAILABLE) {
            throw conflict("This slot is no longer available. Choose another slot");
        }

        requireNotStarted(slot);
        slot.changeStatus(next, null, now());

        return slot;
    }

    /**
     * An older active drive without a slot could take place at any time that day. No new drive
     * can become one of these, so this needs no lock.
     */
    private void requireNotHeld(DriveSlot slot) {

        LocalDate date = slot.getStartAt().toLocalDate();

        if (driveRepository.findDatesHeldWithoutSlot().contains(date)) {
            throw conflict("Another drive on " + DATE.format(date)
                    + " has no time yet, so this date cannot be booked");
        }
    }

    private void requireMove(DriveSlot slot, SlotStatus next) {

        if (!slot.getStatus().canMoveTo(next)) {
            throw conflict("This slot is " + label(slot.getStatus())
                    + " and cannot be changed to " + label(next));
        }
    }

    private void updateTimes(DriveSlot slot, SlotRequest request) {

        LocalDateTime startAt = request.startAt().truncatedTo(ChronoUnit.MINUTES);
        LocalDateTime endAt = request.endAt().truncatedTo(ChronoUnit.MINUTES);

        requireValid(startAt, endAt);
        requireNoOverlap(slot, startAt, endAt);

        slot.reschedule(startAt, endAt, TextUtils.trimToNull(request.notes()), now());
    }

    private void requireValid(LocalDateTime startAt, LocalDateTime endAt) {

        Map<String, String> errors = new LinkedHashMap<>();

        if (!startAt.isAfter(now())) {
            errors.put("startAt", "The slot must start in the future");
        }

        if (!endAt.isAfter(startAt)) {
            errors.put("endAt", "The end time must be after the start time");

        } else if (!endAt.toLocalDate().equals(startAt.toLocalDate())) {
            errors.put("endAt", "The slot must end on the same day");
        }

        if (!errors.isEmpty()) {
            throw new InvalidFieldsException("Check the slot details", errors);
        }
    }

    /** Safe only while the schedule lock is held. */
    private void requireNoOverlap(DriveSlot slot, LocalDateTime startAt, LocalDateTime endAt) {

        slotRepository.findOverlapping(startAt, endAt, slot.getId())
                .stream()
                .findFirst()
                .ifPresent(other -> {
                    throw conflict("This time overlaps the slot on "
                            + DATE.format(other.getStartAt()) + " from "
                            + TIME.format(other.getStartAt()) + " to "
                            + TIME.format(other.getEndAt()));
                });
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private String label(SlotStatus status) {
        return status.name().toLowerCase(Locale.ROOT);
    }

    private DriveSlot orNotFound(Optional<DriveSlot> slot) {

        return slot.orElseThrow(() ->
            new ResponseStatusException(HttpStatus.NOT_FOUND, "Slot not found")
        );
    }

    private ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }

    // Audit. Reserving, booking and releasing a slot are part of a booking or drive action,
    // so they are recorded there and not a second time here.

    private static String auditLabel(DriveSlot slot) {
        return DATE.format(slot.getStartAt()) + ", " + TIME.format(slot.getStartAt())
                + " to " + TIME.format(slot.getEndAt());
    }

    private static AuditState auditState(DriveSlot slot) {

        return AuditState.of("status", slot.getStatus())
                .with("startAt", slot.getStartAt())
                .with("endAt", slot.getEndAt())
                .with("notes", slot.getNotes())
                .with("blockReason", slot.getBlockReason());
    }

    // Convert Entity to DTO

    private SlotResponse toResponse(DriveSlot slot) {

        return SlotResponse.of(
            slot,
            now(),
            bookingRepository.findBySlotAndStatus(slot.getId(), BookingStatus.PENDING).orElse(null),
            driveRepository.findHoldingSlot(slot.getId()).orElse(null)
        );
    }
}
