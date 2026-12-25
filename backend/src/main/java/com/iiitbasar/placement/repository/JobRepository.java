package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.dto.JobCounts;
import com.iiitbasar.placement.entity.Job;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

/** "join fetch" loads the company and drive with the job, which avoids N+1 queries. */
public interface JobRepository
        extends JpaRepository<Job, Long> {

    // count(case ...) counts only the rows that match, so one query returns every number.
    String COUNTS = """
        select new com.iiitbasar.placement.dto.JobCounts(
            count(j),
            count(case when j.status = com.iiitbasar.placement.enums.JobStatus.DRAFT then 1 end),
            count(case when j.status = com.iiitbasar.placement.enums.JobStatus.PUBLISHED
                        and j.applicationDeadline >= :today then 1 end),
            count(case when j.status = com.iiitbasar.placement.enums.JobStatus.PUBLISHED
                        and j.applicationDeadline < :today then 1 end),
            count(case when j.status = com.iiitbasar.placement.enums.JobStatus.CLOSED then 1 end))
        from Job j
        """;

    // Company: every query includes the owner, so another company's job is never found.

    @Query("""
        select j from Job j join fetch j.company c left join fetch j.drive
        where c.user.id = :userId
        order by j.createdAt desc, j.id desc
        """)
    List<Job> findAllOwnedBy(Long userId);

    @Query("""
        select j from Job j join fetch j.company c left join fetch j.drive
        where j.id = :id and c.user.id = :userId
        """)
    Optional<Job> findOwned(Long id, Long userId);

    // Locks the row until the transaction ends, so an edit and a publish
    // sent at the same moment cannot overwrite each other.
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select j from Job j
        where j.id = :id and j.company.user.id = :userId
        """)
    Optional<Job> findOwnedForUpdate(Long id, Long userId);

    @Query(COUNTS + " where j.company.user.id = :userId")
    JobCounts countForCompanyUser(Long userId, LocalDate today);


    // Student: published and not past the deadline (the deadline day is included).

    /** Jobs that accept applications. A job in a drive also needs the drive to be open. */
    @Query("""
        select j from Job j join fetch j.company left join fetch j.drive d
        where j.status = com.iiitbasar.placement.enums.JobStatus.PUBLISHED
          and j.applicationDeadline >= :today
          and (d.id is null
               or (d.status in (com.iiitbasar.placement.enums.DriveStatus.SCHEDULED,
                                com.iiitbasar.placement.enums.DriveStatus.ONGOING)
                   and (d.registrationDeadline is null or d.registrationDeadline >= :today)))
        order by least(j.applicationDeadline, coalesce(d.registrationDeadline, j.applicationDeadline)), j.id
        """)
    List<Job> findAllOpen(LocalDate today);

    /** Ignores the drive, so the student can still open the job and read why it is closed. */
    @Query("""
        select j from Job j join fetch j.company left join fetch j.drive
        where j.id = :id
          and j.status = com.iiitbasar.placement.enums.JobStatus.PUBLISHED
          and j.applicationDeadline >= :today
        """)
    Optional<Job> findPublished(Long id, LocalDate today);

    @Query("""
        select j from Job j join fetch j.company join fetch j.drive d
        where d.id = :driveId
          and j.status = com.iiitbasar.placement.enums.JobStatus.PUBLISHED
          and j.applicationDeadline >= :today
        order by j.applicationDeadline, j.id
        """)
    List<Job> findPublishedInDrive(Long driveId, LocalDate today);

    // Shared lock (FOR SHARE): many students can hold it at once, but an edit,
    // publish or close (findOwnedForUpdate) must wait until they finish.
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select j from Job j where j.id = :id")
    Optional<Job> findByIdForShare(Long id);


    // TPO

    @Query("""
        select j from Job j join fetch j.company left join fetch j.drive
        order by j.createdAt desc, j.id desc
        """)
    List<Job> findAllWithCompany();

    /** Every status, including drafts. The caller must check who may see the drive. */
    @Query("""
        select j from Job j join fetch j.company join fetch j.drive d
        where d.id = :driveId
        order by j.createdAt desc, j.id desc
        """)
    List<Job> findAllInDrive(Long driveId);

    @Query(COUNTS)
    JobCounts countAll(LocalDate today);
}
