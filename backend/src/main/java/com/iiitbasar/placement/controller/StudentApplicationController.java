package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.ApplicationRequest;
import com.iiitbasar.placement.dto.StudentApplicationResponse;
import com.iiitbasar.placement.dto.StudentRoundResponse;
import com.iiitbasar.placement.service.ApplicationService;
import com.iiitbasar.placement.service.RoundProgressService;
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
    private final RoundProgressService roundProgressService;

    public StudentApplicationController(
            ApplicationService applicationService,
            RoundProgressService roundProgressService) {

        this.applicationService = applicationService;
        this.roundProgressService = roundProgressService;
    }

    @PostMapping("/jobs/{jobId}/apply")
    @ResponseStatus(HttpStatus.CREATED)
    public StudentApplicationResponse apply(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long jobId,
            @Valid @RequestBody(required = false) ApplicationRequest request) {

        return applicationService.apply(
            userId(jwt), jobId, request == null ? new ApplicationRequest(null, null) : request
        );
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

    /** The recruitment process of one application. Empty if the job has no rounds. */
    @GetMapping("/students/me/applications/{id}/rounds")
    public List<StudentRoundResponse> getRounds(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return roundProgressService.getStudentRounds(userId(jwt), id);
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
