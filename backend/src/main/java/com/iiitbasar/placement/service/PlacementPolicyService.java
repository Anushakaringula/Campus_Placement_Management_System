package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.PlacementStanding;
import com.iiitbasar.placement.dto.PolicyRequest;
import com.iiitbasar.placement.dto.PolicyResponse;
import com.iiitbasar.placement.dto.StudentPolicyResponse;
import com.iiitbasar.placement.entity.PlacementPolicy;
import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.enums.PlacedStudentRule;
import com.iiitbasar.placement.enums.PlacementStart;
import com.iiitbasar.placement.exception.InvalidFieldsException;
import com.iiitbasar.placement.repository.PlacementPolicyRepository;
import com.iiitbasar.placement.repository.StudentRepository;
import com.iiitbasar.placement.repository.UserRepository;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Shows and changes the placement policy.
 *
 * A change takes an exclusive lock on the policy row. Applying and accepting an offer hold a shared
 * lock on it, so each of them is decided completely by the old policy or completely by the new one.
 * Nothing that was decided before is touched: applications, rounds, selections and accepted offers stay.
 */
@Service
public class PlacementPolicyService {

    private static final String LABEL = "Placement policy";

    private final PlacementPolicyRepository policyRepository;
    private final StudentRepository studentRepository;
    private final UserRepository userRepository;
    private final PolicyGate policyGate;
    private final AuditService auditService;
    private final PlacementNotifier notifier;
    private final Clock clock;

    public PlacementPolicyService(
            PlacementPolicyRepository policyRepository,
            StudentRepository studentRepository,
            UserRepository userRepository,
            PolicyGate policyGate,
            AuditService auditService,
            PlacementNotifier notifier,
            Clock clock) {

        this.policyRepository = policyRepository;
        this.studentRepository = studentRepository;
        this.userRepository = userRepository;
        this.policyGate = policyGate;
        this.auditService = auditService;
        this.notifier = notifier;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PolicyResponse get() {
        return PolicyResponse.forTpo(policyGate.current());
    }

    /** userId comes from the JWT. */
    @Transactional(readOnly = true)
    public StudentPolicyResponse getForStudent(Long userId) {

        PlacementPolicy policy = policyGate.current();
        PlacementStanding standing = policyGate.standingOf(userId);

        return new StudentPolicyResponse(
            PolicyResponse.forStudent(policy),
            standing,
            policy.isPlaced(standing),
            policyGate.acceptanceProblem(policy, standing).orElse(null)
        );
    }

    @Transactional
    public PolicyResponse update(Long userId, PolicyRequest request) {

        requireConsistent(request);

        // Waits for applications and acceptances that are being decided by the old policy.
        PlacementPolicy policy = PolicyGate.orMissing(policyRepository.findForUpdate());

        if (policy.getVersion() != request.version()) {
            throw new ResponseStatusException(
                HttpStatus.CONFLICT,
                "The placement policy was changed after you opened this page. Check the present policy and try again"
            );
        }

        AuditState placementBefore = placementState(policy);
        AuditState before = state(policy);
        boolean verificationBefore = policy.isVerificationRequired();
        Set<Integer> yearsInUse = studentRepository.findGraduationYears();
        Set<Integer> affectedYears = new HashSet<>(yearsInUse);
        affectedYears.removeIf(year -> policy.includesBatch(year) == includes(request.graduationYears(), year));

        policy.setPlacementRules(
            request.placementStartsAt(), request.placedStudents(), request.maximumAcceptedOffers()
        );
        policy.setDream(request.dreamMinimumSalary(), request.dreamMinimumIncrease());
        policy.setVerificationRequired(request.verificationRequired());
        policy.setGraduationYears(request.graduationYears());

        // Saving the same policy again changes nothing, and nobody is told.
        if (!auditService.recordChange(
                userId, AuditAction.POLICY_UPDATED, PlacementPolicy.ID, LABEL, before, state(policy))) {
            return PolicyResponse.forTpo(policy);
        }

        policy.markUpdated(userRepository.getReferenceById(userId), LocalDateTime.now(clock));
        // Now, so that the response has the new version.
        policyRepository.flush();

        notifier.policyChanged(affectedStudents(
            placementState(policy).differsFrom(placementBefore),
            policy.isVerificationRequired() != verificationBefore,
            affectedYears
        ));

        return PolicyResponse.forTpo(policy);
    }

    /** Only students for whom the change makes a difference now. Everybody can always read the policy. */
    private Set<Long> affectedStudents(boolean placement, boolean verification, Set<Integer> years) {

        Set<Long> userIds = new HashSet<>();

        if (placement) {
            userIds.addAll(studentRepository.findUserIdsOfSelected());
        }
        if (verification) {
            userIds.addAll(studentRepository.findUserIdsWaitingForReview());
        }
        if (!years.isEmpty()) {
            userIds.addAll(studentRepository.findUserIdsByGraduationYears(years));
        }

        return userIds;
    }

    private static boolean includes(List<Integer> years, Integer year) {
        return years.isEmpty() || years.contains(year);
    }

    /** Settings that are valid alone, but not together. The database checks the same rules again. */
    private static void requireConsistent(PolicyRequest request) {

        Map<String, String> errors = new LinkedHashMap<>();

        boolean dream = request.placedStudents() == PlacedStudentRule.DREAM_JOBS;
        boolean fromAcceptance = request.placementStartsAt() == PlacementStart.OFFER_ACCEPTANCE;

        if (dream && request.dreamMinimumSalary() == null && request.dreamMinimumIncrease() == null) {
            errors.put("dreamMinimumSalary", "Enter a minimum salary, a minimum increase, or both");
        }
        if (!dream && request.dreamMinimumSalary() != null) {
            errors.put("dreamMinimumSalary", "Only used when placed students can apply for dream jobs");
        }
        if (!dream && request.dreamMinimumIncrease() != null) {
            errors.put("dreamMinimumIncrease", "Only used when placed students can apply for dream jobs");
        }
        if (dream && !fromAcceptance && request.dreamMinimumIncrease() != null) {
            errors.put("dreamMinimumIncrease",
                "An increase is compared with an accepted offer, but a selected student may not have one. "
                    + "Leave it empty, or let restrictions begin at offer acceptance");
        }
        if (fromAcceptance && request.placedStudents() != PlacedStudentRule.NO_JOBS
                && request.maximumAcceptedOffers() != null && request.maximumAcceptedOffers() == 1) {
            errors.put("maximumAcceptedOffers",
                "Placed students have already accepted 1 offer, so they could apply but never accept. "
                    + "Allow at least 2, or do not let placed students apply");
        }

        if (!errors.isEmpty()) {
            throw new InvalidFieldsException("These settings do not fit together", errors);
        }
    }

    /** The settings that matter only for students whom a company has selected. */
    private static AuditState placementState(PlacementPolicy policy) {
        return AuditState.of("placementStartsAt", policy.getPlacementStartsAt())
                .with("placedStudents", policy.getPlacedStudents())
                .with("maximumAcceptedOffers", policy.getMaximumAcceptedOffers())
                .with("dreamMinimumSalary", policy.getDreamMinimumSalary())
                .with("dreamMinimumIncrease", policy.getDreamMinimumIncrease());
    }

    private static AuditState state(PlacementPolicy policy) {
        return placementState(policy)
                .with("verificationRequired", policy.isVerificationRequired())
                .with("graduationYears", policy.getGraduationYears());
    }
}
