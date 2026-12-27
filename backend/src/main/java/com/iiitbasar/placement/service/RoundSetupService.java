package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.RecruitmentResponse;
import com.iiitbasar.placement.dto.RoundCounts;
import com.iiitbasar.placement.dto.RoundRequest;
import com.iiitbasar.placement.dto.RoundResponse;
import com.iiitbasar.placement.entity.Job;
import com.iiitbasar.placement.entity.RecruitmentRound;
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
import com.iiitbasar.placement.repository.RoundResultRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * The company plans the rounds of a job here. RoundService runs them.
 *
 * Every change locks the job row first. Adding, removing, moving and redefining rounds is possible
 * only until recruitment starts, so all candidates of a job go through the same process.
 */
@Service
public class RoundSetupService {

    private static final int MAX_ROUNDS = 15;

    private final RecruitmentRoundRepository roundRepository;
    private final RoundResultRepository resultRepository;
    private final JobRepository jobRepository;
    private final ApplicationRepository applicationRepository;
    private final InterviewRepository interviewRepository;
    private final AuditService auditService;
    private final PlacementNotifier notifier;
    private final Clock clock;

    public RoundSetupService(
            RecruitmentRoundRepository roundRepository,
            RoundResultRepository resultRepository,
            JobRepository jobRepository,
            ApplicationRepository applicationRepository,
            InterviewRepository interviewRepository,
            AuditService auditService,
            PlacementNotifier notifier,
            Clock clock) {

        this.roundRepository = roundRepository;
        this.resultRepository = resultRepository;
        this.jobRepository = jobRepository;
        this.applicationRepository = applicationRepository;
        this.interviewRepository = interviewRepository;
        this.auditService = auditService;
        this.notifier = notifier;
        this.clock = clock;
    }


    // userId always comes from the JWT

    @Transactional(readOnly = true)
    public RecruitmentResponse getProcess(Long userId, Long jobId) {

        Job job = jobRepository.findOwned(jobId, userId).orElseThrow(RoundSetupService::jobNotFound);

        return toResponse(job, rounds(jobId));
    }

    @Transactional
    public RecruitmentResponse add(Long userId, Long jobId, RoundRequest request) {

        Job job = lockJob(userId, jobId);
        List<RecruitmentRound> rounds = rounds(jobId);

        requireNotStarted(job, rounds);

        if (rounds.size() >= MAX_ROUNDS) {
            throw conflict("A job can have at most " + MAX_ROUNDS + " rounds");
        }

        RecruitmentRound round = new RecruitmentRound(job, rounds.size() + 1);

        updateFields(round, request, rounds);
        roundRepository.saveAndFlush(round);

        auditService.recordCreated(
            userId, AuditAction.ROUND_ADDED, round.getId(), round.auditLabel(), auditState(round)
        );

        return toResponse(job, rounds(jobId));
    }

    /** The schedule and the instructions can be changed until the results are published. */
    @Transactional
    public RecruitmentResponse update(Long userId, Long jobId, Long roundId, RoundRequest request) {

        Job job = lockJob(userId, jobId);
        List<RecruitmentRound> rounds = rounds(jobId);
        RecruitmentRound round = find(rounds, roundId);

        if (round.getStatus().isFinished()) {
            throw conflict("This round is finished and cannot be changed");
        }

        boolean redefined = round.getType() != request.type()
                || round.isMandatory() != request.mandatory()
                || !round.getName().equals(TextUtils.tidy(request.name()));
        if (redefined) {
            requireNotStarted(job, rounds);
        }

        AuditState before = auditState(round);
        AuditState announced = scheduleState(round);
        LocalDateTime previousTime = round.getScheduledAt();

        updateFields(round, request, rounds);

        if (round.getStatus() == RoundStatus.OPEN) {
            requireOpenRoundStaysComplete(round, previousTime);
        }

        auditService.recordChange(
            userId, AuditAction.ROUND_UPDATED, roundId, round.auditLabel(), before, auditState(round)
        );

        // Students see a planned date too. Setting the first one is not a change.
        if (previousTime != null && scheduleState(round).differsFrom(announced)) {
            notifier.roundChanged(round, previousTime, round.getStatus() == RoundStatus.OPEN
                ? applicationRepository.findActiveInRound(roundId)
                : applicationRepository.findAllByJob_IdAndStatus(jobId, ApplicationStatus.SHORTLISTED));
        }

        return toResponse(job, rounds);
    }

    @Transactional
    public RecruitmentResponse delete(Long userId, Long jobId, Long roundId) {

        Job job = lockJob(userId, jobId);
        List<RecruitmentRound> rounds = rounds(jobId);
        RecruitmentRound round = find(rounds, roundId);

        requireNotStarted(job, rounds);

        roundRepository.delete(round);
        // The database checks the numbers at the commit, so closing the gap in between is fine.
        rounds.stream()
                .filter(other -> other.getSequenceNumber() > round.getSequenceNumber())
                .forEach(other -> other.setSequenceNumber(other.getSequenceNumber() - 1));

        auditService.recordChange(
            userId, AuditAction.ROUND_DELETED, roundId, round.auditLabel(),
            AuditState.of("status", round.getStatus()), AuditState.of("status", "DELETED")
        );

        roundRepository.flush();

        return toResponse(job, rounds(jobId));
    }

    @Transactional
    public RecruitmentResponse reorder(Long userId, Long jobId, List<Long> roundIds) {

        Job job = lockJob(userId, jobId);
        List<RecruitmentRound> rounds = rounds(jobId);

        requireNotStarted(job, rounds);

        Map<Long, RecruitmentRound> byId = rounds.stream()
                .collect(Collectors.toMap(RecruitmentRound::getId, Function.identity()));

        if (roundIds.size() != rounds.size() || !byId.keySet().equals(new HashSet<>(roundIds))) {
            throw conflict("The rounds have changed. Reload the page and try again");
        }

        AuditState before = AuditState.of("rounds", names(rounds));

        for (int i = 0; i < roundIds.size(); i++) {
            byId.get(roundIds.get(i)).setSequenceNumber(i + 1);
        }

        List<RecruitmentRound> ordered = roundIds.stream().map(byId::get).toList();

        auditService.recordChange(
            userId, AuditAction.JOB_ROUNDS_REORDERED, jobId,
            job.getTitle() + " (" + job.getCompany().getCompanyName() + ")",
            before, AuditState.of("rounds", names(ordered))
        );

        return toResponse(job, ordered);
    }


    // Shared with RoundService

    /** 404 rather than 403, so a company cannot learn which job IDs exist. */
    Job lockJob(Long userId, Long jobId) {
        return jobRepository.findOwnedForUpdate(jobId, userId).orElseThrow(RoundSetupService::jobNotFound);
    }

    /** In order. Read after the lock, so nobody else can change them any more. */
    List<RecruitmentRound> rounds(Long jobId) {
        return roundRepository.findAllByJob_IdOrderBySequenceNumber(jobId);
    }

    /** A round of another job looks like one that does not exist. */
    static RecruitmentRound find(List<RecruitmentRound> rounds, Long roundId) {

        return rounds.stream()
                .filter(round -> round.getId().equals(roundId))
                .findFirst()
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Round not found"));
    }

    /** Takes the place directly after `cancelled`, so the later rounds move by one. */
    void addReplacement(Long userId, RecruitmentRound cancelled, List<RecruitmentRound> rounds) {

        rounds.stream()
                .filter(other -> other.getSequenceNumber() > cancelled.getSequenceNumber())
                .forEach(other -> other.setSequenceNumber(other.getSequenceNumber() + 1));

        // A name is unique among the rounds that are not cancelled, so the old one is written first.
        roundRepository.flush();

        RecruitmentRound replacement = roundRepository.save(cancelled.replacement());

        auditService.recordCreated(
            userId, AuditAction.ROUND_ADDED, replacement.getId(), replacement.auditLabel(),
            auditState(replacement).with("replacesRoundId", cancelled.getId())
        );
    }

    /** Why a planned round cannot be opened now, or null if it can. */
    String openProblem(RecruitmentRound round, List<RecruitmentRound> rounds) {

        for (RecruitmentRound other : rounds) {
            if (other.getStatus() == RoundStatus.OPEN) {
                return "Publish the results of " + other.getName() + " first";
            }
            if (other.getSequenceNumber() < round.getSequenceNumber()
                    && other.isMandatory() && other.getStatus() == RoundStatus.PLANNED) {
                return other.getName() + " is mandatory and comes first";
            }
        }

        if (round.getScheduledAt() == null || round.getMode() == null) {
            // In an interview round, each candidate gets an own time and place.
            return round.getType().usesInterviews() ? null : "Add the date, time and mode first";
        }

        return round.getScheduledAt().isAfter(now()) ? null : "Its date has passed. Set a new one first";
    }

    RecruitmentResponse toResponse(Job job, List<RecruitmentRound> rounds) {

        Map<Long, RoundCounts> counts = resultRepository.countByRound(job.getId())
                .stream()
                .collect(Collectors.toMap(RoundCounts::roundId, Function.identity()));

        return new RecruitmentResponse(
            job.getId(),
            job.getTitle(),
            lockedReason(job, rounds),
            rounds.stream().map(round -> {

                boolean planned = round.getStatus() == RoundStatus.PLANNED;
                String problem = planned ? openProblem(round, rounds) : null;

                return RoundResponse.of(
                    round,
                    counts.getOrDefault(round.getId(), RoundCounts.none(round.getId())),
                    problem,
                    planned && problem == null
                        ? applicationRepository.countEligibleForRound(job.getId(), round.getSequenceNumber())
                        : null
                );
            }).toList()
        );
    }


    // Rules

    private void requireNotStarted(Job job, List<RecruitmentRound> rounds) {

        String reason = lockedReason(job, rounds);

        if (reason != null) {
            throw conflict(reason);
        }
    }

    /** Selecting and scheduling take a shared lock on the job, so neither can slip in after this check. */
    private String lockedReason(Job job, List<RecruitmentRound> rounds) {

        if (rounds.stream().anyMatch(round -> round.getStatus() != RoundStatus.PLANNED)) {
            return "Recruitment has started, so rounds cannot be added, removed, moved or redefined";
        }
        if (applicationRepository.existsByJob_IdAndStatus(job.getId(), ApplicationStatus.SELECTED)) {
            return "This job already has a selected applicant, so its rounds cannot be changed";
        }
        if (interviewRepository.existsByApplication_Job_IdAndStatusNot(job.getId(), InterviewStatus.CANCELLED)) {
            return "This job already has interviews outside of rounds. It continues without rounds";
        }
        return null;
    }

    private void updateFields(RecruitmentRound round, RoundRequest request, List<RecruitmentRound> rounds) {

        String name = TextUtils.tidy(request.name());
        LocalDateTime scheduledAt = request.scheduledAt() == null
                ? null
                : request.scheduledAt().truncatedTo(ChronoUnit.MINUTES);
        String venue = TextUtils.trimToNull(request.venue());
        String meetingLink = TextUtils.trimToNull(request.meetingLink());

        Map<String, String> errors = new LinkedHashMap<>();

        boolean taken = rounds.stream().anyMatch(other ->
            !Objects.equals(other.getId(), round.getId())
                && other.getStatus() != RoundStatus.CANCELLED && other.getName().equalsIgnoreCase(name));
        if (taken) {
            errors.put("name", "This job already has a round with this name");
        }

        // An unchanged time may have passed, so a wrong venue can still be corrected at the last minute.
        if (scheduledAt != null && !scheduledAt.equals(round.getScheduledAt()) && !scheduledAt.isAfter(now())) {
            errors.put("scheduledAt", "The round must be in the future");
        }

        if (request.mode() != null) {
            PlaceRules.check(errors, "round", request.mode(), venue, meetingLink);
        } else if (venue != null || meetingLink != null) {
            errors.put("mode", "Choose a mode");
        }

        if (!errors.isEmpty()) {
            throw new InvalidFieldsException("Check the round details", errors);
        }

        round.setType(request.type());
        round.setName(name);
        round.setMandatory(request.mandatory());
        round.setInstructions(TextUtils.trimToNull(request.instructions()));
        round.setScheduledAt(scheduledAt);
        round.setMode(request.mode());
        round.setVenue(venue);
        round.setMeetingLink(meetingLink);
    }

    /** Candidates are already invited, so the date cannot disappear, or move after attendance was taken. */
    private void requireOpenRoundStaysComplete(RecruitmentRound round, LocalDateTime previousTime) {

        if (!round.getType().usesInterviews() && (round.getScheduledAt() == null || round.getMode() == null)) {
            throw conflict("Candidates are already invited, so the round needs a date, time and mode");
        }

        if (!Objects.equals(previousTime, round.getScheduledAt())
                && resultRepository.existsByRound_IdAndStatusNot(round.getId(), RoundResultStatus.PENDING)) {
            throw conflict("Attendance or results are already recorded, so the date cannot be changed");
        }
    }

    private static String names(List<RecruitmentRound> rounds) {
        return rounds.stream().map(RecruitmentRound::getName).collect(Collectors.joining(", "));
    }


    // Audit

    private static AuditState auditState(RecruitmentRound round) {

        return scheduleState(round)
                .with("name", round.getName())
                .with("type", round.getType())
                .with("mandatory", round.isMandatory());
    }

    /** What a student has to know to take part. Anyone with the link could join, so it stays hidden. */
    private static AuditState scheduleState(RecruitmentRound round) {

        return AuditState.of("scheduledAt", round.getScheduledAt())
                .with("mode", round.getMode())
                .with("venue", round.getVenue())
                .with("instructions", round.getInstructions())
                .withHidden("meetingLink", round.getMeetingLink());
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    private static ResponseStatusException jobNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Job not found");
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
