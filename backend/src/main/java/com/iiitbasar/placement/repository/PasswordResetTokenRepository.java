package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.entity.PasswordResetToken;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface PasswordResetTokenRepository
        extends JpaRepository<PasswordResetToken, Long> {

    /** Returns only the id, so the token itself is read after the user is locked. */
    @Query("select t.user.id from PasswordResetToken t where t.tokenHash = :tokenHash")
    Optional<Long> findUserIdByTokenHash(String tokenHash);

    Optional<PasswordResetToken> findByTokenHash(String tokenHash);

    /** Unused tokens are deleted, so used_at always means "changed the password". */
    @Modifying(flushAutomatically = true)
    @Query("delete from PasswordResetToken t where t.user.id = :userId and t.usedAt is null")
    void deleteUnused(Long userId);
}
