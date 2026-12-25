package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.RejectStudentRequest;
import com.iiitbasar.placement.dto.StudentResponse;
import com.iiitbasar.placement.dto.VerifyStudentRequest;
import com.iiitbasar.placement.service.StudentService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** The TPO reviews student profiles. The reviewer always comes from the token. */
@RestController
@RequestMapping("/api/tpo/students")
public class StudentVerificationController {

    private final StudentService studentService;

    public StudentVerificationController(StudentService studentService) {
        this.studentService = studentService;
    }

    @GetMapping("/{id}")
    public StudentResponse getStudent(@PathVariable Long id) {
        return studentService.getStudent(id);
    }

    @PatchMapping("/{id}/verify")
    public StudentResponse verify(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody VerifyStudentRequest request) {

        return studentService.verify(Long.valueOf(jwt.getSubject()), id, request);
    }

    @PatchMapping("/{id}/reject")
    public StudentResponse reject(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id,
            @Valid @RequestBody RejectStudentRequest request) {

        return studentService.reject(
            Long.valueOf(jwt.getSubject()), id, request.reason()
        );
    }
}
