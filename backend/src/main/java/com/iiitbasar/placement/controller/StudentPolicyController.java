package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.StudentPolicyResponse;
import com.iiitbasar.placement.service.PlacementPolicyService;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

/** The policy, and what it means for the signed-in student. */
@RestController
@RequestMapping("/api/students/me/placement-policy")
public class StudentPolicyController {

    private final PlacementPolicyService policyService;

    public StudentPolicyController(PlacementPolicyService policyService) {
        this.policyService = policyService;
    }

    @GetMapping
    public StudentPolicyResponse get(@AuthenticationPrincipal Jwt jwt) {
        return policyService.getForStudent(Long.valueOf(jwt.getSubject()));
    }
}
