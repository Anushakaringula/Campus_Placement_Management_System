package com.iiitbasar.placement.entity;

import com.iiitbasar.placement.dto.PlacementStanding;
import com.iiitbasar.placement.enums.PlacedStudentRule;
import com.iiitbasar.placement.enums.PlacementStart;
import jakarta.persistence.CollectionTable;
import jakarta.persistence.Column;
import jakarta.persistence.ElementCollection;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

/**
 * The one placement policy. Migration 011 creates its row, and nothing adds or deletes one.
 * A new object holds the same values as that row: the rules from before policies existed.
 */
@Entity
@Table(name = "placement_policies")
public class PlacementPolicy {

    public static final Long ID = 1L;

    @Id
    private Long id = ID;

    @Enumerated(EnumType.STRING)
    @Column(name = "placement_starts_at", nullable = false, length = 20)
    private PlacementStart placementStartsAt = PlacementStart.SELECTION;

    @Enumerated(EnumType.STRING)
    @Column(name = "placed_students", nullable = false, length = 20)
    private PlacedStudentRule placedStudents = PlacedStudentRule.NO_JOBS;

    /** Null means no limit. */
    @Column(name = "maximum_accepted_offers")
    private Integer maximumAcceptedOffers;

    /** In INR per year. */
    @Column(name = "dream_minimum_salary", precision = 10, scale = 2)
    private BigDecimal dreamMinimumSalary;

    /** In percent, compared with the best accepted package. */
    @Column(name = "dream_minimum_increase", precision = 6, scale = 2)
    private BigDecimal dreamMinimumIncrease;

    @Column(name = "verification_required", nullable = false)
    private boolean verificationRequired = true;

    /** The batches that take part. Empty means every batch. */
    @ElementCollection
    @CollectionTable(name = "placement_policy_years", joinColumns = @JoinColumn(name = "policy_id"))
    @Column(name = "graduation_year", nullable = false)
    private Set<Integer> graduationYears = new HashSet<>();

    @Version
    @Column(nullable = false)
    private long version;

    /** Null until the TPO changes the policy for the first time. */
    @Column(name = "updated_at")
    private LocalDateTime updatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "updated_by")
    private User updatedBy;


    // What the settings mean. EligibilityService and OfferService ask here, so both use the same meaning.

    public boolean isPlaced(PlacementStanding standing) {
        return switch (placementStartsAt) {
            case SELECTION -> standing.selections() > 0;
            case OFFER_ACCEPTANCE -> standing.accepted() > 0;
        };
    }

    /** An older policy may have allowed more, so the number can already be above the maximum. */
    public boolean isAcceptanceLimitReached(PlacementStanding standing) {
        return maximumAcceptedOffers != null && standing.accepted() >= maximumAcceptedOffers;
    }

    public boolean includesBatch(Integer graduationYear) {
        return graduationYears.isEmpty() || graduationYears.contains(graduationYear);
    }


    public PlacementStart getPlacementStartsAt() {
        return placementStartsAt;
    }

    public PlacedStudentRule getPlacedStudents() {
        return placedStudents;
    }

    public Integer getMaximumAcceptedOffers() {
        return maximumAcceptedOffers;
    }

    public BigDecimal getDreamMinimumSalary() {
        return dreamMinimumSalary;
    }

    public BigDecimal getDreamMinimumIncrease() {
        return dreamMinimumIncrease;
    }

    public boolean isVerificationRequired() {
        return verificationRequired;
    }

    public Set<Integer> getGraduationYears() {
        return graduationYears;
    }

    public long getVersion() {
        return version;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }

    public User getUpdatedBy() {
        return updatedBy;
    }

    public void setPlacementRules(PlacementStart placementStartsAt, PlacedStudentRule placedStudents, Integer maximumAcceptedOffers) {
        this.placementStartsAt = placementStartsAt;
        this.placedStudents = placedStudents;
        this.maximumAcceptedOffers = maximumAcceptedOffers;
    }

    public void setDream(BigDecimal minimumSalary, BigDecimal minimumIncrease) {
        this.dreamMinimumSalary = minimumSalary;
        this.dreamMinimumIncrease = minimumIncrease;
    }

    public void setVerificationRequired(boolean verificationRequired) {
        this.verificationRequired = verificationRequired;
    }

    /** Changes the managed set, so Hibernate writes only the difference. */
    public void setGraduationYears(Collection<Integer> years) {
        graduationYears.retainAll(years);
        graduationYears.addAll(years);
    }

    public void markUpdated(User editor, LocalDateTime now) {
        this.updatedBy = editor;
        this.updatedAt = now;
    }
}
