package com.iiitbasar.placement.repository;

import com.iiitbasar.placement.entity.Notification;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.time.LocalDateTime;
import java.util.Optional;

/** Every query includes the owner, so another user's notification is never found. */
public interface NotificationRepository extends Repository<Notification, Long> {

    Page<Notification> findAllByUserIdOrderByIdDesc(Long userId, Pageable page);

    Page<Notification> findAllByUserIdAndReadAtIsNullOrderByIdDesc(Long userId, Pageable page);

    Optional<Notification> findByIdAndUserId(Long id, Long userId);

    /** Reads only the partial index of unread rows. */
    long countByUserIdAndReadAtIsNull(Long userId);

    /** One UPDATE, however many there are. `upTo` protects those that arrived after the page was loaded. */
    @Modifying
    @Query("""
        update Notification n set n.readAt = :now
        where n.userId = :userId and n.readAt is null and n.id <= :upTo
        """)
    int markAllRead(Long userId, Long upTo, LocalDateTime now);
}
