package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.dto.ApplicationCounts;
import com.iiitbasar.placement.entity.Application;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/** "join fetch" loads everything a response needs in one query, which avoids N+1 queries. */
public interface ApplicationRepository
        extends JpaRepository<Application, Long> {

    String WITH_JOB = """
        select a from Application a
        join fetch a.job j
        join fetch j.company c
        """;

    String WITH_JOB_AND_STUDENT = WITH_JOB + """
        join fetch a.student s
        join fetch s.user u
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

    /** True once any company has selected the student. */
    @Query("""
        select count(a) > 0 from Application a
        where a.student.user.id = :userId
          and a.status = com.iiitbasar.placement.enums.ApplicationStatus.SELECTED
        """)
    boolean isPlaced(Long userId);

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

    /** Locks the application that an interview belongs to, before the interview itself. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
        select a from Application a
        where a.id = (select i.application.id from Interview i where i.id = :interviewId)
          and a.job.company.user.id = :userId
        """)
    Optional<Application> lockByInterviewAndCompanyUser(Long interviewId, Long userId);

    @Query(COUNTS + " where a.job.company.user.id = :userId")
    ApplicationCounts countForCompanyUser(Long userId);


    // TPO: read only

    @Query(WITH_JOB_AND_STUDENT + NEWEST_FIRST)
    List<Application> findAllWithDetails();

    @Query(WITH_JOB_AND_STUDENT + " where a.id = :id")
    Optional<Application> findWithDetails(Long id);

    @Query(COUNTS)
    ApplicationCounts countAll();

    /** distinct: a student selected by two companies is one placed student. */
    @Query("""
        select count(distinct a.student.id) from Application a
        where a.status = com.iiitbasar.placement.enums.ApplicationStatus.SELECTED
        """)
    long countPlacedStudents();
}
