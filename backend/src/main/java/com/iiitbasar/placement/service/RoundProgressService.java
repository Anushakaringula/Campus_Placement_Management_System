package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.ApplicationCounts;
import com.iiitbasar.placement.dto.JobProgress;
import com.iiitbasar.placement.dto.RoundCounts;
import com.iiitbasar.placement.dto.StudentRoundResponse;
import com.iiitbasar.placement.dto.TpoRecruitmentResponse;
import com.iiitbasar.placement.dto.TpoRecruitmentSummary;
import com.iiitbasar.placement.dto.TpoRoundResponse;
import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.Job;
import com.iiitbasar.placement.entity.RecruitmentRound;
import com.iiitbasar.placement.entity.RoundResult;
import com.iiitbasar.placement.enums.ApplicationStatus;
import com.iiitbasar.placement.enums.RoundStatus;
import com.iiitbasar.placement.enums.StudentRoundState;
import com.iiitbasar.placement.repository.ApplicationRepository;
import com.iiitbasar.placement.repository.RecruitmentRoundRepository;
import com.iiitbasar.placement.repository.RoundResultRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Rounds as the student and the TPO may see them. Nothing here changes data. */
@Service
public class RoundProgressService {

    private static final ApplicationCounts NO_APPLICATIONS = new ApplicationCounts(0, 0, 0, 0, 0, 0);

    private final RecruitmentRoundRepository roundRepository;
    private final RoundResultRepository resultRepository;
    private final ApplicationRepository applicationRepository;
    private final Clock clock;

    public RoundProgressService(
            RecruitmentRoundRepository roundRepository,
            RoundResultRepository resultRepository,
            ApplicationRepository applicationRepository,
            Clock clock) {

        this.roundRepository = roundRepository;
        this.resultRepository = resultRepository;
        this.applicationRepository = applicationRepository;
        this.clock = clock;
    }


    // Student: userId always comes from the JWT

    @Transactional(readOnly = true)
    public List<StudentRoundResponse> getStudentRounds(Long userId, Long applicationId) {

        Application application = applicationRepository.findByStudentUser(applicationId, userId)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found"));

        Map<Long, RoundResult> results = resultRepository.findAllByApplication_Id(applicationId)
                .stream()
                .collect(Collectors.toMap(result -> result.getRound().getId(), Function.identity()));

        LocalDateTime now = LocalDateTime.now(clock);

        return roundRepository.findAllByJob_IdOrderBySequenceNumber(application.getJob().getId())
                .stream()
                .map(round -> StudentRoundResponse.of(
                    round, state(round, results.get(round.getId()), application.getStatus(), now)
                ))
                .toList();
    }

    /** A saved result is looked at only after its round is published. Before that, only the clock counts. */
    static StudentRoundState state(
            RecruitmentRound round, RoundResult result, ApplicationStatus application, LocalDateTime now) {

        return switch (round.getStatus()) {
            case SKIPPED -> StudentRoundState.NOT_HELD;
            case CANCELLED -> StudentRoundState.CANCELLED;
            case PUBLISHED -> result == null ? StudentRoundState.NOT_TAKEN : switch (result.getStatus()) {
                case PASSED -> StudentRoundState.PASSED;
                case FAILED -> StudentRoundState.FAILED;
                case ABSENT -> StudentRoundState.ABSENT;
                // The application ended before a decision was made.
                case PENDING, PRESENT -> StudentRoundState.NOT_TAKEN;
            };
            case PLANNED, OPEN -> {
                if (application.isFinal()) {
                    yield StudentRoundState.NOT_TAKEN;
                }
                if (round.getStatus() == RoundStatus.PLANNED || result == null) {
                    yield StudentRoundState.UPCOMING;
                }
                // The time of an interview round is only a guide. Each interview has its own.
                yield round.getType().usesInterviews() || now.isBefore(round.getScheduledAt())
                        ? StudentRoundState.SCHEDULED
                        : StudentRoundState.AWAITING_RESULT;
            }
        };
    }


    // TPO. REPEATABLE_READ gives all queries the same snapshot, so the numbers agree with each other.

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public List<TpoRecruitmentSummary> getAll() {

        Map<Job, List<RecruitmentRound>> byJob = roundRepository.findAllWithJob()
                .stream()
                .collect(Collectors.groupingBy(RecruitmentRound::getJob, LinkedHashMap::new, Collectors.toList()));

        Map<Long, ApplicationCounts> applications = applicationRepository.countByJobWithRounds()
                .stream()
                .collect(Collectors.toMap(JobProgress::jobId, JobProgress::applications));

        return byJob.entrySet()
                .stream()
                .map(entry -> summary(entry.getKey(), entry.getValue(), applications))
                .toList();
    }

    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public TpoRecruitmentResponse get(Long jobId) {

        List<RecruitmentRound> rounds = roundRepository.findAllByJob_IdOrderBySequenceNumber(jobId);

        if (rounds.isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "This job has no recruitment rounds");
        }

        Map<Long, RoundCounts> counts = resultRepository.countByRound(jobId)
                .stream()
                .collect(Collectors.toMap(RoundCounts::roundId, Function.identity()));

        return new TpoRecruitmentResponse(
            summary(rounds.getFirst().getJob(), rounds, Map.of(jobId, applicationRepository.countForJob(jobId))),
            rounds.stream()
                .map(round -> TpoRoundResponse.of(
                    round, counts.getOrDefault(round.getId(), RoundCounts.none(round.getId()))
                ))
                .toList()
        );
    }

    private static TpoRecruitmentSummary summary(
            Job job, List<RecruitmentRound> rounds, Map<Long, ApplicationCounts> applications) {

        return new TpoRecruitmentSummary(
            job.getId(),
            job.getTitle(),
            job.getCompany().getCompanyName(),
            // A cancelled round is not a step of the process any more. Its replacement is.
            (int) rounds.stream().filter(round -> round.getStatus() != RoundStatus.CANCELLED).count(),
            (int) rounds.stream()
                .filter(round -> round.getStatus() == RoundStatus.PUBLISHED || round.getStatus() == RoundStatus.SKIPPED)
                .count(),
            rounds.stream()
                .filter(round -> round.getStatus() == RoundStatus.OPEN)
                .map(RecruitmentRound::getName)
                .findFirst()
                .orElse(null),
            applications.getOrDefault(job.getId(), NO_APPLICATIONS)
        );
    }
}
