package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.CancelRoundRequest;
import com.iiitbasar.placement.dto.CorrectResultRequest;
import com.iiitbasar.placement.dto.RecruitmentResponse;
import com.iiitbasar.placement.dto.RoundCandidateResponse;
import com.iiitbasar.placement.dto.RoundOrderRequest;
import com.iiitbasar.placement.dto.RoundRequest;
import com.iiitbasar.placement.dto.RoundResultsRequest;
import com.iiitbasar.placement.service.RoundCorrectionService;
import com.iiitbasar.placement.service.RoundService;
import com.iiitbasar.placement.service.RoundSetupService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Recruitment rounds of the logged-in company's own jobs. Every change returns the whole process. */
@RestController
@RequestMapping("/api/company/jobs/{jobId}/rounds")
public class CompanyRoundController {

    private final RoundSetupService setupService;
    private final RoundService roundService;
    private final RoundCorrectionService correctionService;

    public CompanyRoundController(
            RoundSetupService setupService,
            RoundService roundService,
            RoundCorrectionService correctionService) {

        this.setupService = setupService;
        this.roundService = roundService;
        this.correctionService = correctionService;
    }

    @GetMapping
    public RecruitmentResponse getProcess(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long jobId) {

        return setupService.getProcess(userId(jwt), jobId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public RecruitmentResponse add(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long jobId,
            @Valid @RequestBody RoundRequest request) {

        return setupService.add(userId(jwt), jobId, request);
    }

    @PutMapping("/{roundId}")
    public RecruitmentResponse update(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long jobId,
            @PathVariable Long roundId,
            @Valid @RequestBody RoundRequest request) {

        return setupService.update(userId(jwt), jobId, roundId, request);
    }

    @DeleteMapping("/{roundId}")
    public RecruitmentResponse delete(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long jobId,
            @PathVariable Long roundId) {

        return setupService.delete(userId(jwt), jobId, roundId);
    }

    @PatchMapping("/order")
    public RecruitmentResponse reorder(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long jobId,
            @Valid @RequestBody RoundOrderRequest request) {

        return setupService.reorder(userId(jwt), jobId, request.roundIds());
    }

    @PatchMapping("/{roundId}/open")
    public RecruitmentResponse open(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long jobId,
            @PathVariable Long roundId) {

        return roundService.open(userId(jwt), jobId, roundId);
    }

    @GetMapping("/{roundId}/candidates")
    public List<RoundCandidateResponse> getCandidates(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long jobId,
            @PathVariable Long roundId) {

        return roundService.getCandidates(userId(jwt), jobId, roundId);
    }

    @PatchMapping("/{roundId}/results")
    public List<RoundCandidateResponse> saveResults(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long jobId,
            @PathVariable Long roundId,
            @Valid @RequestBody RoundResultsRequest request) {

        return roundService.saveResults(userId(jwt), jobId, roundId, request);
    }

    @PatchMapping("/{roundId}/publish")
    public RecruitmentResponse publish(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long jobId,
            @PathVariable Long roundId) {

        return roundService.publish(userId(jwt), jobId, roundId);
    }

    @PatchMapping("/{roundId}/cancel")
    public RecruitmentResponse cancel(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long jobId,
            @PathVariable Long roundId,
            @Valid @RequestBody CancelRoundRequest request) {

        return roundService.cancel(userId(jwt), jobId, roundId, request);
    }

    @PatchMapping("/{roundId}/results/{applicationId}/correct")
    public List<RoundCandidateResponse> correct(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long jobId,
            @PathVariable Long roundId,
            @PathVariable Long applicationId,
            @Valid @RequestBody CorrectResultRequest request) {

        return correctionService.correct(userId(jwt), jobId, roundId, applicationId, request);
    }

    private Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
