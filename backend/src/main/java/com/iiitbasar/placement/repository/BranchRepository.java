package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.entity.Branch;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface BranchRepository
        extends JpaRepository<Branch, String> {

    List<Branch> findAllByOrderByName();
}
