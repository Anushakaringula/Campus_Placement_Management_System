package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.AnalyticsQuery;
import com.iiitbasar.placement.dto.CompanyAnalytics;
import com.iiitbasar.placement.dto.TpoAnalytics;
import com.iiitbasar.placement.repository.AnalyticsRepository.Report;
import com.iiitbasar.placement.service.AnalyticsService;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

/** Statistics and CSV reports. The filters are read from the query string, the same for both. */
@RestController
@RequestMapping("/api")
public class AnalyticsController {

    private final AnalyticsService analyticsService;

    public AnalyticsController(AnalyticsService analyticsService) {
        this.analyticsService = analyticsService;
    }

    @GetMapping("/tpo/analytics")
    public TpoAnalytics forTpo(@Valid AnalyticsQuery query) {
        return analyticsService.forTpo(query);
    }

    /** `report` is such as OFFERS. */
    @GetMapping("/tpo/reports/{report}")
    public ResponseEntity<byte[]> reportForTpo(@PathVariable Report report, @Valid AnalyticsQuery query) {
        return analyticsService.reportForTpo(report, query).toResponse();
    }

    @GetMapping("/company/analytics")
    public CompanyAnalytics forCompany(@AuthenticationPrincipal Jwt jwt, @Valid AnalyticsQuery query) {
        return analyticsService.forCompany(Long.valueOf(jwt.getSubject()), query);
    }

    @GetMapping("/company/reports/{report}")
    public ResponseEntity<byte[]> reportForCompany(
            @AuthenticationPrincipal Jwt jwt, @PathVariable Report report, @Valid AnalyticsQuery query) {
        return analyticsService.reportForCompany(Long.valueOf(jwt.getSubject()), report, query).toResponse();
    }
}
