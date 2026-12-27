package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.entity.PlacementPolicy;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.util.Optional;

/** Extends Repository, so the one row can neither be deleted nor added. */
public interface PlacementPolicyRepository extends Repository<PlacementPolicy, Long> {

    @Query("select p from PlacementPolicy p left join fetch p.updatedBy where p.id = 1")
    Optional<PlacementPolicy> find();

    /** Requests that depend on the policy do not wait for each other, only for a change of the policy. */
    @Lock(LockModeType.PESSIMISTIC_READ)
    @Query("select p from PlacementPolicy p where p.id = 1")
    Optional<PlacementPolicy> findForShare();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from PlacementPolicy p where p.id = 1")
    Optional<PlacementPolicy> findForUpdate();

    void flush();
}
