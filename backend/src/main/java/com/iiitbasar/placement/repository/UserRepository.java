package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.entity.User;
import com.iiitbasar.placement.enums.Role;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;

public interface UserRepository extends JpaRepository<User, Long> {

    boolean existsByEmail(String email);

    Optional<User> findByEmail(String email);

    @Query("select u.id from User u where u.role = :role")
    List<Long> findIdsByRole(Role role);

    @Query("select u.email from User u where u.email in :emails")
    Set<String> findExistingEmails(Collection<String> emails);

    @Query("select u.password from User u where u.id = :id")
    Optional<String> findPasswordHash(Long id);


    // Locks the row until the transaction ends. In the global lock order, users come last.

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.email = :email")
    Optional<User> lockByEmail(String email);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select u from User u where u.id = :id")
    Optional<User> lockById(Long id);
}
