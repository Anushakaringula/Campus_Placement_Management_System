package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.ApproveBookingRequest;
import com.iiitbasar.placement.dto.BookingRequest;
import com.iiitbasar.placement.dto.BookingResponse;
import com.iiitbasar.placement.dto.DriveResponse;
import com.iiitbasar.placement.entity.Company;
import com.iiitbasar.placement.entity.DriveBookingRequest;
import com.iiitbasar.placement.entity.DriveSlot;
import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.enums.BookingStatus;
import com.iiitbasar.placement.enums.SlotStatus;
import com.iiitbasar.placement.repository.DriveBookingRequestRepository;
import com.iiitbasar.placement.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Companies ask for slots and the TPO decides. Every change locks the slot first and the request
 * second, so approving, rejecting and cancelling the same request run one after the other.
 */
@Service
public class BookingService {

    private final DriveBookingRequestRepository bookingRepository;
    private final UserRepository userRepository;
    private final SlotService slotService;
    private final PlacementDriveService driveService;
    private final CompanyService companyService;
    private final AuditService auditService;
    private final PlacementNotifier notifier;
    private final Clock clock;

    public BookingService(
            DriveBookingRequestRepository bookingRepository,
            UserRepository userRepository,
            SlotService slotService,
            PlacementDriveService driveService,
            CompanyService companyService,
            AuditService auditService,
            PlacementNotifier notifier,
            Clock clock) {

        this.bookingRepository = bookingRepository;
        this.userRepository = userRepository;
        this.slotService = slotService;
        this.driveService = driveService;
        this.companyService = companyService;
        this.auditService = auditService;
        this.notifier = notifier;
        this.clock = clock;
    }


    // Company: userId always comes from the JWT

    @Transactional
    public BookingResponse requestSlot(Long userId, BookingRequest request) {

        Company company = companyService.findByUserId(userId);
        DriveSlot slot = slotService.allocate(request.slotId(), SlotStatus.RESERVED);

        driveService.requireValidDeadline(
            request.registrationDeadline(), slot.getStartAt().toLocalDate()
        );

        DriveBookingRequest booking = bookingRepository.saveAndFlush(
            new DriveBookingRequest(company, slot, request, now())
        );

        auditService.recordCreated(
            userId, AuditAction.BOOKING_REQUESTED, booking.getId(), booking.auditLabel(),
            AuditState.of("status", booking.getStatus())
                .with("startAt", booking.getRequestedStartAt())
                .with("endAt", booking.getRequestedEndAt())
                .with("mode", booking.getMode())
                .with("expectedParticipants", booking.getExpectedParticipants())
                .with("registrationDeadline", booking.getRegistrationDeadline())
        );
        notifier.slotRequested(booking);

        return toResponse(booking);
    }

    @Transactional
    public BookingResponse cancelRequest(Long userId, Long id) {

        DriveBookingRequest booking = lockPending(
            id, bookingRepository.findSlotIdOwned(id, userId), BookingStatus.CANCELLED
        );

        booking.cancel();
        slotService.release(booking.getSlot().getId());

        auditService.recordStatus(
            userId, AuditAction.BOOKING_CANCELLED, id, booking.auditLabel(),
            BookingStatus.PENDING, booking.getStatus()
        );
        notifier.slotRequestWithdrawn(booking);

        return toResponse(booking);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getCompanyRequests(Long userId) {

        return toResponses(bookingRepository.findAllOwnedBy(userId));
    }

    @Transactional(readOnly = true)
    public BookingResponse getCompanyRequest(Long userId, Long id) {

        return toResponse(orNotFound(bookingRepository.findOwned(id, userId)));
    }


    // TPO

    /** The request, the slot and the new drive are saved together, or not at all. */
    @Transactional
    public BookingResponse approve(Long userId, Long id, ApproveBookingRequest request) {

        DriveBookingRequest booking = lockPending(
            id, bookingRepository.findSlotId(id), BookingStatus.APPROVED
        );
        DriveSlot slot = booking.getSlot();

        slotService.requireNotStarted(slot);

        booking.review(BookingStatus.APPROVED, null, userRepository.getReferenceById(userId), now());
        slot.changeStatus(SlotStatus.BOOKED, null, now());

        DriveResponse drive = driveService.createFromBooking(
            userId, booking, request.registrationDeadline(), request.venue()
        );

        auditService.recordChange(
            userId, AuditAction.BOOKING_APPROVED, id, booking.auditLabel(),
            AuditState.of("status", BookingStatus.PENDING),
            AuditState.of("status", booking.getStatus()).with("driveId", drive.id())
        );
        notifier.bookingApproved(booking);

        return BookingResponse.of(booking, now(), drive);
    }

    @Transactional
    public BookingResponse reject(Long userId, Long id, String reason) {

        DriveBookingRequest booking = lockPending(
            id, bookingRepository.findSlotId(id), BookingStatus.REJECTED
        );

        booking.review(
            BookingStatus.REJECTED, reason.trim(), userRepository.getReferenceById(userId), now()
        );
        slotService.release(booking.getSlot().getId());

        auditService.recordChange(
            userId, AuditAction.BOOKING_REJECTED, id, booking.auditLabel(),
            AuditState.of("status", BookingStatus.PENDING),
            AuditState.of("status", booking.getStatus()).with("reason", booking.getRejectionReason())
        );
        notifier.bookingRejected(booking);

        return toResponse(booking);
    }

    @Transactional(readOnly = true)
    public List<BookingResponse> getAllRequests() {

        return toResponses(bookingRepository.findAllWithCompany());
    }

    @Transactional(readOnly = true)
    public BookingResponse getRequest(Long id) {

        return toResponse(orNotFound(bookingRepository.findWithCompany(id)));
    }


    // Rules

    /**
     * Locks the slot, then the request. The request is read only after both locks, and the slot
     * of a pending request never changes, so the locked slot is the right one.
     */
    private DriveBookingRequest lockPending(Long id, Optional<Long> slotId, BookingStatus next) {

        slotService.lock(slotId.orElseThrow(this::notFound));

        DriveBookingRequest booking = orNotFound(bookingRepository.findByIdForUpdate(id));

        // An approved request is cancelled only together with its drive.
        if (booking.getStatus() != BookingStatus.PENDING) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "This request is " + label(booking.getStatus())
                    + " and cannot be changed to " + label(next)
            );
        }

        return booking;
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private String label(BookingStatus status) {
        return status.name().toLowerCase(Locale.ROOT);
    }

    /** 404 rather than 403, so a company cannot learn which request IDs exist. */
    private DriveBookingRequest orNotFound(Optional<DriveBookingRequest> booking) {
        return booking.orElseThrow(this::notFound);
    }

    private ResponseStatusException notFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Booking request not found");
    }


    // Convert Entity to DTO

    private BookingResponse toResponse(DriveBookingRequest booking) {
        return toResponses(List.of(booking)).getFirst();
    }

    private List<BookingResponse> toResponses(List<DriveBookingRequest> bookings) {

        Map<Long, DriveResponse> drives = driveService.getDrivesByBooking(
            bookings.stream().map(DriveBookingRequest::getId).toList()
        );

        return bookings.stream()
                .map(booking -> BookingResponse.of(booking, now(), drives.get(booking.getId())))
                .toList();
    }
}
