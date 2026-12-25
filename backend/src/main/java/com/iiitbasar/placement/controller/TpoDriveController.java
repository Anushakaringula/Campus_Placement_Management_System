package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.DriveCreateRequest;
import com.iiitbasar.placement.dto.DriveDetailsResponse;
import com.iiitbasar.placement.dto.DriveRequest;
import com.iiitbasar.placement.dto.DriveResponse;
import com.iiitbasar.placement.dto.JobResponse;
import com.iiitbasar.placement.dto.RescheduleDriveRequest;
import com.iiitbasar.placement.service.PlacementDriveService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

import java.util.List;

/** Only the TPO creates and manages drives. SecurityConfig enforces the role. */
@RestController
@RequestMapping("/api/tpo/drives")
public class TpoDriveController {

    private final PlacementDriveService driveService;

    public TpoDriveController(PlacementDriveService driveService) {
        this.driveService = driveService;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DriveResponse createDrive(@Valid @RequestBody DriveCreateRequest request) {
        return driveService.createDrive(request);
    }

    @GetMapping
    public List<DriveResponse> getDrives() {
        return driveService.getAllDrives();
    }

    @GetMapping("/{id}")
    public DriveDetailsResponse<JobResponse> getDrive(@PathVariable Long id) {
        return driveService.getDrive(id);
    }

    @PutMapping("/{id}")
    public DriveResponse updateDrive(
            @PathVariable Long id,
            @Valid @RequestBody DriveRequest request) {

        return driveService.updateDrive(id, request);
    }

    @PatchMapping("/{id}/reschedule")
    public DriveResponse rescheduleDrive(
            @PathVariable Long id,
            @Valid @RequestBody RescheduleDriveRequest request) {

        return driveService.rescheduleDrive(id, request);
    }

    @PatchMapping("/{id}/start")
    public DriveResponse startDrive(@PathVariable Long id) {
        return driveService.startDrive(id);
    }

    @PatchMapping("/{id}/complete")
    public DriveResponse completeDrive(@PathVariable Long id) {
        return driveService.completeDrive(id);
    }

    @PatchMapping("/{id}/cancel")
    public DriveResponse cancelDrive(@PathVariable Long id) {
        return driveService.cancelDrive(id);
    }
}
