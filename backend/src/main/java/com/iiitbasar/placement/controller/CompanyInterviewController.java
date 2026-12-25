package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.CompanyInterviewResponse;
import com.iiitbasar.placement.dto.CompleteInterviewRequest;
import com.iiitbasar.placement.dto.InterviewRequest;
import com.iiitbasar.placement.service.InterviewService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Interviews for the logged-in company's own applicants. */
@RestController
@RequestMapping("/api/company")
public class CompanyInterviewController {

    private final InterviewService interviewService;

    public CompanyInterviewController(InterviewService interviewService) {
        this.interviewService = interviewService;
    }

    @PostMapping("/applications/{applicationId}/interviews")
    @ResponseStatus(HttpStatus.CREATED)
    public CompanyInterviewResponse schedule(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long applicationId,
            @Valid @RequestBody InterviewRequest request) {

        return interviewService.schedule(userId(jwt), applicationId, request);
    }

    @GetMapping("/applications/{applicationId}/interviews")
    public List<CompanyInterviewResponse> getApplicationInterviews(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long applicationId) {

        return interviewService.getApplicationInterviews(userId(jwt), applicationId);
    }

    @GetMapping("/interviews")
    public List<CompanyInterviewResponse> getInterviews(
            @AuthenticationPrincipal Jwt jwt) {

        return interviewService.getCompanyInterviews(userId(jwt));
    }

    @GetMapping("/interviews/{id}")
    public CompanyInterviewResponse getInterview(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return interviewService.getCompanyInterview(userId(jwt), id);
    }

    @PutMapping("/interviews/{id}")
    public CompanyInterviewResponse reschedule(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody InterviewRequest request) {

        return interviewService.reschedule(userId(jwt), id, request);
    }

    @PatchMapping("/interviews/{id}/complete")
    public CompanyInterviewResponse complete(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody(required = false) CompleteInterviewRequest request) {

        return interviewService.complete(
            userId(jwt), id, request == null ? null : request.feedback()
        );
    }

    @PatchMapping("/interviews/{id}/cancel")
    public CompanyInterviewResponse cancel(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return interviewService.cancel(userId(jwt), id);
    }

    private Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
