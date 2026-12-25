package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.entity.DriveBookingRequest;
import com.iiitbasar.placement.enums.BookingStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/** "join fetch" loads the company with the request, which avoids N+1 queries. */
public interface DriveBookingRequestRepository
        extends JpaRepository<DriveBookingRequest, Long> {

    String WITH_COMPANY = "select b from DriveBookingRequest b join fetch b.company c";

    String NEWEST_FIRST = " order by b.requestedAt desc, b.id desc";


    // TPO

    @Query(WITH_COMPANY + NEWEST_FIRST)
    List<DriveBookingRequest> findAllWithCompany();

    @Query(WITH_COMPANY + " where b.id = :id")
    Optional<DriveBookingRequest> findWithCompany(Long id);

    @Query(WITH_COMPANY + " where b.status = :status")
    List<DriveBookingRequest> findAllByStatus(BookingStatus status);

    @Query(WITH_COMPANY + " where b.status = :status and b.slot.id = :slotId")
    Optional<DriveBookingRequest> findBySlotAndStatus(Long slotId, BookingStatus status);


    // Company: every query includes the owner, so another company's request is never found.

    @Query(WITH_COMPANY + " where c.user.id = :userId" + NEWEST_FIRST)
    List<DriveBookingRequest> findAllOwnedBy(Long userId);

    @Query(WITH_COMPANY + " where b.id = :id and c.user.id = :userId")
    Optional<DriveBookingRequest> findOwned(Long id, Long userId);

    @Query("select count(b) from DriveBookingRequest b where b.company.user.id = :userId and b.status = :status")
    long countForCompanyUser(Long userId, BookingStatus status);


    // Locks. These return only the slot id, so the request itself is read after the slot is locked.

    @Query("select b.slot.id from DriveBookingRequest b where b.id = :id")
    Optional<Long> findSlotId(Long id);

    @Query("select b.slot.id from DriveBookingRequest b where b.id = :id and b.company.user.id = :userId")
    Optional<Long> findSlotIdOwned(Long id, Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select b from DriveBookingRequest b where b.id = :id")
    Optional<DriveBookingRequest> findByIdForUpdate(Long id);
}
