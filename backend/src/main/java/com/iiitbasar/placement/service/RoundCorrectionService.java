package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.CorrectResultRequest;
import com.iiitbasar.placement.dto.RoundCandidateResponse;
import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.RecruitmentRound;
import com.iiitbasar.placement.entity.ResultCorrection;
import com.iiitbasar.placement.entity.RoundResult;
import com.iiitbasar.placement.enums.ApplicationStatus;
import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.enums.RoundResultStatus;
import com.iiitbasar.placement.enums.RoundStatus;
import com.iiitbasar.placement.repository.ApplicationRepository;
import com.iiitbasar.placement.repository.ResultCorrectionRepository;
import com.iiitbasar.placement.repository.RoundResultRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Corrects one published result. A student may already have acted on the old one, so every decision
 * that was built on it is checked first. If the correction would contradict one of them, it is
 * refused, and the message says what the company can do.
 *
 * The locks are the same as for publishing: job, then application.
 */
@Service
public class RoundCorrectionService {

    /** What a correction does to the application. */
    public enum Effect { NONE, ENDED, REOPENED }

    private final RoundSetupService setup;
    private final RoundService roundService;
    private final RoundGate roundGate;
    private final RoundResultRepository resultRepository;
    private final ResultCorrectionRepository correctionRepository;
    private final ApplicationRepository applicationRepository;
    private final ApplicationService applicationService;
    private final AuditService auditService;
    private final PlacementNotifier notifier;
    private final Clock clock;

    public RoundCorrectionService(
            RoundSetupService setup,
            RoundService roundService,
            RoundGate roundGate,
            RoundResultRepository resultRepository,
            ResultCorrectionRepository correctionRepository,
            ApplicationRepository applicationRepository,
            ApplicationService applicationService,
            AuditService auditService,
            PlacementNotifier notifier,
            Clock clock) {

        this.setup = setup;
        this.roundService = roundService;
        this.roundGate = roundGate;
        this.resultRepository = resultRepository;
        this.correctionRepository = correctionRepository;
        this.applicationRepository = applicationRepository;
        this.applicationService = applicationService;
        this.auditService = auditService;
        this.notifier = notifier;
        this.clock = clock;
    }

    /** userId always comes from the JWT. */
    @Transactional
    public List<RoundCandidateResponse> correct(
            Long userId, Long jobId, Long roundId, Long applicationId, CorrectResultRequest request) {

        setup.lockJob(userId, jobId);
        List<RecruitmentRound> rounds = setup.rounds(jobId);
        RecruitmentRound round = RoundSetupService.find(rounds, roundId);

        if (round.getStatus() != RoundStatus.PUBLISHED) {
            throw conflict("Only a published result can be corrected");
        }

        Application application = applicationRepository.lockByCompanyUser(applicationId, userId)
                .orElseThrow(RoundCorrectionService::candidateNotFound);
        RoundResult result = resultRepository.findByRound_IdAndApplication_Id(roundId, applicationId)
                .orElseThrow(RoundCorrectionService::candidateNotFound);

        RoundResultStatus before = result.getStatus();
        RoundResultStatus after = request.status();

        requireCorrectable(round, result, request);

        Effect effect = round.isMandatory() ? effect(round, rounds, result, after) : Effect.NONE;
        String reason = request.reason().trim();
        String because = "The result of " + round.getName() + " was corrected";

        result.setStatus(after);
        correctionRepository.save(new ResultCorrection(result, before, after, reason, now()));

        // Published results are no secret for the TPO, so here the log has the values.
        auditService.recordChange(
            userId, AuditAction.ROUND_RESULT_CORRECTED, roundId,
            RoundService.candidate(result) + " in " + round.auditLabel(),
            AuditState.of("result", before),
            AuditState.of("result", after)
                .with("reason", reason)
                .with("applicationId", applicationId)
        );
        notifier.roundResultCorrected(round, application, before, after, effect);

        switch (effect) {
            case ENDED -> {
                result.setEndedApplication(true);
                applicationService.rejectAfterRound(userId, List.of(application), because);
            }
            case REOPENED -> {
                result.setEndedApplication(false);
                applicationService.reopenAfterCorrection(userId, application, because);
                // Like somebody who is shortlisted late. requireNothingMissed() allows no other case.
                roundGate.joinOpenRound(jobId, List.of(application));
            }
            case NONE -> { }
        }

        resultRepository.flush();

        return roundService.candidates(round);
    }


    // Rules

    private void requireCorrectable(
            RecruitmentRound round, RoundResult result, CorrectResultRequest request) {

        if (!request.status().isDecided()) {
            throw new ResponseStatusException(
                HttpStatus.BAD_REQUEST, "Choose passed, failed or absent"
            );
        }
        if (!result.getVersion().equals(request.version())) {
            throw conflict("This result was changed by someone else");
        }
        if (!result.getStatus().isDecided()) {
            throw conflict("This applicant left the process before getting a result");
        }
        if (result.getStatus() == request.status()) {
            throw conflict("The applicant already has this result");
        }
        if (result.getApplication().getStatus() == ApplicationStatus.WITHDRAWN) {
            throw conflict("This applicant has withdrawn, so the result is not corrected");
        }

        if (round.getType().usesInterviews()) {
            String problem = roundService.interviewProblem(
                request.status(),
                roundService.interviews(round).getOrDefault(result.getApplication().getId(), List.of())
            );
            if (problem != null) {
                throw conflict(RoundService.candidate(result) + " " + problem);
            }
        }
    }

    /** Only for a mandatory round. An optional result decides nothing, so nothing depends on it. */
    private Effect effect(
            RecruitmentRound round, List<RecruitmentRound> rounds, RoundResult result, RoundResultStatus after) {

        Application application = result.getApplication();

        if (after == RoundResultStatus.PASSED) {
            requireNothingMissed(round, rounds, result);
            return Effect.REOPENED;
        }

        // Failed instead of absent, or the other way round. The application has ended in both cases.
        if (result.getStatus() != RoundResultStatus.PASSED) {
            return Effect.NONE;
        }

        requireNothingBuiltOnPass(round, rounds, application);

        return application.getStatus() == ApplicationStatus.SHORTLISTED ? Effect.ENDED : Effect.NONE;
    }

    /** From passed to not passed. */
    private void requireNothingBuiltOnPass(
            RecruitmentRound round, List<RecruitmentRound> rounds, Application application) {

        if (application.getStatus() == ApplicationStatus.SELECTED) {
            throw conflict("This applicant is already selected, and the selection depends on this result");
        }

        Set<Long> takenPart = resultRepository.findAllByApplication_Id(application.getId())
                .stream()
                .map(other -> other.getRound().getId())
                .collect(Collectors.toSet());

        for (RecruitmentRound later : later(round, rounds)) {
            if (takenPart.contains(later.getId())) {
                if (later.getStatus() == RoundStatus.OPEN) {
                    throw conflict(
                        "This applicant already takes part in " + later.getName() + ", because of this result. "
                            + "You can cancel that round first, or reject the applicant"
                    );
                }
                if (later.getStatus() == RoundStatus.PUBLISHED) {
                    throw conflict(
                        "This applicant already has a published result in " + later.getName()
                            + ", which depends on this one"
                    );
                }
            }
        }
    }

    /** From not passed to passed. The applicant continues only if no mandatory round was missed meanwhile. */
    private void requireNothingMissed(
            RecruitmentRound round, List<RecruitmentRound> rounds, RoundResult result) {

        if (!result.hasEndedApplication()
                || result.getApplication().getStatus() != ApplicationStatus.REJECTED) {
            throw conflict("This application was ended for another reason, so a correction cannot reopen it");
        }

        for (RecruitmentRound later : later(round, rounds)) {
            if (later.isMandatory() && later.getStatus() == RoundStatus.PUBLISHED) {
                throw conflict(
                    later.getName() + " is mandatory and already finished, so this applicant cannot continue"
                );
            }
            if (later.getStatus() == RoundStatus.OPEN && !later.getType().usesInterviews()
                    && !now().isBefore(later.getScheduledAt())) {
                throw conflict(
                    later.getName() + " has already taken place without this applicant. "
                        + "Cancel it first. Then its replacement can include everybody"
                );
            }
        }
    }

    private static List<RecruitmentRound> later(RecruitmentRound round, List<RecruitmentRound> rounds) {

        return rounds.stream()
                .filter(other -> other.getSequenceNumber() > round.getSequenceNumber())
                .toList();
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    /** The same answer for an unknown applicant and for one of another company. */
    private static ResponseStatusException candidateNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Candidate not found");
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
