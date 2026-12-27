package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.ResumeResponse;
import com.iiitbasar.placement.service.ResumeService;
import org.springframework.core.io.InputStreamResource;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

/** The logged-in student's own resumes. */
@RestController
@RequestMapping("/api/students/me/resumes")
public class StudentResumeController {

    private final ResumeService resumeService;

    public StudentResumeController(ResumeService resumeService) {
        this.resumeService = resumeService;
    }

    @GetMapping
    public List<ResumeResponse> getResumes(@AuthenticationPrincipal Jwt jwt) {
        return resumeService.getOwn(userId(jwt));
    }

    /** A form upload with the field "file". The first resume always becomes the default. */
    @PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public ResumeResponse upload(
            @AuthenticationPrincipal Jwt jwt,
            @RequestPart MultipartFile file,
            @RequestParam(defaultValue = "false") boolean makeDefault) {

        return resumeService.upload(userId(jwt), file, makeDefault);
    }

    @PatchMapping("/{id}/default")
    public ResumeResponse setDefault(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return resumeService.setDefault(userId(jwt), id);
    }

    @DeleteMapping("/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        resumeService.delete(userId(jwt), id);
    }

    @GetMapping("/{id}/file")
    public ResponseEntity<InputStreamResource> download(@AuthenticationPrincipal Jwt jwt, @PathVariable Long id) {
        return resumeService.openOwn(userId(jwt), id).toResponse();
    }

    private static Long userId(Jwt jwt) {
        return Long.valueOf(jwt.getSubject());
    }
}
