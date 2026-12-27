package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.dto.ResumeResponse;
import com.iiitbasar.placement.entity.Resume;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/** Every query for a student includes the owner. Companies and the TPO reach a resume only through an application. */
public interface ResumeRepository extends JpaRepository<Resume, Long> {

    /** With the number of applications, in one query. */
    String RESPONSES = """
        select new com.iiitbasar.placement.dto.ResumeResponse(
            r.id, r.version, r.fileName, r.sizeBytes, r.uploadedAt, r.defaultResume,
            (select count(a) from Application a where a.resume = r))
        from Resume r
        """;

    @Query(RESPONSES + " where r.student.user.id = :userId order by r.version desc")
    List<ResumeResponse> findResponses(Long userId);

    @Query(RESPONSES + " where r.id = :id")
    ResumeResponse getResponse(Long id);

    @Query("select r from Resume r where r.id = :id and r.student.user.id = :userId")
    Optional<Resume> findOwned(Long id, Long userId);

    Optional<Resume> findByStudent_IdAndSha256(Long studentId, String sha256);

    boolean existsByStudent_Id(Long studentId);

    @Query("select count(a) from Application a where a.resume.id = :id")
    long countApplications(Long id);

    @Query("""
        select count(r) from Resume r
        where r.student.id = :studentId and not exists (select 1 from Application a where a.resume = r)
        """)
    long countUnused(Long studentId);

    /** Runs at once, before another resume becomes the default, because the database allows only one. */
    @Modifying
    @Query("update Resume r set r.defaultResume = false where r.student.id = :studentId and r.defaultResume = true")
    void clearDefault(Long studentId);

    @Modifying
    @Query("update Resume r set r.defaultResume = true where r.id = :id")
    void makeDefault(Long id);
}
