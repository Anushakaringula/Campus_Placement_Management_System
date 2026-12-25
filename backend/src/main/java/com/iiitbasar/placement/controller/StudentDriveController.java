package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.DriveDetailsResponse;
import com.iiitbasar.placement.dto.DriveResponse;
import com.iiitbasar.placement.dto.StudentJobResponse;
import com.iiitbasar.placement.service.PlacementDriveService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Scheduled and ongoing drives, with the logged-in student's eligibility for each job. */
@RestController
@RequestMapping("/api/drives")
public class StudentDriveController {

    private final PlacementDriveService driveService;

    public StudentDriveController(PlacementDriveService driveService) {
        this.driveService = driveService;
    }

    @GetMapping
    public List<DriveResponse> getDrives() {
        return driveService.getStudentDrives();
    }

    @GetMapping("/{id}")
    public DriveDetailsResponse<StudentJobResponse> getDrive(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return driveService.getStudentDrive(Long.valueOf(jwt.getSubject()), id);
    }
}
