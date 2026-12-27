package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.entity.Branch;

public record BranchResponse(
    String code,
    String name
) {

    public static BranchResponse of(Branch branch) {
        return new BranchResponse(branch.getCode(), branch.getName());
    }
}
