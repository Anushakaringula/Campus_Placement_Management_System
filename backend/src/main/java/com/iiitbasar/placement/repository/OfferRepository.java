package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.dto.JobPlaces;
import com.iiitbasar.placement.dto.OfferCounts;
import com.iiitbasar.placement.dto.PlacementStanding;
import com.iiitbasar.placement.entity.Offer;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** Extends Repository, not JpaRepository, so there is no delete method: offers are history. */
public interface OfferRepository extends Repository<Offer, Long> {

    String WITH_DETAILS = """
        select o from Offer o
        join fetch o.application a
        join fetch a.student s
        join fetch s.user
        join fetch a.job j
        join fetch j.company c
        """;

    String NEWEST_FIRST = " order by o.id desc";

    Offer saveAndFlush(Offer offer);

    void flush();


    // Student: every query includes the owner

    @Query(WITH_DETAILS + " where s.user.id = :userId" + NEWEST_FIRST)
    List<Offer> findAllByStudentUser(Long userId);

    @Query(WITH_DETAILS + " where o.id = :id and s.user.id = :userId")
    Optional<Offer> findByStudentUser(Long id, Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Offer o where o.id = :id and o.application.student.user.id = :userId")
    Optional<Offer> lockByStudentUser(Long id, Long userId);

    @Query("""
        select count(o) from Offer o
        where o.application.student.user.id = :userId
          and o.status = com.iiitbasar.placement.enums.OfferStatus.RELEASED
          and o.acceptanceDeadline > :now
        """)
    long countPendingForStudentUser(Long userId, LocalDateTime now);


    // Placement standing, for the placement policy

    /**
     * One row for each selected student. distinct: an application with two offers is one selection.
     * The two time conditions are the same rule as Offer.statusAt().
     */
    String STANDING = """
        select new com.iiitbasar.placement.dto.PlacementStanding(
            s.user.id,
            count(distinct a.id),
            count(case when o.status = com.iiitbasar.placement.enums.OfferStatus.RELEASED
                        and o.acceptanceDeadline > :now then 1 end),
            count(case when o.status = com.iiitbasar.placement.enums.OfferStatus.ACCEPTED then 1 end),
            count(case when o.status = com.iiitbasar.placement.enums.OfferStatus.DECLINED then 1 end),
            count(case when o.status = com.iiitbasar.placement.enums.OfferStatus.EXPIRED
                         or (o.status = com.iiitbasar.placement.enums.OfferStatus.RELEASED
                             and o.acceptanceDeadline <= :now) then 1 end),
            count(case when o.status = com.iiitbasar.placement.enums.OfferStatus.REVOKED then 1 end),
            max(case when o.status = com.iiitbasar.placement.enums.OfferStatus.ACCEPTED
                     then o.annualCompensation end))
        from Application a join a.student s left join Offer o on o.application = a
        where a.status = com.iiitbasar.placement.enums.ApplicationStatus.SELECTED
        """;

    /** Empty if nobody has selected the student. */
    @Query(STANDING + " and s.user.id = :userId group by s.user.id")
    Optional<PlacementStanding> findStanding(Long userId, LocalDateTime now);

    @Query(STANDING + " group by s.user.id")
    List<PlacementStanding> findAllStandings(LocalDateTime now);


    // Company: every query includes the company that owns the job

    @Query(WITH_DETAILS + " where c.user.id = :userId" + NEWEST_FIRST)
    List<Offer> findAllByCompanyUser(Long userId);

    @Query(WITH_DETAILS + " where o.id = :id and c.user.id = :userId")
    Optional<Offer> findByCompanyUser(Long id, Long userId);

    @Query(WITH_DETAILS + " where a.id = :applicationId and c.user.id = :userId" + NEWEST_FIRST)
    List<Offer> findAllByApplicationAndCompanyUser(Long applicationId, Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Offer o where o.id = :id and o.application.job.company.user.id = :userId")
    Optional<Offer> lockByCompanyUser(Long id, Long userId);

    /** The one offer that is waiting or accepted. The application must already be locked. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select o from Offer o
        where o.application.id = :applicationId
          and o.status in (com.iiitbasar.placement.enums.OfferStatus.RELEASED,
                           com.iiitbasar.placement.enums.OfferStatus.ACCEPTED)
        """)
    Optional<Offer> lockActive(Long applicationId);

    // Places of a job. The job must already be locked, so no other offer of it can be released meanwhile.

    /** Waits for a student who is answering at this moment, so afterwards the answer is known. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select o from Offer o
        where o.application.job.id = :jobId
          and o.status = com.iiitbasar.placement.enums.OfferStatus.RELEASED
          and o.acceptanceDeadline <= :now
        order by o.id
        """)
    List<Offer> lockOverdueOfJob(Long jobId, LocalDateTime now);

    /** Jobs without such an offer are left out. The time condition is the same rule as Offer.statusAt(). */
    @Query("""
        select new com.iiitbasar.placement.dto.JobPlaces(o.application.job.id, count(o))
        from Offer o
        where o.application.job.id in :jobIds
          and (o.status = com.iiitbasar.placement.enums.OfferStatus.ACCEPTED
               or (o.status = com.iiitbasar.placement.enums.OfferStatus.RELEASED and o.acceptanceDeadline > :now))
        group by o.application.job.id
        """)
    List<JobPlaces> countUsedPlaces(Collection<Long> jobIds, LocalDateTime now);

    default long countUsedPlaces(Long jobId, LocalDateTime now) {
        return countUsedPlaces(List.of(jobId), now).stream().mapToLong(JobPlaces::used).sum();
    }

    /** Oldest first, so the last one of each application is its newest. */
    List<Offer> findAllByApplication_IdInOrderById(Collection<Long> applicationIds);


    // Background task

    /**
     * SKIP LOCKED: an offer that somebody is answering right now is left out, and looked at again in
     * the next run. So the task never waits, and a second copy of the backend takes other offers.
     */
    @Query(nativeQuery = true, value = """
        SELECT * FROM offers
        WHERE status = 'RELEASED' AND acceptance_deadline <= :now
        ORDER BY id
        LIMIT :limit
        FOR UPDATE SKIP LOCKED
        """)
    List<Offer> lockOverdue(LocalDateTime now, int limit);


    // TPO: read only

    @EntityGraph(attributePaths = {
        "application.student.user", "application.job.company"
    })
    Page<Offer> findAll(Specification<Offer> filter, Pageable page);

    @Query(WITH_DETAILS + " where o.id = :id")
    Optional<Offer> findWithDetails(Long id);

    /** The two time conditions are the same rule as Offer.statusAt(). */
    @Query("""
        select new com.iiitbasar.placement.dto.OfferCounts(
            count(o),
            count(case when o.status = com.iiitbasar.placement.enums.OfferStatus.RELEASED
                        and o.acceptanceDeadline > :now then 1 end),
            count(case when o.status = com.iiitbasar.placement.enums.OfferStatus.ACCEPTED then 1 end),
            count(case when o.status = com.iiitbasar.placement.enums.OfferStatus.DECLINED then 1 end),
            count(case when o.status = com.iiitbasar.placement.enums.OfferStatus.EXPIRED
                         or (o.status = com.iiitbasar.placement.enums.OfferStatus.RELEASED
                             and o.acceptanceDeadline <= :now) then 1 end),
            count(case when o.status = com.iiitbasar.placement.enums.OfferStatus.REVOKED then 1 end),
            count(distinct case when o.status = com.iiitbasar.placement.enums.OfferStatus.ACCEPTED
                                then a.student.id end))
        from Offer o join o.application a
        """)
    OfferCounts countAll(LocalDateTime now);
}
