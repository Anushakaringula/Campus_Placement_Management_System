package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.TpoRecruitmentResponse;
import com.iiitbasar.placement.dto.TpoRecruitmentSummary;
import com.iiitbasar.placement.service.RoundProgressService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** The TPO follows the rounds of every job but cannot change one. */
@RestController
@RequestMapping("/api/tpo/recruitment")
public class TpoRecruitmentController {

    private final RoundProgressService progressService;

    public TpoRecruitmentController(RoundProgressService progressService) {
        this.progressService = progressService;
    }

    @GetMapping
    public List<TpoRecruitmentSummary> getAll() {
        return progressService.getAll();
    }

    @GetMapping("/{jobId}")
    public TpoRecruitmentResponse get(@PathVariable Long jobId) {
        return progressService.get(jobId);
    }
}
