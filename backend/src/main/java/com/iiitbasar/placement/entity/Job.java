package com.iiitbasar.placement.entity;

import com.iiitbasar.placement.enums.JobStatus;
import jakarta.persistence.*;
import org.hibernate.annotations.BatchSize;
import org.hibernate.annotations.Generated;
import org.hibernate.generator.EventType;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.HashSet;
import java.util.Set;

@Entity
@Table(name = "jobs")
public class Job {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @Column(nullable = false, length = 150)
    private String title;

    @Column(columnDefinition = "text")
    private String description;

    @Column(length = 150)
    private String location;

    /** Null means there is no CGPA requirement. */
    @Column(name = "minimum_cgpa", precision = 4, scale = 2)
    private BigDecimal minimumCgpa;

    // Null, or an empty set, means that the company did not set this rule.

    @Column(name = "minimum_tenth_percentage", precision = 5, scale = 2)
    private BigDecimal minimumTenthPercentage;

    /** Applies to whichever of 12th, PUC or Diploma the student completed. */
    @Column(name = "minimum_pre_degree_percentage", precision = 5, scale = 2)
    private BigDecimal minimumPreDegreePercentage;

    @Column(name = "maximum_active_backlogs")
    private Integer maximumActiveBacklogs;

    @Column(name = "maximum_total_backlogs")
    private Integer maximumTotalBacklogs;

    // @BatchSize loads these for 50 jobs at a time, so a list does not run queries for each job.

    @ElementCollection
    @CollectionTable(name = "job_graduation_years", joinColumns = @JoinColumn(name = "job_id"))
    @Column(name = "graduation_year", nullable = false)
    @BatchSize(size = 50)
    private Set<Integer> graduationYears = new HashSet<>();

    @ManyToMany
    @JoinTable(name = "job_eligible_branches",
            joinColumns = @JoinColumn(name = "job_id"),
            inverseJoinColumns = @JoinColumn(name = "branch_code"))
    @BatchSize(size = 50)
    private Set<Branch> eligibleBranches = new HashSet<>();

    /** A student needs all of them. */
    @ElementCollection
    @CollectionTable(name = "job_required_skills", joinColumns = @JoinColumn(name = "job_id"))
    @Column(name = "skill", nullable = false, length = 50)
    @BatchSize(size = 50)
    private Set<String> requiredSkills = new HashSet<>();

    /** Annual compensation in INR. */
    @Column(precision = 10, scale = 2)
    private BigDecimal salary;

    /** How many people the job is for. Null for a draft, and for a job from before this was asked. */
    private Integer vacancies;

    /** Applications are accepted up to and including this date. */
    @Column(name = "application_deadline")
    private LocalDate applicationDeadline;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private JobStatus status;

    @Generated(event = EventType.INSERT)
    @Column(name = "created_at", insertable = false, updatable = false)
    private LocalDateTime createdAt;

    /** Null for a standalone job. The drive always belongs to the same company. */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "drive_id")
    private PlacementDrive drive;

    public Job() {
    }

    public Long getId() {
        return id;
    }

    public Company getCompany() {
        return company;
    }

    public void setCompany(Company company) {
        this.company = company;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public BigDecimal getMinimumCgpa() {
        return minimumCgpa;
    }

    public void setMinimumCgpa(BigDecimal minimumCgpa) {
        this.minimumCgpa = minimumCgpa;
    }

    public BigDecimal getMinimumTenthPercentage() {
        return minimumTenthPercentage;
    }

    public void setMinimumTenthPercentage(BigDecimal minimumTenthPercentage) {
        this.minimumTenthPercentage = minimumTenthPercentage;
    }

    public BigDecimal getMinimumPreDegreePercentage() {
        return minimumPreDegreePercentage;
    }

    public void setMinimumPreDegreePercentage(BigDecimal minimumPreDegreePercentage) {
        this.minimumPreDegreePercentage = minimumPreDegreePercentage;
    }

    public Integer getMaximumActiveBacklogs() {
        return maximumActiveBacklogs;
    }

    public void setMaximumActiveBacklogs(Integer maximumActiveBacklogs) {
        this.maximumActiveBacklogs = maximumActiveBacklogs;
    }

    public Integer getMaximumTotalBacklogs() {
        return maximumTotalBacklogs;
    }

    public void setMaximumTotalBacklogs(Integer maximumTotalBacklogs) {
        this.maximumTotalBacklogs = maximumTotalBacklogs;
    }

    public Set<Integer> getGraduationYears() {
        return graduationYears;
    }

    public void setGraduationYears(Collection<Integer> graduationYears) {
        replace(this.graduationYears, graduationYears);
    }

    public Set<Branch> getEligibleBranches() {
        return eligibleBranches;
    }

    public void setEligibleBranches(Collection<Branch> eligibleBranches) {
        replace(this.eligibleBranches, eligibleBranches);
    }

    public Set<String> getRequiredSkills() {
        return requiredSkills;
    }

    public void setRequiredSkills(Collection<String> requiredSkills) {
        replace(this.requiredSkills, requiredSkills);
    }

    /** Changes the managed set, so Hibernate writes only the difference. */
    private static <T> void replace(Set<T> saved, Collection<T> wanted) {
        saved.retainAll(wanted);
        saved.addAll(wanted);
    }

    public BigDecimal getSalary() {
        return salary;
    }

    public void setSalary(BigDecimal salary) {
        this.salary = salary;
    }

    public Integer getVacancies() {
        return vacancies;
    }

    public void setVacancies(Integer vacancies) {
        this.vacancies = vacancies;
    }

    public LocalDate getApplicationDeadline() {
        return applicationDeadline;
    }

    public void setApplicationDeadline(LocalDate applicationDeadline) {
        this.applicationDeadline = applicationDeadline;
    }

    public JobStatus getStatus() {
        return status;
    }

    public void setStatus(JobStatus status) {
        this.status = status;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public PlacementDrive getDrive() {
        return drive;
    }

    public void setDrive(PlacementDrive drive) {
        this.drive = drive;
    }
}
