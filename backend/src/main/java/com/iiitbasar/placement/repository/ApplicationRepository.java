package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.dto.ApplicationCounts;
import com.iiitbasar.placement.dto.JobProgress;
import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.enums.ApplicationStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

/** "join fetch" loads everything a response needs in one query, which avoids N+1 queries. */
public interface ApplicationRepository
        extends JpaRepository<Application, Long> {

    String WITH_JOB = """
        select a from Application a
        join fetch a.job j
        join fetch j.company c
        left join fetch a.resume
        """;

    String WITH_JOB_AND_STUDENT = WITH_JOB + """
        join fetch a.student s
        join fetch s.user u
        left join fetch s.standardBranch
        left join fetch a.rejectedBy
        """;

    String NEWEST_FIRST = " order by a.appliedAt desc, a.id desc";

    // count(case ...) counts only the rows that match, so one query returns every number.
    String COUNTS = """
        select new com.iiitbasar.placement.dto.ApplicationCounts(
            count(a),
            count(case when a.status = com.iiitbasar.placement.enums.ApplicationStatus.APPLIED then 1 end),
            count(case when a.status = com.iiitbasar.placement.enums.ApplicationStatus.SHORTLISTED then 1 end),
            count(case when a.status = com.iiitbasar.placement.enums.ApplicationStatus.SELECTED then 1 end),
            count(case when a.status = com.iiitbasar.placement.enums.ApplicationStatus.REJECTED then 1 end),
            count(case when a.status = com.iiitbasar.placement.enums.ApplicationStatus.WITHDRAWN then 1 end))
        from Application a
        """;


    // Student: every query includes the owner

    boolean existsByStudent_IdAndJob_Id(Long studentId, Long jobId);

    @Query(WITH_JOB + " where a.student.user.id = :userId" + NEWEST_FIRST)
    List<Application> findAllByStudentUser(Long userId);

    @Query(WITH_JOB + " where a.id = :id and a.student.user.id = :userId")
    Optional<Application> findByStudentUser(Long id, Long userId);

    @Query("select a from Application a where a.job.id = :jobId and a.student.user.id = :userId")
    Optional<Application> findForJobByStudentUser(Long jobId, Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Application a where a.id = :id and a.student.user.id = :userId")
    Optional<Application> lockByStudentUser(Long id, Long userId);

    @Query(COUNTS + " where a.student.user.id = :userId")
    ApplicationCounts countForStudentUser(Long userId);


    // Company: every query includes the company that owns the job

    @Query(WITH_JOB_AND_STUDENT + " where c.user.id = :userId" + NEWEST_FIRST)
    List<Application> findAllByCompanyUser(Long userId);

    @Query(WITH_JOB_AND_STUDENT + " where j.id = :jobId and c.user.id = :userId" + NEWEST_FIRST)
    List<Application> findAllByJobAndCompanyUser(Long jobId, Long userId);

    @Query(WITH_JOB_AND_STUDENT + " where a.id = :id and c.user.id = :userId")
    Optional<Application> findByCompanyUser(Long id, Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Application a where a.id = :id and a.job.company.user.id = :userId")
    Optional<Application> lockByCompanyUser(Long id, Long userId);

    /** Only the id, so that the student can be locked before the application is read. */
    @Query("select a.student.id from Application a where a.id = :id and a.job.company.user.id = :userId")
    Optional<Long> findStudentIdByCompanyUser(Long id, Long userId);

    /** The same for several applications of one job. */
    @Query("""
        select a.student.id from Application a
        where a.id in :ids and a.job.id = :jobId and a.job.company.user.id = :userId
        """)
    Set<Long> findStudentIdsByJobAndCompanyUser(Collection<Long> ids, Long jobId, Long userId);

    /** Locks the application that an interview belongs to, before the interview itself. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select a from Application a
        where a.id = (select i.application.id from Interview i where i.id = :interviewId)
          and a.job.company.user.id = :userId
        """)
    Optional<Application> lockByInterviewAndCompanyUser(Long interviewId, Long userId);

    // Only the job's id, so that the job can be locked before the application is read.

    @Query("select a.job.id from Application a where a.id = :id and a.job.company.user.id = :userId")
    Optional<Long> findJobIdByCompanyUser(Long id, Long userId);

    @Query("""
        select i.application.job.id from Interview i
        where i.id = :interviewId and i.application.job.company.user.id = :userId
        """)
    Optional<Long> findJobIdByInterviewAndCompanyUser(Long interviewId, Long userId);

    /** To lock the student before the job. */
    @Query("""
        select i.application.student.id from Interview i
        where i.id = :interviewId and i.application.job.company.user.id = :userId
        """)
    Optional<Long> findStudentIdByInterviewAndCompanyUser(Long interviewId, Long userId);

    @Query(COUNTS + " where a.job.company.user.id = :userId")
    ApplicationCounts countForCompanyUser(Long userId);


    // Recruitment rounds. The job row must already be locked by the same transaction.
    // Several applications are always locked in the order of their ids, so two transactions
    // cannot each hold a row that the other one needs.

    /** Shortlisted, and passed every mandatory round before this one. */
    String ELIGIBLE_FOR_ROUND = """
         from Application a
        where a.job.id = :jobId
          and a.status = com.iiitbasar.placement.enums.ApplicationStatus.SHORTLISTED
          and not exists (
              select 1 from RecruitmentRound r
              where r.sequenceNumber < :sequence and""" + RecruitmentRoundRepository.NOT_PASSED + ")";

    /** Those of the given applications that still have to pass a mandatory round. */
    @Query("select a.id from Application a where a.id in :ids and exists (select 1 from RecruitmentRound r where"
        + RecruitmentRoundRepository.NOT_PASSED + ")")
    Set<Long> findNotReadyToSelect(Collection<Long> ids);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a" + ELIGIBLE_FOR_ROUND + " order by a.id")
    List<Application> lockEligibleForRound(Long jobId, int sequence);

    @Query("select count(a)" + ELIGIBLE_FOR_ROUND)
    long countEligibleForRound(Long jobId, int sequence);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select a from Application a
        where a.id in (select x.application.id from RoundResult x where x.round.id = :roundId)
        order by a.id
        """)
    List<Application> lockAllInRound(Long roundId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from Application a where a.job.id = :jobId and a.id in :ids order by a.id")
    List<Application> lockAllInJob(Long jobId, Collection<Long> ids);

    /** Loads the students of applications that were locked just before, in one query. */
    @Query("select a from Application a join fetch a.student s join fetch s.user where a.id in :ids")
    List<Application> findAllWithStudents(Collection<Long> ids);

    /** Candidates whose application has not ended. */
    @Query("""
        select a from RoundResult x join x.application a join fetch a.student s join fetch s.user
        where x.round.id = :roundId
          and a.status = com.iiitbasar.placement.enums.ApplicationStatus.SHORTLISTED
        """)
    List<Application> findActiveInRound(Long roundId);

    @Query("select a from Application a join fetch a.student s join fetch s.user where a.job.id = :jobId and a.status = :status")
    List<Application> findAllByJob_IdAndStatus(Long jobId, ApplicationStatus status);

    boolean existsByJob_IdAndStatus(Long jobId, ApplicationStatus status);


    /** For notifications about a drive. distinct: one student can apply for several of its jobs. */
    @Query("""
        select distinct a.student.user.id from Application a
        where a.job.drive.id = :driveId and a.status in :statuses
        """)
    List<Long> findUserIdsInDrive(Long driveId, Collection<ApplicationStatus> statuses);


    // TPO: read only

    @Query(WITH_JOB_AND_STUDENT + NEWEST_FIRST)
    List<Application> findAllWithDetails();

    @Query(WITH_JOB_AND_STUDENT + " where a.id = :id")
    Optional<Application> findWithDetails(Long id);

    @Query(COUNTS)
    ApplicationCounts countAll();

    @Query(COUNTS + " where a.job.id = :jobId")
    ApplicationCounts countForJob(Long jobId);

    @Query("""
        select new com.iiitbasar.placement.dto.JobProgress(
            a.job.id,
            count(a),
            count(case when a.status = com.iiitbasar.placement.enums.ApplicationStatus.APPLIED then 1 end),
            count(case when a.status = com.iiitbasar.placement.enums.ApplicationStatus.SHORTLISTED then 1 end),
            count(case when a.status = com.iiitbasar.placement.enums.ApplicationStatus.SELECTED then 1 end),
            count(case when a.status = com.iiitbasar.placement.enums.ApplicationStatus.REJECTED then 1 end),
            count(case when a.status = com.iiitbasar.placement.enums.ApplicationStatus.WITHDRAWN then 1 end))
        from Application a
        where exists (select 1 from RecruitmentRound r where r.job = a.job)
        group by a.job.id
        """)
    List<JobProgress> countByJobWithRounds();

    /** distinct: a student selected by two companies is one student. */
    @Query("""
        select count(distinct a.student.id) from Application a
        where a.status = com.iiitbasar.placement.enums.ApplicationStatus.SELECTED
        """)
    long countSelectedStudents();
}
