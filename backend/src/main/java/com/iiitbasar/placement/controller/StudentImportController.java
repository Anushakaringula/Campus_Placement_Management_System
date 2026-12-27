package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.ImportPreview;
import com.iiitbasar.placement.dto.ImportResult;
import com.iiitbasar.placement.service.StudentImportService;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

/** The placement office creates many student accounts from one CSV file. Every upload is a form with "file". */
@RestController
@RequestMapping("/api/tpo/student-imports")
public class StudentImportController {

    private final StudentImportService importService;

    public StudentImportController(StudentImportService importService) {
        this.importService = importService;
    }

    @GetMapping("/template")
    public ResponseEntity<byte[]> template() {
        return importService.template().toResponse();
    }

    /** Saves nothing. */
    @PostMapping("/preview")
    public ImportPreview preview(@RequestPart MultipartFile file) {
        return importService.preview(file);
    }

    /** Saves nothing. Returns the rows with problems as a CSV file. */
    @PostMapping("/problems")
    public ResponseEntity<byte[]> problems(@RequestPart MultipartFile file) {
        return importService.problems(file).toResponse();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ImportResult confirm(
            @AuthenticationPrincipal Jwt jwt,
            @RequestPart MultipartFile file,
            @RequestParam String fingerprint) {

        return importService.confirm(Long.valueOf(jwt.getSubject()), file, fingerprint);
    }
}
