package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.OfferQuery;
import com.iiitbasar.placement.dto.OfferRequest;
import com.iiitbasar.placement.dto.OfferResponse;
import com.iiitbasar.placement.dto.OfferSummary;
import com.iiitbasar.placement.dto.PageResponse;
import com.iiitbasar.placement.entity.Application;
import com.iiitbasar.placement.entity.Job;
import com.iiitbasar.placement.entity.Offer;
import com.iiitbasar.placement.entity.PlacementPolicy;
import com.iiitbasar.placement.enums.ApplicationStatus;
import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.enums.OfferStatus;
import com.iiitbasar.placement.exception.InvalidFieldsException;
import com.iiitbasar.placement.repository.ApplicationRepository;
import com.iiitbasar.placement.repository.JobRepository;
import com.iiitbasar.placement.repository.OfferRepository;
import com.iiitbasar.placement.repository.StudentRepository;
import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Path;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.BiConsumer;
import java.util.function.Consumer;

/**
 * Job offers. Every change locks the offer row first, so of two answers that arrive together the
 * second one sees what the first one did. The project's lock order is student, application, offer.
 *
 * An offer never changes its application: SELECTED stays SELECTED, whatever the student answers.
 */
@Service
public class OfferService {

    private final OfferRepository offerRepository;
    private final ApplicationRepository applicationRepository;
    private final JobRepository jobRepository;
    private final StudentRepository studentRepository;
    private final PolicyGate policyGate;
    private final AuditService auditService;
    private final PlacementNotifier notifier;
    private final Clock clock;

    public OfferService(
            OfferRepository offerRepository,
            ApplicationRepository applicationRepository,
            JobRepository jobRepository,
            StudentRepository studentRepository,
            PolicyGate policyGate,
            AuditService auditService,
            PlacementNotifier notifier,
            Clock clock) {

        this.offerRepository = offerRepository;
        this.applicationRepository = applicationRepository;
        this.jobRepository = jobRepository;
        this.studentRepository = studentRepository;
        this.policyGate = policyGate;
        this.auditService = auditService;
        this.notifier = notifier;
        this.clock = clock;
    }


    // Company: userId always comes from the JWT

    @Transactional(readOnly = true)
    public List<OfferResponse> getCompanyOffers(Long userId) {
        return toResponses(offerRepository.findAllByCompanyUser(userId));
    }

    @Transactional(readOnly = true)
    public OfferResponse getCompanyOffer(Long userId, Long id) {
        return toResponse(orNotFound(offerRepository.findByCompanyUser(id, userId)));
    }

    /** Every offer of one applicant, newest first. */
    @Transactional(readOnly = true)
    public List<OfferResponse> getApplicationOffers(Long userId, Long applicationId) {

        applicationRepository.findJobIdByCompanyUser(applicationId, userId)
                .orElseThrow(OfferService::applicationNotFound);

        return toResponses(offerRepository.findAllByApplicationAndCompanyUser(applicationId, userId));
    }

    @Transactional
    public OfferResponse release(Long userId, Long applicationId, OfferRequest request) {

        // Releases for the same job run one after the other, so two of them cannot take the same last place.
        Job job = applicationRepository.findJobIdByCompanyUser(applicationId, userId)
                .flatMap(jobId -> jobRepository.findOwnedForUpdate(jobId, userId))
                .orElseThrow(OfferService::applicationNotFound);
        Application application = applicationRepository.lockByCompanyUser(applicationId, userId)
                .orElseThrow(OfferService::applicationNotFound);

        if (application.getStatus() != ApplicationStatus.SELECTED) {
            throw conflict("Only a selected applicant can get an offer");
        }

        // Read after the locks, because waiting for them can take a moment.
        LocalDateTime now = now();
        LocalDateTime deadline = request.acceptanceDeadline().truncatedTo(ChronoUnit.MINUTES);
        requireValidDates(request, deadline, now);

        // Those that the background task has not come to yet. They give back their places. Written
        // before the new offer, because the database allows only one active offer per application.
        offerRepository.lockOverdueOfJob(job.getId(), now).forEach(this::expire);
        offerRepository.flush();

        offerRepository.lockActive(applicationId).ifPresent(active -> {
            throw conflict(active.getStatus() == OfferStatus.ACCEPTED
                ? "This student has already accepted your offer"
                : "This applicant already has an offer that is waiting for an answer. Revoke it first");
        });
        requireFreePlace(job, now);

        Offer offer = offerRepository.saveAndFlush(new Offer(
            application,
            TextUtils.tidy(request.jobTitle()),
            request.annualCompensation(),
            request.employmentType(),
            request.workLocation().trim(),
            request.joiningDate(),
            deadline,
            TextUtils.trimToNull(request.additionalInstructions()),
            now
        ));

        auditService.recordCreated(
            userId, AuditAction.OFFER_RELEASED, offer.getId(), auditLabel(offer),
            AuditState.of("status", offer.getStatus())
                .with("applicationId", applicationId)
                .with("jobTitle", offer.getJobTitle())
                .with("annualCompensation", offer.getAnnualCompensation())
                .with("employmentType", offer.getEmploymentType())
                .with("workLocation", offer.getWorkLocation())
                .with("joiningDate", offer.getJoiningDate())
                .with("acceptanceDeadline", offer.getAcceptanceDeadline())
                .with("additionalInstructions", offer.getAdditionalInstructions())
        );
        notifier.offerReleased(offer);

        return toResponse(offer);
    }

    /** Only before the student has answered. An accepted offer is an agreement. */
    @Transactional
    public OfferResponse revoke(Long userId, Long id, String reason) {

        return close(
            userId, orNotFound(offerRepository.lockByCompanyUser(id, userId)), AuditAction.OFFER_REVOKED,
            (offer, now) -> offer.revoke(now, reason.trim()), notifier::offerRevoked
        );
    }


    // Student: userId always comes from the JWT

    @Transactional(readOnly = true)
    public List<OfferResponse> getStudentOffers(Long userId) {
        return toResponses(offerRepository.findAllByStudentUser(userId));
    }

    @Transactional(readOnly = true)
    public OfferResponse getStudentOffer(Long userId, Long id) {
        return toResponse(orNotFound(offerRepository.findByStudentUser(id, userId)));
    }

    @Transactional
    public OfferResponse accept(Long userId, Long id) {

        // The policy cannot change, and a student's acceptances run one after the other. So the
        // number of accepted offers that is checked below stays true until the commit.
        PlacementPolicy policy = policyGate.share();
        studentRepository.findByUserIdForUpdate(userId);

        return close(
            userId, orNotFound(offerRepository.lockByStudentUser(id, userId)), AuditAction.OFFER_ACCEPTED,
            (offer, now) -> {
                // After the check of this offer's own state, which explains more.
                policyGate.acceptanceProblem(policy, policyGate.standingOf(userId)).ifPresent(problem -> {
                    throw conflict(problem);
                });
                offer.accept(now);
            },
            notifier::offerAccepted
        );
    }

    @Transactional
    public OfferResponse decline(Long userId, Long id, String reason) {

        return close(
            userId, orNotFound(offerRepository.lockByStudentUser(id, userId)), AuditAction.OFFER_DECLINED,
            (offer, now) -> offer.decline(now, TextUtils.trimToNull(reason)), notifier::offerDeclined
        );
    }


    // Background task

    /** Closes up to `limit` offers whose deadline has passed. Returns how many it closed. */
    @Transactional
    public int expireOverdue(int limit) {

        List<Offer> overdue = offerRepository.lockOverdue(now(), limit);
        overdue.forEach(this::expire);

        return overdue.size();
    }

    private void expire(Offer offer) {

        offer.expire();

        auditService.recordSystemStatus(
            AuditAction.OFFER_EXPIRED, offer.getId(), auditLabel(offer),
            OfferStatus.RELEASED, OfferStatus.EXPIRED
        );
        notifier.offerExpired(offer);
    }


    // TPO: read only

    @Transactional(readOnly = true)
    public PageResponse<OfferResponse> search(OfferQuery query) {

        LocalDateTime now = now();

        return PageResponse.of(
            offerRepository.findAll(
                matching(query, now),
                PageRequest.of(query.page(), query.size(), Sort.by(Sort.Direction.DESC, "id"))
            ),
            offer -> OfferResponse.of(offer, now)
        );
    }

    @Transactional(readOnly = true)
    public OfferResponse getOffer(Long id) {
        return toResponse(orNotFound(offerRepository.findWithDetails(id)));
    }

    /** REPEATABLE_READ gives both queries the same snapshot, so the numbers agree with each other. */
    @Transactional(readOnly = true, isolation = Isolation.REPEATABLE_READ)
    public OfferSummary getSummary() {
        return new OfferSummary(offerRepository.countAll(now()), applicationRepository.countSelectedStudents());
    }

    /** Only the filters that were chosen become conditions. Every value is a bound parameter. */
    private static Specification<Offer> matching(OfferQuery query, LocalDateTime now) {

        return (offer, criteria, cb) -> {

            List<Predicate> all = new ArrayList<>();
            Path<Application> application = offer.get("application");

            if (query.companyId() != null) {
                all.add(cb.equal(application.get("job").get("company").get("id"), query.companyId()));
            }
            if (query.branch() != null && !query.branch().isBlank()) {
                // As on the dashboard: an older profile without a standard branch counts under its own text.
                var student = offer.join("application").join("student");
                all.add(cb.equal(
                    cb.coalesce(
                        student.join("standardBranch", JoinType.LEFT).<String>get("code"),
                        cb.upper(student.get("branch"))
                    ),
                    query.branch().trim().toUpperCase(Locale.ROOT)
                ));
            }
            if (query.search() != null && !query.search().isBlank()) {
                String pattern = TextUtils.containsPattern(query.search());
                all.add(cb.or(
                    cb.like(cb.lower(application.get("student").get("user").get("name")), pattern, '\\'),
                    cb.like(cb.lower(application.get("student").get("rollNumber")), pattern, '\\')
                ));
            }
            if (query.status() != null) {
                // The same rule as Offer.statusAt().
                Predicate saved = cb.equal(offer.get("status"), query.status());
                Predicate waiting = cb.equal(offer.get("status"), OfferStatus.RELEASED);
                Predicate overdue = cb.lessThanOrEqualTo(offer.get("acceptanceDeadline"), now);

                all.add(switch (query.status()) {
                    case RELEASED -> cb.and(waiting, cb.not(overdue));
                    case EXPIRED -> cb.or(saved, cb.and(waiting, overdue));
                    case ACCEPTED, DECLINED, REVOKED -> saved;
                });
            }

            return cb.and(all.toArray(Predicate[]::new));
        };
    }


    // Rules

    /** The job is locked, and only a release can add an offer. A place that is given back at this moment may still count. */
    private void requireFreePlace(Job job, LocalDateTime now) {

        if (job.getVacancies() == null) {
            throw conflict("Set the number of vacancies of this job before you release an offer");
        }

        long used = offerRepository.countUsedPlaces(job.getId(), now);

        if (used >= job.getVacancies()) {
            throw conflict(
                "All places of this job are used: " + used + " of " + job.getVacancies()
                    + ". Change the number of vacancies, or wait until an offer is declined, revoked or expired"
            );
        }
    }

    /** The offer is locked, so its status cannot change between this check and the commit. */
    private OfferResponse close(
            Long userId, Offer offer, AuditAction action,
            BiConsumer<Offer, LocalDateTime> change, Consumer<Offer> notify) {

        // Read once, after the lock, so the check and the saved time cannot disagree.
        LocalDateTime now = now();

        String problem = switch (offer.statusAt(now)) {
            case RELEASED -> null;
            case ACCEPTED -> "This offer is already accepted";
            case DECLINED -> "This offer is already declined";
            case EXPIRED -> "The acceptance deadline has passed, so this offer has expired";
            case REVOKED -> "The company has revoked this offer";
        };
        if (problem != null) {
            throw conflict(problem);
        }

        change.accept(offer, now);

        auditService.recordChange(
            userId, action, offer.getId(), auditLabel(offer),
            AuditState.of("status", OfferStatus.RELEASED).with("reason", null),
            AuditState.of("status", offer.getStatus()).with("reason", offer.getReason())
        );
        notify.accept(offer);

        return toResponse(offer);
    }

    private static void requireValidDates(OfferRequest request, LocalDateTime deadline, LocalDateTime now) {

        Map<String, String> errors = new LinkedHashMap<>();

        if (!deadline.isAfter(now)) {
            errors.put("acceptanceDeadline", "The acceptance deadline must be in the future");
        }
        if (request.joiningDate().isBefore(deadline.toLocalDate())) {
            errors.put("joiningDate", "The joining date cannot be before the acceptance deadline");
        }

        if (!errors.isEmpty()) {
            throw new InvalidFieldsException("Check the dates of the offer", errors);
        }
    }

    private static String auditLabel(Offer offer) {

        Application application = offer.getApplication();

        return offer.getJobTitle() + " for " + application.getStudent().getUser().getName()
                + " (" + application.getJob().getCompany().getCompanyName() + ")";
    }

    private List<OfferResponse> toResponses(List<Offer> offers) {
        LocalDateTime now = now();
        return offers.stream().map(offer -> OfferResponse.of(offer, now)).toList();
    }

    private OfferResponse toResponse(Offer offer) {
        return OfferResponse.of(offer, now());
    }

    private LocalDateTime now() {
        return LocalDateTime.now(clock);
    }

    /** 404 rather than 403, so nobody can learn which ids exist. */
    private static Offer orNotFound(Optional<Offer> offer) {
        return offer.orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Offer not found"));
    }

    private static ResponseStatusException applicationNotFound() {
        return new ResponseStatusException(HttpStatus.NOT_FOUND, "Application not found");
    }

    private static ResponseStatusException conflict(String message) {
        return new ResponseStatusException(HttpStatus.CONFLICT, message);
    }
}
