package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.dto.BranchCount;
import com.iiitbasar.placement.dto.VerificationCounts;
import com.iiitbasar.placement.entity.Student;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface StudentRepository
        extends JpaRepository<Student, Long> {

    Optional<Student> findByUser_Id(Long userId);

    boolean existsByUser_Id(Long userId);

    boolean existsByRollNumber(String rollNumber);

    boolean existsByRollNumberAndIdNot(
        String rollNumber,
        Long id
    );

    // Loads the user and reviewer names in the same query as the students.
    @EntityGraph(attributePaths = {"user", "reviewedBy"})
    List<Student> findAllByOrderByIdAsc();


    // Exclusive locks: a student's edit and a TPO's decision run one after the other.

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Student s where s.user.id = :userId")
    Optional<Student> findByUserIdForUpdate(Long userId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Student s where s.id = :id")
    Optional<Student> findByIdForUpdate(Long id);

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

    /** Branch is free text, so "cse" and "CSE" are counted together. */
    @Query("""
        select new com.iiitbasar.placement.dto.BranchCount(upper(s.branch), count(s))
        from Student s
        group by upper(s.branch)
        order by count(s) desc, upper(s.branch)
        """)
    List<BranchCount> countByBranch();
}