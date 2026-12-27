package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.CancelRoundRequest;
import com.iiitbasar.placement.dto.RecruitmentResponse;
import com.iiitbasar.placement.dto.RoundCandidateResponse;
import com.iiitbasar.placement.dto.RoundResultsRequest;
import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.Interview;
import com.iiitbasar.placement.entity.Job;
import com.iiitbasar.placement.entity.RecruitmentRound;
import com.iiitbasar.placement.entity.ResultCorrection;
import com.iiitbasar.placement.entity.RoundResult;
import com.iiitbasar.placement.entity.Student;
import com.iiitbasar.placement.enums.ApplicationStatus;
import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.enums.InterviewStatus;
import com.iiitbasar.placement.enums.RoundResultStatus;
import com.iiitbasar.placement.enums.RoundStatus;
import com.iiitbasar.placement.exception.InvalidFieldsException;
import com.iiitbasar.placement.repository.ApplicationRepository;
import com.iiitbasar.placement.repository.InterviewRepository;
import com.iiitbasar.placement.repository.JobRepository;
import com.iiitbasar.placement.repository.RecruitmentRoundRepository;
import com.iiitbasar.placement.repository.ResultCorrectionRepository;
import com.iiitbasar.placement.repository.RoundResultRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import static com.iiitbasar.placement.service.DisplayTime.DATE_TIME;

/**
 * The company runs a round here: open it, record attendance and results, publish or cancel it.
 *
 * Every method that changes something locks the job row first. So for one job, opening, saving and
 * publishing happen one after the other, and nothing can be saved into a round while it is being
 * published. The order of locks is job, applications, interviews, as everywhere else.
 */
@Service
public class RoundService {

    private static final int PROBLEMS_SHOWN = 3;

    private final RoundSetupService setup;
    private final RecruitmentRoundRepository roundRepository;
    private final RoundResultRepository resultRepository;
    private final ResultCorrectionRepository correctionRepository;
    private final JobRepository jobRepository;
    private final ApplicationRepository applicationRepository;
    private final InterviewRepository interviewRepository;
    private final ApplicationService applicationService;
    private final AuditService auditService;
    private final PlacementNotifier notifier;
    private final Clock clock;

    public RoundService(
            RoundSetupService setup,
            RecruitmentRoundRepository roundRepository,
            RoundResultRepository resultRepository,
            ResultCorrectionRepository correctionRepository,
            JobRepository jobRepository,
            ApplicationRepository applicationRepository,
            InterviewRepository interviewRepository,
            ApplicationService applicationService,
            AuditService auditService,
            PlacementNotifier notifier,
            Clock clock) {

        this.setup = setup;
        this.roundRepository = roundRepository;
        this.resultRepository = resultRepository;
        this.correctionRepository = correctionRepository;
        this.jobRepository = jobRepository;
        this.applicationRepository = applicationRepository;
        this.interviewRepository = interviewRepository;
        this.applicationService = applicationService;
        this.auditService = auditService;
        this.notifier = notifier;
        this.clock = clock;
    }

    // userId always comes from the JWT

    /** Invites every shortlisted applicant who passed all earlier mandatory rounds. */
    @Transactional
    public RecruitmentResponse open(Long userId, Long jobId, Long roundId) {

        Job job = setup.lockJob(userId, jobId);
        List<RecruitmentRound> rounds = setup.rounds(jobId);
        RecruitmentRound round = RoundSetupService.find(rounds, roundId);

        if (round.getStatus() != RoundStatus.PLANNED) {
            throw conflict("This round was already opened or skipped");
        }

        String problem = setup.openProblem(round, rounds);
        if (problem != null) {
            throw conflict(problem);
        }

        // Locked, so nobody withdraws between this moment and the invitation.
        List<Application> candidates =
                applicationRepository.lockEligibleForRound(jobId, round.getSequenceNumber());
        if (candidates.isEmpty()) {
            throw conflict("There is no shortlisted applicant who can take part in this round");
        }

        // openProblem() made sure that the earlier rounds still planned are optional.
        rounds.stream()
                .filter(other -> other.getSequenceNumber() < round.getSequenceNumber()
                        && other.getStatus() == RoundStatus.PLANNED)
                .forEach(skipped -> {
                    skipped.skip();
                    auditService.recordStatus(
                        userId, AuditAction.ROUND_SKIPPED, skipped.getId(), skipped.auditLabel(),
                        RoundStatus.PLANNED, RoundStatus.SKIPPED
                    );
                });

        round.open(now());
        resultRepository.saveAll(
            candidates.stream().map(application -> new RoundResult(round, application)).toList()
        );

        auditService.recordChange(
            userId, AuditAction.ROUND_OPENED, roundId, round.auditLabel(),
            AuditState.of("status", RoundStatus.PLANNED),
            AuditState.of("status", RoundStatus.OPEN).with("candidates", candidates.size())
        );
        notifier.roundOpened(round, applicationRepository.findAllWithStudents(ids(candidates)));

        return setup.toResponse(job, rounds);
    }

    @Transactional(readOnly = true)
    public List<RoundCandidateResponse> getCandidates(Long userId, Long jobId, Long roundId) {

        // Without this, another company's round would look like one without candidates.
        if (jobRepository.findOwned(jobId, userId).isEmpty()) {
            throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found");
        }

        return candidates(RoundSetupService.find(setup.rounds(jobId), roundId));
    }

    /**
     * Saves without telling the students. All or nothing: if one row is refused, no row is saved,
     * so the company never has to find out which half of a list went through.
     */
    @Transactional
    public List<RoundCandidateResponse> saveResults(
            Long userId, Long jobId, Long roundId, RoundResultsRequest request) {

        setup.lockJob(userId, jobId);
        RecruitmentRound round = RoundSetupService.find(setup.rounds(jobId), roundId);

        Recording recording = recording(round);

        List<String> problems = new ArrayList<>();
        List<RoundResultsRequest.Item> items = request.results();

        if (items.stream().map(RoundResultsRequest.Item::applicationId).distinct().count() < items.size()) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "An applicant is listed more than once");
        }

        List<String> changed = new ArrayList<>();

        for (RoundResultsRequest.Item item : items) {

            RoundResult result = recording.results().get(item.applicationId());
            String problem = problem(recording, item);

            if (problem != null) {
                problems.add(problem);
                continue;
            }

            String feedback = TextUtils.trimToNull(item.feedback());
            if (result.getStatus() != item.status() || !Objects.equals(result.getFeedback(), feedback)) {
                result.setStatus(item.status());
                result.setFeedback(feedback);
                changed.add(result.getApplication().getStudent().getRollNumber());
            }
        }

        if (!problems.isEmpty()) {
            // The exception rolls back the rows that were fine.
            throw conflict("Nothing was saved. " + summary(problems));
        }

        // The TPO can read the audit log, so it says whose result was changed, but not to what.
        if (!changed.isEmpty()) {
            auditService.recordCreated(
                userId, AuditAction.ROUND_RESULTS_SAVED, roundId, round.auditLabel(),
                AuditState.of("changedResults", changed.size()).with("rollNumbers", changed)
            );
        }

        // Writes the changes now, so the response has the new versions.
        resultRepository.flush();

        return candidates(round);
    }

    /**
     * Makes the results final and tells the students. Not passing a mandatory round ends the
     * application. Not passing an optional one has no effect on it.
     */
    @Transactional
    public RecruitmentResponse publish(Long userId, Long jobId, Long roundId) {

        Job job = setup.lockJob(userId, jobId);
        List<RecruitmentRound> rounds = setup.rounds(jobId);
        RecruitmentRound round = RoundSetupService.find(rounds, roundId);

        if (round.getStatus() != RoundStatus.OPEN) {
            throw conflict(round.getStatus() == RoundStatus.PUBLISHED
                ? "The results of this round are already published"
                : "This round is not open");
        }

        // Locked before their status is read. A withdrawal waits, or was first and is seen here.
        applicationRepository.lockAllInRound(roundId);

        // Applications that ended in the meantime stay as they are.
        List<RoundResult> active = resultRepository.findAllWithStudents(roundId)
                .stream()
                .filter(result -> result.getApplication().getStatus() == ApplicationStatus.SHORTLISTED)
                .toList();

        long undecided = active.stream().filter(result -> !result.getStatus().isDecided()).count();
        if (undecided > 0) {
            throw conflict(undecided == 1
                ? "One candidate has no result yet"
                : undecided + " candidates have no result yet");
        }

        round.publish(now());

        auditService.recordChange(
            userId, AuditAction.ROUND_RESULTS_PUBLISHED, roundId, round.auditLabel(),
            AuditState.of("status", RoundStatus.OPEN),
            AuditState.of("status", RoundStatus.PUBLISHED)
                .with("passed", count(active, RoundResultStatus.PASSED))
                .with("failed", count(active, RoundResultStatus.FAILED))
                .with("absent", count(active, RoundResultStatus.ABSENT))
        );

        // Told once, by the message about the round. It also says what happens to the application.
        notifier.roundResultsPublished(round, nextRound(rounds, round), active);

        String reason = "The results of " + round.getName() + " were published";
        List<Application> notPassed = active.stream()
                .filter(result -> result.getStatus() != RoundResultStatus.PASSED)
                .map(RoundResult::getApplication)
                .toList();

        if (round.isMandatory()) {
            active.stream()
                    .filter(result -> result.getStatus() != RoundResultStatus.PASSED)
                    .forEach(result -> result.setEndedApplication(true));
            applicationService.rejectAfterRound(userId, notPassed, reason);
        } else {
            // Only an absent candidate can still have a scheduled interview. See interviewProblem().
            applicationService.cancelInterviewsAfterRound(userId, notPassed, reason);
        }

        return setup.toResponse(job, rounds);
    }

    /**
     * Ends an open round without results. A mandatory round always gets a replacement in the same
     * place, so its candidates still have to pass it. The old round keeps what was recorded.
     */
    @Transactional
    public RecruitmentResponse cancel(Long userId, Long jobId, Long roundId, CancelRoundRequest request) {

        Job job = setup.lockJob(userId, jobId);
        List<RecruitmentRound> rounds = setup.rounds(jobId);
        RecruitmentRound round = RoundSetupService.find(rounds, roundId);

        if (round.getStatus() != RoundStatus.OPEN) {
            throw conflict("Only an open round can be cancelled");
        }
        if (round.isMandatory() && Boolean.FALSE.equals(request.replace())) {
            throw new InvalidFieldsException("A mandatory round cannot be dropped", Map.of(
                "replace", "This round is mandatory, so it needs a replacement"
            ));
        }

        applicationRepository.lockAllInRound(roundId);
        List<Application> active = applicationRepository.findActiveInRound(roundId);

        String reason = request.reason().trim();
        boolean replace = round.isMandatory() || Boolean.TRUE.equals(request.replace());

        round.cancel(now(), reason);

        auditService.recordChange(
            userId, AuditAction.ROUND_CANCELLED, roundId, round.auditLabel(),
            AuditState.of("status", RoundStatus.OPEN),
            AuditState.of("status", RoundStatus.CANCELLED)
                .with("reason", reason)
                .with("candidates", active.size())
                .with("replaced", replace)
        );
        if (replace) {
            setup.addReplacement(userId, round, rounds);
        }
        notifier.roundCancelled(round, replace, active);
        // Interviews were announced by email with a time, so each one is also called off by email.
        applicationService.cancelInterviewsOfCancelledRound(
            userId, active, "The round " + round.getName() + " was cancelled"
        );

        roundRepository.flush();

        return setup.toResponse(job, setup.rounds(jobId));
    }

    // Rules

    /** An open round with everything that problem() reads. */
    record Recording(
            RecruitmentRound round, Map<Long, RoundResult> results, Map<Long, List<Interview>> interviews) {
    }

    /** Also used by the import, so a file follows the same rules as the page. */
    Recording recording(RecruitmentRound round) {

        requireRecordable(round);

        return new Recording(
            round,
            resultRepository.findAllWithStudents(round.getId())
                .stream()
                .collect(Collectors.toMap(
                    result -> result.getApplication().getId(), Function.identity(), (a, b) -> a, LinkedHashMap::new)),
            interviews(round)
        );
    }

    private void requireRecordable(RecruitmentRound round) {

        if (round.getStatus() != RoundStatus.OPEN) {
            throw conflict(round.getStatus() == RoundStatus.PUBLISHED
                ? "The results of this round are published. Correct one result at a time, with a reason"
                : "Results can be recorded only while the round is open");
        }

        // In an interview round, the time of each interview counts. See interviewProblem().
        if (!round.getType().usesInterviews() && now().isBefore(round.getScheduledAt())) {
            throw conflict("Attendance and results can be recorded from " + DATE_TIME.format(round.getScheduledAt()));
        }
    }

    /** Why this row cannot be saved, or null if it can. */
    String problem(Recording recording, RoundResultsRequest.Item item) {

        RoundResult result = recording.results().get(item.applicationId());

        // The same words for an unknown applicant and for one of another company.
        if (result == null) {
            return "An applicant does not take part in this round";
        }

        String who = candidate(result);

        if (result.getApplication().getStatus() != ApplicationStatus.SHORTLISTED) {
            return who + " is no longer in the process";
        }
        if (!result.getVersion().equals(item.version())) {
            return "The result of " + who + " was changed by someone else";
        }
        if (recording.round().getType().usesInterviews()) {
            String problem = interviewProblem(
                item.status(), recording.interviews().getOrDefault(item.applicationId(), List.of())
            );
            return problem == null ? null : who + " " + problem;
        }
        return null;
    }

    /** The interview module says whether somebody was interviewed. A result cannot contradict it. */
    String interviewProblem(RoundResultStatus status, List<Interview> interviews) {

        boolean completed = false;
        boolean open = false;
        boolean waiting = false;
        boolean missed = false;

        for (Interview interview : interviews) {
            boolean started = !now().isBefore(interview.getScheduledAt());
            completed |= interview.getStatus() == InterviewStatus.COMPLETED;
            open |= interview.getStatus() == InterviewStatus.SCHEDULED;
            waiting |= interview.getStatus() == InterviewStatus.SCHEDULED && !started;
            missed |= interview.getStatus() != InterviewStatus.COMPLETED && started;
        }

        return switch (status) {
            case PENDING -> null;
            case PRESENT, PASSED, FAILED -> !completed
                    ? "has no completed interview in this round"
                    : open ? "still has a scheduled interview. Complete or cancel it first" : null;
            case ABSENT -> completed
                    ? "has a completed interview, so cannot be absent"
                    : waiting || !missed ? "has not missed an interview in this round" : null;
        };
    }

    private static RecruitmentRound nextRound(List<RecruitmentRound> rounds, RecruitmentRound current) {

        return rounds.stream()
                .filter(round -> round.getSequenceNumber() > current.getSequenceNumber()
                        && round.getStatus() == RoundStatus.PLANNED)
                .findFirst()
                .orElse(null);
    }

    private static int count(List<RoundResult> results, RoundResultStatus status) {
        return (int) results.stream().filter(result -> result.getStatus() == status).count();
    }

    private static List<Long> ids(List<Application> applications) {
        return applications.stream().map(Application::getId).toList();
    }

    static String candidate(RoundResult result) {
        Student student = result.getApplication().getStudent();
        return student.getUser().getName() + " (" + student.getRollNumber() + ")";
    }

    private static String summary(List<String> problems) {

        String shown = problems.stream().limit(PROBLEMS_SHOWN).collect(Collectors.joining(". "));
        int more = problems.size() - PROBLEMS_SHOWN;

        return more > 0 ? shown + ". And " + more + " more" : shown;
    }

    List<RoundCandidateResponse> candidates(RecruitmentRound round) {

        Map<Long, List<Interview>> interviews = interviews(round);

        Map<Long, List<ResultCorrection>> corrections = correctionRepository
                .findAllByResult_Round_IdOrderById(round.getId())
                .stream()
                .collect(Collectors.groupingBy(correction -> correction.getResult().getId()));

        return resultRepository.findAllWithStudents(round.getId())
                .stream()
                .map(result -> RoundCandidateResponse.of(
                    result,
                    interviews.getOrDefault(result.getApplication().getId(), List.of()),
                    corrections.getOrDefault(result.getId(), List.of())
                ))
                .toList();
    }

    Map<Long, List<Interview>> interviews(RecruitmentRound round) {

        if (!round.getType().usesInterviews()) {
            return Map.of();
        }

        return interviewRepository.findAllByRound_IdOrderByScheduledAtAscIdAsc(round.getId())
                .stream()
                .collect(Collectors.groupingBy(interview -> interview.getApplication().getId()));
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
