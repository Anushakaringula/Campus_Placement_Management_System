package com.iiitbasar.placement.service;

import com.iiitbasar.placement.dto.AuditLogQuery;
import com.iiitbasar.placement.dto.AuditLogResponse;
import com.iiitbasar.placement.dto.AuditLogSummary;
import com.iiitbasar.placement.dto.PageResponse;
import com.iiitbasar.placement.entity.AuditLog;
import com.iiitbasar.placement.entity.User;
import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.exception.InvalidFieldsException;
import com.iiitbasar.placement.repository.AuditLogRepository;
import com.iiitbasar.placement.repository.UserRepository;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Services call this inside their own transaction, next to the change itself. So the change and
 * its audit record are saved together, or neither is.
 *
 * It takes no locks. Callers read the previous state after locking the row, so the state in the
 * log is the one that was really replaced.
 */
@Service
public class AuditService {

    private static final int MAX_LABEL = 255;

    private final AuditLogRepository auditLogRepository;
    private final UserRepository userRepository;
    private final Clock clock;

    public AuditService(
            AuditLogRepository auditLogRepository,
            UserRepository userRepository,
            Clock clock) {

        this.auditLogRepository = auditLogRepository;
        this.userRepository = userRepository;
        this.clock = clock;
    }


    // For the other services. MANDATORY: without a transaction to join, this fails.

    /** For an action that created something. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordCreated(
            Long actorId, AuditAction action, Long resourceId, String label, AuditState created) {

        save(actorId, action, resourceId, label, null, created.comparedTo(null));
    }

    /**
     * Saves only the fields that differ. If nothing differs, nothing happened and nothing is saved.
     * Returns whether something changed, so that callers can skip a notification too.
     */
    @Transactional(propagation = Propagation.MANDATORY)
    public boolean recordChange(
            Long actorId, AuditAction action, Long resourceId, String label,
            AuditState before, AuditState after) {

        Map<String, Object> newState = after.comparedTo(before);

        if (newState.isEmpty()) {
            return false;
        }

        save(actorId, action, resourceId, label, before.comparedTo(after), newState);
        return true;
    }

    /** The most common change. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordStatus(
            Long actorId, AuditAction action, Long resourceId, String label,
            Enum<?> before, Enum<?> after) {

        recordChange(
            actorId, action, resourceId, label,
            AuditState.of("status", before), AuditState.of("status", after)
        );
    }

    /** For a background task. There is no person to name, and none is made up. */
    @Transactional(propagation = Propagation.MANDATORY)
    public void recordSystemStatus(
            AuditAction action, Long resourceId, String label, Enum<?> before, Enum<?> after) {

        save((User) null, action, resourceId, label, Map.of("status", before.name()), Map.of("status", after.name()));
    }

    private void save(
            Long actorId, AuditAction action, Long resourceId, String label,
            Map<String, Object> previousState, Map<String, Object> newState) {

        User actor = userRepository.findById(actorId)
                .orElseThrow(() -> new IllegalStateException("Unknown actor " + actorId));

        save(actor, action, resourceId, label, previousState, newState);
    }

    private void save(
            User actor, AuditAction action, Long resourceId, String label,
            Map<String, Object> previousState, Map<String, Object> newState) {

        auditLogRepository.save(new AuditLog(
            LocalDateTime.now(clock),
            actor,
            action,
            resourceId,
            label.length() > MAX_LABEL ? label.substring(0, MAX_LABEL - 1) + "…" : label,
            previousState,
            newState
        ));
    }


    // TPO: read only

    @Transactional(readOnly = true)
    public PageResponse<AuditLogSummary> search(AuditLogQuery query) {

        if (query.from() != null && query.to() != null && query.from().isAfter(query.to())) {
            throw new InvalidFieldsException(
                "The start date cannot be after the end date",
                Map.of("from", "The start date cannot be after the end date")
            );
        }

        return PageResponse.of(
            auditLogRepository.findAll(
                matching(query),
                PageRequest.of(query.page(), query.size(), query.sort().order())
            ),
            AuditLogSummary::of
        );
    }

    @Transactional(readOnly = true)
    public AuditLogResponse get(Long id) {

        return auditLogRepository.findById(id)
                .map(AuditLogResponse::of)
                .orElseThrow(() ->
                    new ResponseStatusException(HttpStatus.NOT_FOUND, "Audit record not found")
                );
    }

    /** Only the filters that were chosen become conditions. Every value is a bound parameter. */
    private static Specification<AuditLog> matching(AuditLogQuery query) {

        return (log, criteria, cb) -> {

            List<Predicate> all = new ArrayList<>();

            if (query.action() != null) {
                all.add(cb.equal(log.get("action"), query.action()));
            }
            if (query.role() != null) {
                all.add(cb.equal(log.get("actorRole"), query.role()));
            }
            if (query.resourceType() != null) {
                all.add(cb.equal(log.get("resourceType"), query.resourceType()));
            }
            if (query.resourceId() != null) {
                all.add(cb.equal(log.get("resourceId"), query.resourceId()));
            }
            if (query.from() != null) {
                all.add(cb.greaterThanOrEqualTo(
                    log.get("occurredAt"), query.from().atStartOfDay()
                ));
            }
            // The whole last day is included.
            if (query.to() != null) {
                all.add(cb.lessThan(
                    log.get("occurredAt"), query.to().plusDays(1).atStartOfDay()
                ));
            }
            if (query.search() != null && !query.search().isBlank()) {
                String pattern = TextUtils.containsPattern(query.search());
                all.add(cb.or(
                    cb.like(cb.lower(log.get("actorName")), pattern, '\\'),
                    cb.like(cb.lower(log.get("resourceLabel")), pattern, '\\')
                ));
            }

            return cb.and(all.toArray(Predicate[]::new));
        };
    }
}
