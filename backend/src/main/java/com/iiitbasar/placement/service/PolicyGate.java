package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.PlacementStanding;
import com.iiitbasar.placement.entity.PlacementPolicy;
import com.iiitbasar.placement.repository.OfferRepository;
import com.iiitbasar.placement.repository.PlacementPolicyRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Where the other modules get the policy, and the facts about a student that it is applied to. */
@Component
@Transactional(propagation = Propagation.MANDATORY, readOnly = true)
public class PolicyGate {

    private final PlacementPolicyRepository policyRepository;
    private final OfferRepository offerRepository;
    private final Clock clock;

    public PolicyGate(
            PlacementPolicyRepository policyRepository,
            OfferRepository offerRepository,
            Clock clock) {

        this.policyRepository = policyRepository;
        this.offerRepository = offerRepository;
        this.clock = clock;
    }

    /** To show something. A decision that is saved needs share(). */
    public PlacementPolicy current() {
        return orMissing(policyRepository.find());
    }

    /**
     * The policy cannot change until the caller commits. It is the first lock of the whole system,
     * so call this before locking anything else.
     */
    public PlacementPolicy share() {
        return orMissing(policyRepository.findForShare());
    }

    public PlacementStanding standingOf(Long userId) {
        return offerRepository.findStanding(userId, LocalDateTime.now(clock))
                .orElse(PlacementStanding.NONE);
    }

    /** By user id. A student whom nobody has selected is missing: use PlacementStanding.NONE. */
    public Map<Long, PlacementStanding> allStandings() {
        return offerRepository.findAllStandings(LocalDateTime.now(clock))
                .stream()
                .collect(Collectors.toMap(PlacementStanding::userId, Function.identity()));
    }

    /** Why the student cannot accept one more offer. Empty if nothing speaks against it. */
    public Optional<String> acceptanceProblem(PlacementPolicy policy, PlacementStanding standing) {

        if (!policy.isAcceptanceLimitReached(standing)) {
            return Optional.empty();
        }

        int maximum = policy.getMaximumAcceptedOffers();

        return Optional.of("You have already accepted " + TextUtils.count(standing.accepted(), "offer")
            + ". The placement policy allows at most " + maximum + ", so you cannot accept another one");
    }

    static PlacementPolicy orMissing(Optional<PlacementPolicy> policy) {
        return policy.orElseThrow(() -> new IllegalStateException(
            "The placement policy is missing. Migration 011 creates its row"
        ));
    }
}
