package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.PolicyRequest;
import com.iiitbasar.placement.dto.PolicyResponse;
import com.iiitbasar.placement.service.PlacementPolicyService;
import jakarta.validation.Valid;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/tpo/placement-policy")
public class TpoPolicyController {

    private final PlacementPolicyService policyService;

    public TpoPolicyController(PlacementPolicyService policyService) {
        this.policyService = policyService;
    }

    @GetMapping
    public PolicyResponse get() {
        return policyService.get();
    }

    @PutMapping
    public PolicyResponse update(
            @AuthenticationPrincipal Jwt jwt,
            @Valid @RequestBody PolicyRequest request) {

        return policyService.update(Long.valueOf(jwt.getSubject()), request);
    }
}
