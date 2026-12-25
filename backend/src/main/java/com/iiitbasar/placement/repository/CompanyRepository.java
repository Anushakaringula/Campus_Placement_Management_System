package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.entity.Company;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CompanyRepository
        extends JpaRepository<Company, Long> {

    @EntityGraph(attributePaths = "user")
    Optional<Company> findByUser_Id(Long userId);

    // Loads each company's user in the same query instead of one query per company.
    @EntityGraph(attributePaths = "user")
    List<Company> findAllByOrderByCompanyNameAscIdAsc();
}
