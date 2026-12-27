package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.entity.AuditLog;
import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.enums.AuditResource;
import com.iiitbasar.placement.enums.Role;

import java.time.LocalDateTime;

/** One row of the audit list. The states are only in AuditLogResponse. */
public record AuditLogSummary(
    Long id,
    LocalDateTime occurredAt,
    String actorName,
    Role actorRole,
    AuditAction action,
    AuditResource resourceType,
    Long resourceId,
    String resourceLabel
) {

    public static AuditLogSummary of(AuditLog log) {
        return new AuditLogSummary(
            log.getId(),
            log.getOccurredAt(),
            log.getActorName(),
            log.getActorRole(),
            log.getAction(),
            log.getResourceType(),
            log.getResourceId(),
            log.getResourceLabel()
        );
    }
}
