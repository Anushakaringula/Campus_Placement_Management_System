package com.iiitbasar.placement.controller;

import com.iiitbasar.placement.dto.BranchResponse;
import com.iiitbasar.placement.service.BranchService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/** The standard branches, for the profile and job forms. */
@RestController
@RequestMapping("/api/branches")
public class BranchController {

    private final BranchService branchService;

    public BranchController(BranchService branchService) {
        this.branchService = branchService;
    }

    @GetMapping
    public List<BranchResponse> getBranches() {
        return branchService.getBranches();
    }
}
