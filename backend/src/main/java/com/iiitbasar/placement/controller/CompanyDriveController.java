package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.DriveDetailsResponse;
import com.iiitbasar.placement.dto.DriveResponse;
import com.iiitbasar.placement.dto.JobResponse;
import com.iiitbasar.placement.service.PlacementDriveService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Drives of the logged-in company, read only. The owner always comes from the token. */
@RestController
@RequestMapping("/api/company/drives")
public class CompanyDriveController {

    private final PlacementDriveService driveService;

    public CompanyDriveController(PlacementDriveService driveService) {
        this.driveService = driveService;
    }

    @GetMapping
    public List<DriveResponse> getDrives(@AuthenticationPrincipal Jwt jwt) {

        return driveService.getCompanyDrives(Long.valueOf(jwt.getSubject()));
    }

    @GetMapping("/{id}")
    public DriveDetailsResponse<JobResponse> getDrive(
            @AuthenticationPrincipal Jwt jwt,
            @PathVariable Long id) {

        return driveService.getCompanyDrive(Long.valueOf(jwt.getSubject()), id);
    }
}
