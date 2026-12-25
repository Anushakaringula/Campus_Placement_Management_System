package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.StudentInterviewResponse;
import com.iiitbasar.placement.service.InterviewService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** The logged-in student's own interviews, read only. */
@RestController
@RequestMapping("/api/students/me/interviews")
public class StudentInterviewController {

    private final InterviewService interviewService;

    public StudentInterviewController(InterviewService interviewService) {
        this.interviewService = interviewService;
    }

    @GetMapping
    public List<StudentInterviewResponse> getInterviews(
            @AuthenticationPrincipal Jwt jwt) {

        return interviewService.getStudentInterviews(Long.valueOf(jwt.getSubject()));
    }

    @GetMapping("/{id}")
    public StudentInterviewResponse getInterview(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return interviewService.getStudentInterview(Long.valueOf(jwt.getSubject()), id);
    }
}
