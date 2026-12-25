package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.StudentJobResponse;
import com.iiitbasar.placement.service.JobService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Open jobs, each with the logged-in student's eligibility. */
@RestController
@RequestMapping("/api/jobs")
public class StudentJobController {

    private final JobService jobService;

    public StudentJobController(JobService jobService) {
        this.jobService = jobService;
    }

    @GetMapping
    public List<StudentJobResponse> getOpenJobs(
            @AuthenticationPrincipal Jwt jwt) {

        return jobService.getOpenJobs(Long.valueOf(jwt.getSubject()));
    }

    @GetMapping("/{id}")
    public StudentJobResponse getOpenJob(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return jobService.getOpenJob(Long.valueOf(jwt.getSubject()), id);
    }
}
