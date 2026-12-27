package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.entity.RecruitmentRound;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

/**
 * There is no lock query here. Every change to a job's rounds or results first locks the job row,
 * so the whole process of one job changes one step at a time.
 */
public interface RecruitmentRoundRepository
        extends JpaRepository<RecruitmentRound, Long> {

    /**
     * The one definition of a mandatory round `r` that application `a` still has to pass: there is no
     * published pass. A cancelled round does not count, but only because another round replaces it.
     */
    String NOT_PASSED = """
         r.job = a.job and r.mandatory = true
          and (r.status <> com.iiitbasar.placement.enums.RoundStatus.CANCELLED
               or not exists (select 1 from RecruitmentRound n where n.replaces = r))
          and (r.status <> com.iiitbasar.placement.enums.RoundStatus.PUBLISHED
               or not exists (
                   select 1 from RoundResult x
                   where x.round = r and x.application = a
                     and x.status = com.iiitbasar.placement.enums.RoundResultStatus.PASSED))
        """;

    List<RecruitmentRound> findAllByJob_IdOrderBySequenceNumber(Long jobId);

    /** The mandatory rounds that this application still has to pass. */
    @Query("select r from RecruitmentRound r, Application a where a.id = :applicationId and" + NOT_PASSED
        + " order by r.sequenceNumber")
    List<RecruitmentRound> findNotPassed(Long applicationId);

    // TPO

    @Query("""
        select r from RecruitmentRound r
        join fetch r.job j join fetch j.company
        order by j.createdAt desc, j.id desc, r.sequenceNumber
        """)
    List<RecruitmentRound> findAllWithJob();
}
