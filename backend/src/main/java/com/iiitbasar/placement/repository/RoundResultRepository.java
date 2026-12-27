package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.dto.RoundCounts;
import com.iiitbasar.placement.entity.RoundResult;
import com.iiitbasar.placement.enums.RoundResultStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

/** "join fetch" loads everything a response needs in one query, which avoids N+1 queries. */
public interface RoundResultRepository
        extends JpaRepository<RoundResult, Long> {

    @Query("""
        select x from RoundResult x
        join fetch x.application a
        join fetch a.student s
        join fetch s.user u
        left join fetch s.standardBranch
        where x.round.id = :roundId
        order by lower(u.name), x.id
        """)
    List<RoundResult> findAllWithStudents(Long roundId);

    Optional<RoundResult> findByRound_IdAndApplication_Id(Long roundId, Long applicationId);

    List<RoundResult> findAllByApplication_Id(Long applicationId);

    boolean existsByRound_IdAndStatusNot(Long roundId, RoundResultStatus status);

    // count(case ...) counts only the rows that match, so one query returns every number.
    @Query("""
        select new com.iiitbasar.placement.dto.RoundCounts(
            x.round.id,
            count(x),
            count(case when x.status = com.iiitbasar.placement.enums.RoundResultStatus.PENDING then 1 end),
            count(case when x.status = com.iiitbasar.placement.enums.RoundResultStatus.PRESENT then 1 end),
            count(case when x.status = com.iiitbasar.placement.enums.RoundResultStatus.PASSED then 1 end),
            count(case when x.status = com.iiitbasar.placement.enums.RoundResultStatus.FAILED then 1 end),
            count(case when x.status = com.iiitbasar.placement.enums.RoundResultStatus.ABSENT then 1 end),
            count(case when x.status in (com.iiitbasar.placement.enums.RoundResultStatus.PENDING,
                                         com.iiitbasar.placement.enums.RoundResultStatus.PRESENT)
                        and a.status <> com.iiitbasar.placement.enums.ApplicationStatus.SHORTLISTED then 1 end))
        from RoundResult x join x.application a
        where x.round.job.id = :jobId
        group by x.round.id
        """)
    List<RoundCounts> countByRound(Long jobId);
}
