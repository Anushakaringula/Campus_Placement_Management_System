package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.BranchResponse;
import com.iiitbasar.placement.entity.Branch;
import com.iiitbasar.placement.exception.InvalidFieldsException;
import com.iiitbasar.placement.repository.BranchRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Turns branch codes from requests into standard branches. */
@Service
public class BranchService {

    private final BranchRepository branchRepository;

    public BranchService(BranchRepository branchRepository) {
        this.branchRepository = branchRepository;
    }

    @Transactional(readOnly = true)
    public List<BranchResponse> getBranches() {
        return branchRepository.findAllByOrderByName()
                .stream()
                .map(BranchResponse::of)
                .toList();
    }

    /** @param field the request field to report when a code is unknown */
    Branch find(String code, String field) {
        return findAll(List.of(code), field).iterator().next();
    }

    Set<Branch> findAll(List<String> codes, String field) {

        List<String> normalized = codes.stream()
                .map(code -> code.trim().toUpperCase(Locale.ROOT))
                .distinct()
                .toList();

        List<Branch> found = branchRepository.findAllById(normalized);

        if (found.size() != normalized.size()) {
            throw new InvalidFieldsException(
                "Validation failed", Map.of(field, "Choose a branch from the list")
            );
        }

        return new HashSet<>(found);
    }
}
