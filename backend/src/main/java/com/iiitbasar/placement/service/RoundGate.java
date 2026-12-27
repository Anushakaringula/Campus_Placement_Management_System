package com.iiitbasar.placement.service;

import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.Interview;
import com.iiitbasar.placement.entity.RecruitmentRound;
import com.iiitbasar.placement.entity.RoundResult;
import com.iiitbasar.placement.enums.RoundStatus;
import com.iiitbasar.placement.repository.RecruitmentRoundRepository;
import com.iiitbasar.placement.repository.RoundResultRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

/**
 * What the rounds of a job mean for its applications and interviews. ApplicationService and
 * InterviewService ask here, so they do not need to know how rounds work. For a job without rounds
 * every method allows everything.
 *
 * Callers hold at least a shared lock on the job row. Opening and publishing a round need the
 * exclusive lock, so the answer stays true until the caller commits.
 */
@Component
@Transactional(propagation = Propagation.MANDATORY)
public class RoundGate {

    private final RecruitmentRoundRepository roundRepository;
    private final RoundResultRepository resultRepository;
    private final PlacementNotifier notifier;

    public RoundGate(
            RecruitmentRoundRepository roundRepository,
            RoundResultRepository resultRepository,
            PlacementNotifier notifier) {

        this.roundRepository = roundRepository;
        this.resultRepository = resultRepository;
        this.notifier = notifier;
    }

    /** Final selection needs a published PASSED in every mandatory round. */
    public void requireAllPassed(Application application) {

        List<RecruitmentRound> missing = roundRepository.findNotPassed(application.getId());

        if (!missing.isEmpty()) {
            throw conflict(
                "This applicant cannot be selected yet. Mandatory rounds without a published pass: "
                    + missing.stream().map(RecruitmentRound::getName).collect(Collectors.joining(", "))
            );
        }
    }

    /** Before shortlisting. Nobody can enter a process after missing one of its mandatory rounds. */
    public void requireCanJoin(Long jobId) {

        roundRepository.findAllByJob_IdOrderBySequenceNumber(jobId)
                .stream()
                .filter(round -> round.isMandatory() && round.getStatus() == RoundStatus.PUBLISHED)
                .findFirst()
                .ifPresent(round -> {
                    throw conflict(
                        round.getName() + " is mandatory and already finished, so nobody can join the process any more"
                    );
                });
    }

    /** After shortlisting. If a round is open already, the applicants take part in it. */
    public void joinOpenRound(Long jobId, List<Application> shortlisted) {

        openRound(jobId).ifPresent(round -> {
            resultRepository.saveAll(
                shortlisted.stream().map(application -> new RoundResult(round, application)).toList()
            );
            notifier.roundOpened(round, shortlisted);
        });
    }

    /**
     * The round that a new interview belongs to, or null for a job without rounds. Only one round is
     * open at a time, so the company does not have to name it, and cannot name a wrong one.
     */
    public RecruitmentRound roundForInterview(Application application) {

        Long jobId = application.getJob().getId();

        if (roundRepository.findAllByJob_IdOrderBySequenceNumber(jobId).isEmpty()) {
            return null;
        }

        RecruitmentRound round = openRound(jobId)
                .filter(open -> open.getType().usesInterviews())
                .orElseThrow(() -> conflict(
                    "This job has recruitment rounds. Interviews can be scheduled only while an interview round is open"
                ));

        requireUndecided(round, application);

        return round;
    }

    /** An interview cannot change after the result of its candidate has been recorded. */
    public void requireInterviewCanChange(Interview interview) {

        if (interview.getRound() != null) {
            requireUndecided(interview.getRound(), interview.getApplication());
        }
    }

    private void requireUndecided(RecruitmentRound round, Application application) {

        RoundResult result = resultRepository
                .findByRound_IdAndApplication_Id(round.getId(), application.getId())
                .orElseThrow(() -> conflict("This applicant does not take part in " + round.getName()));

        if (result.getStatus().isDecided()) {
            throw conflict(
                "The result of this applicant in " + round.getName()
                    + " is already recorded. Set it back to pending first"
            );
        }
    }

    private Optional<RecruitmentRound> openRound(Long jobId) {

        return roundRepository.findAllByJob_IdOrderBySequenceNumber(jobId)
                .stream()
                .filter(round -> round.getStatus() == RoundStatus.OPEN)
                .findFirst();
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
