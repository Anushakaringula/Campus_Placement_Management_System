package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.ImportPreview;
import com.iiitbasar.placement.dto.RoundCandidateResponse;
import com.iiitbasar.placement.service.RoundResultImportService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** Results of one round of the company's own job from a CSV file. Publishing them is a separate step. */
@RestController
@RequestMapping("/api/company/jobs/{jobId}/rounds/{roundId}/results-import")
public class RoundResultImportController {

    private final RoundResultImportService importService;

    public RoundResultImportController(RoundResultImportService importService) {
        this.importService = importService;
    }

    /** With one row for every candidate of this round. */
    @GetMapping("/template")
    public ResponseEntity<byte[]> template(
            @AuthenticationPrincipal Jwt jwt, @PathVariable Long jobId, @PathVariable Long roundId) {

        return importService.template(userId(jwt), jobId, roundId).toResponse();
    }

    /** Saves nothing. */
    @PostMapping("/preview")
    public ImportPreview preview(
            @AuthenticationPrincipal Jwt jwt, @PathVariable Long jobId, @PathVariable Long roundId,
            @RequestPart MultipartFile file) {

        return importService.preview(userId(jwt), jobId, roundId, file);
    }

    /** Saves nothing. Returns the rows with problems as a CSV file. */
    @PostMapping("/problems")
    public ResponseEntity<byte[]> problems(
            @AuthenticationPrincipal Jwt jwt, @PathVariable Long jobId, @PathVariable Long roundId,
            @RequestPart MultipartFile file) {

        return importService.problems(userId(jwt), jobId, roundId, file).toResponse();
    }

    @PostMapping
    public List<RoundCandidateResponse> confirm(
            @AuthenticationPrincipal Jwt jwt, @PathVariable Long jobId, @PathVariable Long roundId,
            @RequestPart MultipartFile file,
            @RequestParam String fingerprint) {

        return importService.confirm(userId(jwt), jobId, roundId, file, fingerprint);
    }

    private static Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
