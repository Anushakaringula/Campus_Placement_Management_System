package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.DriveCreateRequest;
import com.iiitbasar.placement.dto.DriveDetailsResponse;
import com.iiitbasar.placement.dto.DriveRequest;
import com.iiitbasar.placement.dto.DriveResponse;
import com.iiitbasar.placement.dto.JobResponse;
import com.iiitbasar.placement.dto.RescheduleDriveRequest;
import com.iiitbasar.placement.dto.StudentJobResponse;
import com.iiitbasar.placement.entity.Company;
import com.iiitbasar.placement.entity.DriveBookingRequest;
import com.iiitbasar.placement.entity.DriveSlot;
import com.iiitbasar.placement.entity.PlacementDrive;
import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.enums.BookingStatus;
import com.iiitbasar.placement.enums.DriveStatus;
import com.iiitbasar.placement.enums.SlotStatus;
import com.iiitbasar.placement.exception.InvalidFieldsException;
import com.iiitbasar.placement.repository.CompanyRepository;
import com.iiitbasar.placement.repository.DriveBookingRequestRepository;
import com.iiitbasar.placement.repository.PlacementDriveRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * Changing a drive locks the drive row. It never changes jobs or applications,
 * so existing applicants are kept when a drive ends or moves.
 *
 * The date and time always come from a slot. Cancelling and rescheduling also
 * lock the slot and then the booking request, and change them in the same transaction.
 */
@Service
public class PlacementDriveService {

    private final PlacementDriveRepository driveRepository;
    private final CompanyRepository companyRepository;
    private final DriveBookingRequestRepository bookingRepository;
    private final SlotService slotService;
    private final JobService jobService;
    private final EligibilityService eligibilityService;
    private final AuditService auditService;
    private final PlacementNotifier notifier;

    public PlacementDriveService(
            PlacementDriveRepository driveRepository,
            CompanyRepository companyRepository,
            DriveBookingRequestRepository bookingRepository,
            SlotService slotService,
            JobService jobService,
            EligibilityService eligibilityService,
            AuditService auditService,
            PlacementNotifier notifier) {

        this.driveRepository = driveRepository;
        this.companyRepository = companyRepository;
        this.bookingRepository = bookingRepository;
        this.slotService = slotService;
        this.jobService = jobService;
        this.eligibilityService = eligibilityService;
        this.auditService = auditService;
        this.notifier = notifier;
    }


    // TPO: userId always comes from the JWT

    @Transactional
    public DriveResponse createDrive(Long userId, DriveCreateRequest request) {

        Company company = companyRepository.findById(request.companyId())
                .orElseThrow(() ->
                    new ResponseStatusException(
                        HttpStatus.NOT_FOUND,
                        "Company not found"
                    )
                );

        PlacementDrive drive = new PlacementDrive(company);

        drive.placeIn(slotService.allocate(request.slotId(), SlotStatus.BOOKED));
        updateFields(drive, request.details());

        DriveResponse response = saveNew(userId, drive);
        notifier.driveScheduled(drive);

        return response;
    }

    /** For BookingService, which has already locked and booked the slot. */
    @Transactional(propagation = Propagation.MANDATORY)
    public DriveResponse createFromBooking(
            Long userId,
            DriveBookingRequest booking,
            LocalDate registrationDeadline,
            String venue) {

        PlacementDrive drive = new PlacementDrive(booking.getCompany(), booking);

        drive.placeIn(booking.getSlot());
        updateFields(drive, new DriveRequest(
            booking.getDriveTitle(), registrationDeadline, booking.getMode(), venue
        ));

        return saveNew(userId, drive);
    }

    private DriveResponse saveNew(Long userId, PlacementDrive drive) {

        driveRepository.saveAndFlush(drive);

        auditService.recordCreated(
            userId, AuditAction.DRIVE_CREATED, drive.getId(), auditLabel(drive), auditState(drive)
        );

        return toResponse(drive);
    }

    /** Drives by the id of the booking request they came from. */
    @Transactional(readOnly = true)
    public Map<Long, DriveResponse> getDrivesByBooking(List<Long> bookingIds) {

        return driveRepository.findAllByBookings(bookingIds)
                .stream()
                .collect(Collectors.toMap(
                    drive -> drive.getBookingRequest().getId(),
                    this::toResponse
                ));
    }

    @Transactional(readOnly = true)
    public List<DriveResponse> getAllDrives() {

        return toResponses(driveRepository.findAllWithCompany());
    }

    @Transactional(readOnly = true)
    public DriveDetailsResponse<JobResponse> getDrive(Long id) {

        return withJobs(orNotFound(driveRepository.findWithCompany(id)));
    }

    @Transactional
    public DriveResponse updateDrive(Long userId, Long id, DriveRequest request) {

        PlacementDrive drive = orNotFound(driveRepository.findByIdForUpdate(id));

        if (drive.getStatus() != DriveStatus.SCHEDULED) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Only scheduled drives can be edited"
            );
        }

        requireSlot(drive);

        AuditState before = auditState(drive);
        String previousVenue = drive.getVenue();

        updateFields(drive, request);

        auditService.recordChange(
            userId, AuditAction.DRIVE_UPDATED, id, auditLabel(drive), before, auditState(drive)
        );

        if (!Objects.equals(previousVenue, drive.getVenue())) {
            notifier.driveVenueChanged(drive, previousVenue);
        }

        return toResponse(drive);
    }

    /**
     * Moves the drive to an available slot. Its old slot becomes available, and its jobs,
     * applications and interviews stay as they are. This is also how a drive created before
     * slots existed gets its first slot.
     */
    @Transactional
    public DriveResponse rescheduleDrive(Long userId, Long id, RescheduleDriveRequest request) {

        PlacementDrive drive = orNotFound(driveRepository.findByIdForUpdate(id));

        if (drive.getStatus() != DriveStatus.SCHEDULED) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "Only scheduled drives can be rescheduled"
            );
        }

        // getId() does not load the slot, so it is read only after it is locked.
        DriveSlot slot = drive.getSlot() == null
                ? slotService.allocateToUnscheduledDrive(request.slotId())
                : slotService.move(drive.getSlot().getId(), request.slotId());

        throwIfInvalid(deadlineErrors(
            request.registrationDeadline(),
            drive.getRegistrationDeadline(),
            slot.getStartAt().toLocalDate()
        ));

        AuditState before = auditState(drive);

        drive.placeIn(slot);
        drive.setRegistrationDeadline(request.registrationDeadline());
        lockBooking(drive).ifPresent(booking -> booking.moveTo(slot));

        // Any constraint failure happens here, not after the response is built.
        driveRepository.flush();

        auditService.recordChange(
            userId, AuditAction.DRIVE_RESCHEDULED, id, auditLabel(drive), before, auditState(drive)
        );
        notifier.driveRescheduled(drive);

        return toResponse(drive);
    }

    @Transactional
    public DriveResponse startDrive(Long userId, Long id) {
        return changeStatus(userId, id, DriveStatus.ONGOING, AuditAction.DRIVE_STARTED);
    }

    @Transactional
    public DriveResponse completeDrive(Long userId, Long id) {
        return changeStatus(userId, id, DriveStatus.COMPLETED, AuditAction.DRIVE_COMPLETED);
    }

    @Transactional
    public DriveResponse cancelDrive(Long userId, Long id) {
        return changeStatus(userId, id, DriveStatus.CANCELLED, AuditAction.DRIVE_CANCELLED);
    }


    // Company: userId always comes from the JWT

    @Transactional(readOnly = true)
    public List<DriveResponse> getCompanyDrives(Long userId) {

        return toResponses(driveRepository.findAllOwnedBy(userId));
    }

    @Transactional(readOnly = true)
    public DriveDetailsResponse<JobResponse> getCompanyDrive(Long userId, Long id) {

        return withJobs(orNotFound(driveRepository.findOwned(id, userId)));
    }


    // Student

    @Transactional(readOnly = true)
    public List<DriveResponse> getStudentDrives() {

        return toResponses(driveRepository.findAllVisibleToStudents());
    }

    @Transactional(readOnly = true)
    public DriveDetailsResponse<StudentJobResponse> getStudentDrive(Long userId, Long id) {

        PlacementDrive drive = orNotFound(driveRepository.findVisibleToStudents(id));

        return new DriveDetailsResponse<>(
            toResponse(drive),
            jobService.getDriveJobsForStudent(userId, id)
        );
    }


    // Rules

    /** 404 rather than 403, so a company cannot learn which drive IDs exist. */
    private PlacementDrive orNotFound(Optional<PlacementDrive> drive) {

        return drive.orElseThrow(() ->
            new ResponseStatusException(
                HttpStatus.NOT_FOUND,
                "Placement drive not found"
            )
        );
    }

    private DriveResponse changeStatus(
            Long userId,
            Long id,
            DriveStatus next,
            AuditAction action) {

        // Waits for applications in progress. Later ones see the new status.
        PlacementDrive drive = orNotFound(driveRepository.findByIdForUpdate(id));

        if (!drive.getStatus().canMoveTo(next)) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "This drive is " + label(drive.getStatus())
                    + " and cannot be changed to " + label(next)
            );
        }

        if (next == DriveStatus.ONGOING) {
            requireSlot(drive);
        }

        DriveStatus previous = drive.getStatus();

        drive.setStatus(next);
        auditService.recordStatus(userId, action, id, auditLabel(drive), previous, next);

        // A completed drive did use its slot, so only cancelling gives it back.
        if (next == DriveStatus.CANCELLED && drive.getSlot() != null) {
            slotService.release(drive.getSlot().getId());
            lockBooking(drive).ifPresent(booking -> {
                BookingStatus previousBooking = booking.getStatus();
                booking.cancel();
                auditService.recordStatus(
                    userId, AuditAction.BOOKING_CANCELLED, booking.getId(), booking.auditLabel(),
                    previousBooking, booking.getStatus()
                );
            });
        }

        if (next == DriveStatus.CANCELLED) {
            notifier.driveCancelled(drive);
        }

        return toResponse(drive);
    }

    /** Locked after the slot. Empty if the TPO placed the drive without a request. */
    private Optional<DriveBookingRequest> lockBooking(PlacementDrive drive) {

        return drive.getBookingRequest() == null
                ? Optional.empty()
                : bookingRepository.findByIdForUpdate(drive.getBookingRequest().getId());
    }

    private void requireSlot(PlacementDrive drive) {

        if (drive.getSlot() == null) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "This drive has no time yet. Assign a slot first"
            );
        }
    }

    private String label(DriveStatus status) {
        return status.name().toLowerCase(Locale.ROOT);
    }

    private void updateFields(PlacementDrive drive, DriveRequest request) {

        String venue = TextUtils.trimToNull(request.venue());

        requireValid(drive, request, venue);

        drive.setTitle(TextUtils.trimToNull(request.title()));
        drive.setRegistrationDeadline(request.registrationDeadline());
        drive.setMode(request.mode());
        drive.setVenue(venue);
    }

    private void requireValid(PlacementDrive drive, DriveRequest request, String venue) {

        Map<String, String> errors = deadlineErrors(
            request.registrationDeadline(),
            drive.getRegistrationDeadline(),
            drive.getDriveDate()
        );

        if (request.mode().needsVenue() && venue == null) {
            errors.put("venue", "Add a venue for an offline or hybrid drive");

        } else if (!request.mode().needsVenue() && venue != null) {
            errors.put("venue", "An online drive does not have a venue");
        }

        throwIfInvalid(errors);
    }

    /** The same rule for a booking request, so a deadline that could never be approved is refused early. */
    void requireValidDeadline(LocalDate deadline, LocalDate driveDate) {
        throwIfInvalid(deadlineErrors(deadline, null, driveDate));
    }

    private Map<String, String> deadlineErrors(
            LocalDate deadline,
            LocalDate savedDeadline,
            LocalDate driveDate) {

        Map<String, String> errors = new LinkedHashMap<>();

        if (deadline.isAfter(driveDate)) {
            errors.put("registrationDeadline",
                    "The registration deadline cannot be after the drive date");

        // A deadline that is not being changed may be in the past. Otherwise the venue
        // could not be corrected after registration closes.
        } else if (!deadline.equals(savedDeadline)
                && deadline.isBefore(eligibilityService.today())) {

            errors.put("registrationDeadline",
                    "The registration deadline must be today or later");
        }

        return errors;
    }

    private void throwIfInvalid(Map<String, String> errors) {

        if (!errors.isEmpty()) {
            throw new InvalidFieldsException("Check the drive details", errors);
        }
    }


    // Audit

    private static String auditLabel(PlacementDrive drive) {
        return drive.displayName() + " (" + drive.getCompany().getCompanyName() + ")";
    }

    private static AuditState auditState(PlacementDrive drive) {

        return AuditState.of("status", drive.getStatus())
                .with("title", drive.getTitle())
                .with("startAt", drive.getStartAt())
                .with("endAt", drive.getEndAt())
                .with("registrationDeadline", drive.getRegistrationDeadline())
                .with("mode", drive.getMode())
                .with("venue", drive.getVenue());
    }


    // Convert Entity to DTO

    private DriveDetailsResponse<JobResponse> withJobs(PlacementDrive drive) {

        return new DriveDetailsResponse<>(
            toResponse(drive),
            jobService.getDriveJobs(drive.getId())
        );
    }

    private List<DriveResponse> toResponses(List<PlacementDrive> drives) {

        return drives.stream()
                .map(this::toResponse)
                .toList();
    }

    private DriveResponse toResponse(PlacementDrive drive) {

        return DriveResponse.of(drive, eligibilityService.isRegistrationOpen(drive));
    }
}
