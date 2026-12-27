package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.dto.BranchCount;
import com.iiitbasar.placement.dto.VerificationCounts;
import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.enums.VerificationStatus;
import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface StudentRepository
        extends JpaRepository<Student, Long> {

    Optional<Student> findByUser_Id(Long userId);

    boolean existsByUser_Id(Long userId);

    boolean existsByRollNumber(String rollNumber);

    boolean existsByRollNumberAndIdNot(
        String rollNumber,
        Long id
    );

    /** In upper case, as they are compared. */
    @Query("select upper(s.rollNumber) from Student s where upper(s.rollNumber) in :rollNumbers")
    Set<String> findExistingRollNumbers(Collection<String> rollNumbers);

    /**
     * Makes student imports run one after the other until the transaction ends. Without it, two imports with
     * the same students in a different order could each wait for a row of the other. The number only names the lock.
     */
    @Query(value = "select cast(pg_advisory_xact_lock(10001) as text)", nativeQuery = true)
    String lockImports();

    // Loads the user, reviewer and branch names in the same query as the students.
    @EntityGraph(attributePaths = {"user", "reviewedBy", "standardBranch"})
    List<Student> findAllByOrderByIdAsc();


    /**
     * Everyone whose profile can be used to apply, with everything the eligibility rules read, in one query.
     * readOnly: Hibernate does not check these students for changes when the transaction commits.
     */
    @QueryHints(@QueryHint(name = "org.hibernate.readOnly", value = "true"))
    @Query("""
        select s from Student s
        join fetch s.user
        left join fetch s.standardBranch
        left join fetch s.skills
        where s.verificationStatus in :statuses
        """)
    List<Student> findAllForEligibility(Collection<VerificationStatus> statuses);


    // Who is affected by a change of the placement policy

    /** Only selected students can be placed or have offers. */
    @Query("""
        select distinct a.student.user.id from Application a
        where a.status = com.iiitbasar.placement.enums.ApplicationStatus.SELECTED
        """)
    List<Long> findUserIdsOfSelected();

    @Query("""
        select s.user.id from Student s
        where s.verificationStatus = com.iiitbasar.placement.enums.VerificationStatus.PENDING
        """)
    List<Long> findUserIdsWaitingForReview();

    @Query("select distinct s.graduationYear from Student s where s.graduationYear is not null")
    Set<Integer> findGraduationYears();

    @Query("select s.user.id from Student s where s.graduationYear in :years")
    List<Long> findUserIdsByGraduationYears(Collection<Integer> years);


    // Exclusive locks: a student's edit and a TPO's decision run one after the other.

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Student s where s.user.id = :userId")
    Optional<Student> findByUserIdForUpdate(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Student s where s.id = :id")
    Optional<Student> findByIdForUpdate(Long id);

    /** Always in the order of the ids, so two transactions cannot wait for each other. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Student s where s.id in :ids order by s.id")
    List<Student> lockAll(Collection<Long> ids);

    // Shared lock: the profile cannot change while its owner is applying for a job.
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select s from Student s where s.user.id = :userId")
    Optional<Student> findByUserIdForShare(Long userId);


    @Query("""
        select new com.iiitbasar.placement.dto.VerificationCounts(
            count(case when s.verificationStatus = com.iiitbasar.placement.enums.VerificationStatus.PENDING then 1 end),
            count(case when s.verificationStatus = com.iiitbasar.placement.enums.VerificationStatus.VERIFIED then 1 end),
            count(case when s.verificationStatus = com.iiitbasar.placement.enums.VerificationStatus.REJECTED then 1 end))
        from Student s
        """)
    VerificationCounts countByVerification();

    /** By standard code. An older profile without one is counted under its own text. */
    @Query("""
        select new com.iiitbasar.placement.dto.BranchCount(coalesce(b.code, upper(s.branch)), count(s))
        from Student s left join s.standardBranch b
        group by coalesce(b.code, upper(s.branch))
        order by count(s) desc, coalesce(b.code, upper(s.branch))
        """)
    List<BranchCount> countByBranch();
}