package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.data.repository.Repository;

import java.util.Optional;

/** Extends Repository, not JpaRepository, so there is no delete method to call by mistake. */
public interface AuditLogRepository extends Repository<AuditLog, Long> {

    AuditLog save(AuditLog log);

    Optional<AuditLog> findById(Long id);

    Page<AuditLog> findAll(Specification<AuditLog> filter, Pageable page);
}
