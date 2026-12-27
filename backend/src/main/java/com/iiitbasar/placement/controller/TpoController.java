package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.ApplicantResponse;
import com.iiitbasar.placement.dto.CompanyCreateRequest;
import com.iiitbasar.placement.dto.CompanyResponse;
import com.iiitbasar.placement.dto.JobResponse;
import com.iiitbasar.placement.service.ApplicationService;
import com.iiitbasar.placement.service.CompanyService;
import com.iiitbasar.placement.service.JobService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Placement office endpoints. SecurityConfig allows only the TPO role here. */
@RestController
@RequestMapping("/api/tpo")
public class TpoController {

    private final CompanyService companyService;
    private final JobService jobService;
    private final ApplicationService applicationService;

    public TpoController(
            CompanyService companyService,
            JobService jobService,
            ApplicationService applicationService) {

        this.companyService = companyService;
        this.jobService = jobService;
        this.applicationService = applicationService;
    }

    @PostMapping("/companies")
    @ResponseStatus(HttpStatus.CREATED)
    public CompanyResponse createCompany(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CompanyCreateRequest request) {

        return companyService.createCompany(Long.valueOf(jwt.getSubject()), request);
    }

    @GetMapping("/companies")
    public List<CompanyResponse> getCompanies() {
        return companyService.getAllCompanies();
    }

    @GetMapping("/companies/{id}")
    public CompanyResponse getCompany(@PathVariable Long id) {
        return companyService.getCompany(id);
    }

    @GetMapping("/jobs")
    public List<JobResponse> getJobs() {
        return jobService.getAllJobs();
    }

    @GetMapping("/applications")
    public List<ApplicantResponse> getApplications() {
        return applicationService.getAllApplications();
    }

    @GetMapping("/applications/{id}")
    public ApplicantResponse getApplication(@PathVariable Long id) {
        return applicationService.getApplication(id);
    }
}
