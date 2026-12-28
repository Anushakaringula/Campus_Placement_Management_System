package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.JobRequest;
import com.iiitbasar.placement.dto.JobResponse;
import com.iiitbasar.placement.dto.VacanciesRequest;
import com.iiitbasar.placement.service.JobService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Jobs of the logged-in company. The owner always comes from the token. */
@RestController
@RequestMapping("/api/company/jobs")
public class CompanyJobController {

    private final JobService jobService;

    public CompanyJobController(JobService jobService) {
        this.jobService = jobService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public JobResponse createJob(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody JobRequest request) {

        return jobService.createJob(userId(jwt), request);
    }

    @GetMapping
    public List<JobResponse> getJobs(@AuthenticationPrincipal Jwt jwt) {

        return jobService.getCompanyJobs(userId(jwt));
    }

    @GetMapping("/{id}")
    public JobResponse getJob(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return jobService.getCompanyJob(userId(jwt), id);
    }

    @PutMapping("/{id}")
    public JobResponse updateJob(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody JobRequest request) {

        return jobService.updateJob(userId(jwt), id, request);
    }

    @PatchMapping("/{id}/publish")
    public JobResponse publishJob(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return jobService.publishJob(userId(jwt), id);
    }

    @PatchMapping("/{id}/close")
    public JobResponse closeJob(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return jobService.closeJob(userId(jwt), id);
    }

    /** Also for published and closed jobs, which cannot be edited otherwise. */
    @PatchMapping("/{id}/vacancies")
    public JobResponse changeVacancies(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody VacanciesRequest request) {

        return jobService.changeVacancies(userId(jwt), id, request.vacancies());
    }

    private Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
