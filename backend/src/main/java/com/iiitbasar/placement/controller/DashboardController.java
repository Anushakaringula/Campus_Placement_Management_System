package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.CompanyDashboardResponse;
import com.iiitbasar.placement.dto.StudentDashboardResponse;
import com.iiitbasar.placement.dto.TpoDashboardResponse;
import com.iiitbasar.placement.service.DashboardService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** Counts for each role's dashboard. */
@RestController
@RequestMapping("/api")
public class DashboardController {

    private final DashboardService dashboardService;

    public DashboardController(DashboardService dashboardService) {
        this.dashboardService = dashboardService;
    }

    @GetMapping("/students/me/dashboard")
    public StudentDashboardResponse getStudentDashboard(
            @AuthenticationPrincipal Jwt jwt) {

        return dashboardService.getStudentDashboard(Long.valueOf(jwt.getSubject()));
    }

    @GetMapping("/company/dashboard")
    public CompanyDashboardResponse getCompanyDashboard(
            @AuthenticationPrincipal Jwt jwt) {

        return dashboardService.getCompanyDashboard(Long.valueOf(jwt.getSubject()));
    }

    @GetMapping("/tpo/dashboard")
    public TpoDashboardResponse getTpoDashboard() {
        return dashboardService.getTpoDashboard();
    }
}
