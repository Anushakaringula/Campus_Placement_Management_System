package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.ApplicationRequest;
import com.iiitbasar.placement.dto.StudentApplicationResponse;
import com.iiitbasar.placement.service.ApplicationService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** The logged-in student's own applications. */
@RestController
@RequestMapping("/api")
public class StudentApplicationController {

    private final ApplicationService applicationService;

    public StudentApplicationController(ApplicationService applicationService) {
        this.applicationService = applicationService;
    }

    @PostMapping("/jobs/{jobId}/apply")
    @ResponseStatus(HttpStatus.CREATED)
    public StudentApplicationResponse apply(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long jobId,
            @Valid @RequestBody(required = false) ApplicationRequest request) {

        String resumeUrl = request == null ? null : request.resumeUrl();

        return applicationService.apply(userId(jwt), jobId, resumeUrl);
    }

    @GetMapping("/students/me/applications")
    public List<StudentApplicationResponse> getApplications(
            @AuthenticationPrincipal Jwt jwt) {

        return applicationService.getStudentApplications(userId(jwt));
    }

    @GetMapping("/students/me/applications/{id}")
    public StudentApplicationResponse getApplication(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return applicationService.getStudentApplication(userId(jwt), id);
    }

    @PatchMapping("/students/me/applications/{id}/withdraw")
    public StudentApplicationResponse withdraw(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return applicationService.withdraw(userId(jwt), id);
    }

    private Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
