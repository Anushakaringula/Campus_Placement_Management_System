package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.dto.DriveCounts;
import com.iiitbasar.placement.entity.PlacementDrive;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** "join fetch" loads the company with the drive, which avoids N+1 queries. */
public interface PlacementDriveRepository
        extends JpaRepository<PlacementDrive, Long> {

    String WITH_COMPANY = "select d from PlacementDrive d join fetch d.company c";

    String NEWEST_FIRST = " order by d.driveDate desc, d.startAt desc, d.id desc";

    /** Students see only drives that have not ended. */
    String VISIBLE_TO_STUDENTS = """
         d.status in (com.iiitbasar.placement.enums.DriveStatus.SCHEDULED,
                      com.iiitbasar.placement.enums.DriveStatus.ONGOING)
        """;

    String NOT_CANCELLED = "d.status <> com.iiitbasar.placement.enums.DriveStatus.CANCELLED";

    // count(case ...) counts only the rows that match, so one query returns every number.
    String COUNTS = """
        select new com.iiitbasar.placement.dto.DriveCounts(
            count(d),
            count(case when d.status = com.iiitbasar.placement.enums.DriveStatus.SCHEDULED then 1 end),
            count(case when d.status = com.iiitbasar.placement.enums.DriveStatus.ONGOING then 1 end),
            count(case when d.status = com.iiitbasar.placement.enums.DriveStatus.COMPLETED then 1 end),
            count(case when d.status = com.iiitbasar.placement.enums.DriveStatus.CANCELLED then 1 end))
        from PlacementDrive d
        """;


    // TPO

    @Query(WITH_COMPANY + NEWEST_FIRST)
    List<PlacementDrive> findAllWithCompany();

    @Query(WITH_COMPANY + " where d.id = :id")
    Optional<PlacementDrive> findWithCompany(Long id);

    @Query(COUNTS)
    DriveCounts countAll();


    // Company: every query includes the owner, so another company's drive is never found.

    @Query(WITH_COMPANY + " where c.user.id = :userId" + NEWEST_FIRST)
    List<PlacementDrive> findAllOwnedBy(Long userId);

    @Query(WITH_COMPANY + " where d.id = :id and c.user.id = :userId")
    Optional<PlacementDrive> findOwned(Long id, Long userId);

    @Query(COUNTS + " where d.company.user.id = :userId")
    DriveCounts countForCompanyUser(Long userId);


    // Student: nearest drive first

    @Query(WITH_COMPANY + " where " + VISIBLE_TO_STUDENTS + " order by d.driveDate, d.startAt, d.id")
    List<PlacementDrive> findAllVisibleToStudents();

    @Query(WITH_COMPANY + " where d.id = :id and " + VISIBLE_TO_STUDENTS)
    Optional<PlacementDrive> findVisibleToStudents(Long id);


    // Schedule

    /** Every drive that still uses its slot. Only a cancelled drive has given it back. */
    @Query(WITH_COMPANY + " where d.slot is not null and " + NOT_CANCELLED)
    List<PlacementDrive> findAllHoldingSlots();

    @Query(WITH_COMPANY + " where d.slot.id = :slotId and " + NOT_CANCELLED)
    Optional<PlacementDrive> findHoldingSlot(Long slotId);

    @Query(WITH_COMPANY + " where d.bookingRequest.id in :bookingIds")
    List<PlacementDrive> findAllByBookings(Collection<Long> bookingIds);

    /** Dates of active drives created before slots existed. The database refuses new ones. */
    @Query("select distinct d.driveDate from PlacementDrive d where d.slot is null and " + VISIBLE_TO_STUDENTS)
    Set<LocalDate> findDatesHeldWithoutSlot();


    // Locks. The order across tables is always policy, student, job, drive, schedule, slot,
    // booking request, application, interview, offer, user.

    /** Exclusive: edits and status changes of one drive run one after the other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select d from PlacementDrive d where d.id = :id")
    Optional<PlacementDrive> findByIdForUpdate(Long id);

    /**
     * Shared: students applying, and companies using the drive for a job, do not
     * block each other, but cancelling or editing the drive has to wait for them.
     */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select d from PlacementDrive d where d.id = :id")
    Optional<PlacementDrive> findByIdForShare(Long id);
}
