package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.CompanyRequest;
import com.iiitbasar.placement.dto.CompanyResponse;
import com.iiitbasar.placement.service.CompanyService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** A company's own profile. The owner always comes from the token. */
@RestController
@RequestMapping("/api/companies")
public class CompanyController {

    private final CompanyService companyService;

    public CompanyController(CompanyService companyService) {
        this.companyService = companyService;
    }

    @GetMapping("/me")
    public CompanyResponse getProfile(@AuthenticationPrincipal Jwt jwt) {

        return companyService.getProfile(Long.valueOf(jwt.getSubject()));
    }

    @PutMapping("/me")
    public CompanyResponse updateProfile(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody CompanyRequest request) {

        return companyService.updateProfile(
            Long.valueOf(jwt.getSubject()), request
        );
    }
}
