package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.ApplicantResponse;
import com.iiitbasar.placement.dto.ApplicantsRequest;
import com.iiitbasar.placement.dto.RejectApplicationRequest;
import com.iiitbasar.placement.service.ApplicationService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Applicants for the logged-in company's own jobs. */
@RestController
@RequestMapping("/api/company")
public class CompanyApplicationController {

    private final ApplicationService applicationService;

    public CompanyApplicationController(ApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @GetMapping("/applications")
    public List<ApplicantResponse> getApplications(
            @AuthenticationPrincipal Jwt jwt) {

        return applicationService.getCompanyApplications(userId(jwt));
    }

    @GetMapping("/jobs/{jobId}/applications")
    public List<ApplicantResponse> getJobApplications(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long jobId) {

        return applicationService.getJobApplications(userId(jwt), jobId);
    }

    @GetMapping("/applications/{id}")
    public ApplicantResponse getApplication(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return applicationService.getCompanyApplication(userId(jwt), id);
    }

    @PatchMapping("/applications/{id}/shortlist")
    public ApplicantResponse shortlist(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return applicationService.shortlist(userId(jwt), id);
    }

    @PatchMapping("/jobs/{jobId}/applications/shortlist")
    public List<ApplicantResponse> shortlistMany(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long jobId,
            @Valid @RequestBody ApplicantsRequest request) {

        return applicationService.shortlistMany(userId(jwt), jobId, request.applicationIds());
    }

    @PatchMapping("/jobs/{jobId}/applications/select")
    public List<ApplicantResponse> selectMany(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long jobId,
            @Valid @RequestBody ApplicantsRequest request) {

        return applicationService.selectMany(userId(jwt), jobId, request.applicationIds());
    }

    @PatchMapping("/applications/{id}/select")
    public ApplicantResponse select(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return applicationService.select(userId(jwt), id);
    }

    @PatchMapping("/applications/{id}/reject")
    public ApplicantResponse reject(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody RejectApplicationRequest request) {

        return applicationService.reject(userId(jwt), id, request.reason());
    }

    private Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
