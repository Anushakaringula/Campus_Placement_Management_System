package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.TpoInterviewResponse;
import com.iiitbasar.placement.service.InterviewService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** The TPO monitors every interview but cannot change one. */
@RestController
@RequestMapping("/api/tpo/interviews")
public class TpoInterviewController {

    private final InterviewService interviewService;

    public TpoInterviewController(InterviewService interviewService) {
        this.interviewService = interviewService;
    }

    @GetMapping
    public List<TpoInterviewResponse> getInterviews() {
        return interviewService.getAllInterviews();
    }

    @GetMapping("/{id}")
    public TpoInterviewResponse getInterview(@PathVariable Long id) {
        return interviewService.getInterview(id);
    }
}
