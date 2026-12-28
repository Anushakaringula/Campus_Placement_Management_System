package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.dto.InterviewCounts;
import com.iiitbasar.placement.entity.Interview;
import com.iiitbasar.placement.enums.InterviewStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Limit;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

/** "join fetch" loads everything a response needs in one query, which avoids N+1 queries. */
public interface InterviewRepository
        extends JpaRepository<Interview, Long> {

    String WITH_DETAILS = """
        select i from Interview i
        join fetch i.application a
        join fetch a.job j
        join fetch j.company c
        join fetch a.student s
        join fetch s.user u
        """;

    String LATEST_FIRST = " order by i.scheduledAt desc, i.id desc";

    // count(case ...) counts only the rows that match, so one query returns both numbers.
    String COUNTS = """
        select new com.iiitbasar.placement.dto.InterviewCounts(
            count(case when i.status = com.iiitbasar.placement.enums.InterviewStatus.SCHEDULED
                        and i.scheduledAt >= :from then 1 end),
            count(case when i.status = com.iiitbasar.placement.enums.InterviewStatus.COMPLETED then 1 end))
        from Interview i
        """;


    // Company: every query includes the owner, so another company's interview is never found.

    @Query(WITH_DETAILS + " where c.user.id = :userId" + LATEST_FIRST)
    List<Interview> findAllByCompanyUser(Long userId);

    @Query(WITH_DETAILS + " where a.id = :applicationId and c.user.id = :userId" + LATEST_FIRST)
    List<Interview> findAllByApplicationAndCompanyUser(Long applicationId, Long userId);

    @Query(WITH_DETAILS + " where i.id = :id and c.user.id = :userId")
    Optional<Interview> findByCompanyUser(Long id, Long userId);

    @Query(COUNTS + " where i.application.job.company.user.id = :userId")
    InterviewCounts countForCompanyUser(Long userId, LocalDateTime from);


    // Student: every query includes the owner

    @Query(WITH_DETAILS + " where u.id = :userId" + LATEST_FIRST)
    List<Interview> findAllByStudentUser(Long userId);

    @Query(WITH_DETAILS + " where i.id = :id and u.id = :userId")
    Optional<Interview> findByStudentUser(Long id, Long userId);

    @Query(COUNTS + " where i.application.student.user.id = :userId")
    InterviewCounts countForStudentUser(Long userId, LocalDateTime from);

    /** Nearest first. Limit is turned into SQL, so only the needed row is read. */
    @Query(WITH_DETAILS + """
         where u.id = :userId and i.scheduledAt >= :from
           and i.status = com.iiitbasar.placement.enums.InterviewStatus.SCHEDULED
         order by i.scheduledAt, i.id
        """)
    List<Interview> findUpcomingByStudentUser(Long userId, LocalDateTime from, Limit limit);


    // TPO: read only

    @Query(WITH_DETAILS + LATEST_FIRST)
    List<Interview> findAllWithDetails();

    @Query(WITH_DETAILS + " where i.id = :id")
    Optional<Interview> findWithDetails(Long id);

    @Query(COUNTS)
    InterviewCounts countAll(LocalDateTime from);


    // Changes. The application row must already be locked by the same transaction.

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select i from Interview i where i.id = :id")
    Optional<Interview> findByIdForUpdate(Long id);

    /**
     * The same rule as the constraint no_overlapping_interviews, for a clear message. The student must be
     * locked. `except` is the interview that is being moved, or 0.
     */
    @Query(nativeQuery = true, value = """
        SELECT EXISTS (
            SELECT 1 FROM interviews
            WHERE student_id = :studentId AND status = 'SCHEDULED' AND id <> :except
              AND scheduled_at < :end AND scheduled_at + duration_minutes * interval '1 minute' > :start)
        """)
    boolean existsOverlap(Long studentId, LocalDateTime start, LocalDateTime end, long except);

    List<Interview> findAllByApplication_IdAndStatus(Long applicationId, InterviewStatus status);

    List<Interview> findAllByApplication_IdInAndStatusOrderById(
            Collection<Long> applicationIds, InterviewStatus status);


    // Rounds

    List<Interview> findAllByRound_IdOrderByScheduledAtAscIdAsc(Long roundId);

    boolean existsByApplication_Job_IdAndStatusNot(Long jobId, InterviewStatus status);
}
