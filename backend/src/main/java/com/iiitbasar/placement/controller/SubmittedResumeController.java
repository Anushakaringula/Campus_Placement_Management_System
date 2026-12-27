package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.service.ResumeService;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/**
 * The resume that belongs to an application. The id is always the application's: nobody except the
 * student can ask for a resume directly.
 */
@RestController
@RequestMapping("/api")
public class SubmittedResumeController {

    private final ResumeService resumeService;

    public SubmittedResumeController(ResumeService resumeService) {
        this.resumeService = resumeService;
    }

    @GetMapping("/company/applications/{id}/resume")
    public ResponseEntity<InputStreamResource> forCompany(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return resumeService.openForCompany(Long.valueOf(jwt.getSubject()), id).toResponse();
    }

    @GetMapping("/tpo/applications/{id}/resume")
    public ResponseEntity<InputStreamResource> forTpo(@PathVariable Long id) {
        return resumeService.openForTpo(id).toResponse();
    }
}
