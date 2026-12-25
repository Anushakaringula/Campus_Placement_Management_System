package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.dto.SlotCounts;
import com.iiitbasar.placement.entity.DriveSlot;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface DriveSlotRepository
        extends JpaRepository<DriveSlot, Long> {

    List<DriveSlot> findAllByOrderByStartAt();

    @Query("""
        select s from DriveSlot s
        where s.status = com.iiitbasar.placement.enums.SlotStatus.AVAILABLE
          and s.startAt > :now
        order by s.startAt
        """)
    List<DriveSlot> findBookable(LocalDateTime now);

    /** Half-open intervals: a slot that ends exactly when another starts does not overlap it. */
    @Query("""
        select s from DriveSlot s
        where s.startAt < :endAt and s.endAt > :startAt
          and (:ignoredId is null or s.id <> :ignoredId)
        order by s.startAt
        """)
    List<DriveSlot> findOverlapping(LocalDateTime startAt, LocalDateTime endAt, Long ignoredId);

    @Query("""
        select new com.iiitbasar.placement.dto.SlotCounts(
            count(case when s.status = com.iiitbasar.placement.enums.SlotStatus.AVAILABLE and s.startAt > :now then 1 end),
            count(case when s.status = com.iiitbasar.placement.enums.SlotStatus.RESERVED then 1 end),
            count(case when s.status = com.iiitbasar.placement.enums.SlotStatus.BOOKED and s.startAt > :now then 1 end),
            count(case when s.status = com.iiitbasar.placement.enums.SlotStatus.BLOCKED and s.startAt > :now then 1 end))
        from DriveSlot s
        """)
    SlotCounts countAll(LocalDateTime now);


    // Locks. SlotService explains the order.

    /**
     * Held until the transaction ends. Creating and editing slots take it first, so they run one
     * at a time and the overlap check cannot miss a slot that another request is adding.
     * The number only has to be different from any other advisory lock in this database.
     */
    @Query(value = "select 1 from pg_advisory_xact_lock(4205001)", nativeQuery = true)
    Integer lockSchedule();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from DriveSlot s where s.id = :id")
    Optional<DriveSlot> findByIdForUpdate(Long id);
}
