package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.SkillsRequest;
import com.iiitbasar.placement.dto.StudentRequest;
import com.iiitbasar.placement.dto.StudentResponse;
import com.iiitbasar.placement.service.StudentService;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;

import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/students")
public class StudentController {

    private final StudentService studentService;

    public StudentController(StudentService studentService) {

        this.studentService = studentService;
    }


    @PostMapping("/me")
    public ResponseEntity<StudentResponse> createProfile(

            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody StudentRequest request) {

        Long userId = Long.valueOf(jwt.getSubject());

        StudentResponse response =
                studentService.createProfile(userId, request);

        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(response);
    }


    @GetMapping("/me")
    public ResponseEntity<StudentResponse> getProfile(
            @AuthenticationPrincipal Jwt jwt) {

        Long userId = Long.valueOf(jwt.getSubject());

        return ResponseEntity.ok(
            studentService.getProfile(userId)
        );
    }


    @PutMapping("/me")
    public ResponseEntity<StudentResponse> updateProfile(

            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody StudentRequest request) {

        Long userId = Long.valueOf(jwt.getSubject());

        return ResponseEntity.ok(
            studentService.updateProfile(userId, request)
        );
    }


    /** Separate from the profile, because skills never change its verification. */
    @PutMapping("/me/skills")
    public StudentResponse updateSkills(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody SkillsRequest request) {

        return studentService.updateSkills(
            Long.valueOf(jwt.getSubject()), request.skills()
        );
    }

    @GetMapping
    public ResponseEntity<List<StudentResponse>> getAllStudents() {

        return ResponseEntity.ok(
            studentService.getAllStudents()
        );
    }
}