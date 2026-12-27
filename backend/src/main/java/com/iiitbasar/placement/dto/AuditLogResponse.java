package com.iiitbasar.placement.dto;

import com.iiitbasar.placement.entity.AuditLog;
import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.enums.AuditResource;
import com.iiitbasar.placement.enums.Role;

import java.time.LocalDateTime;
import java.util.Map;

/** One audit record with everything that was saved. `previousState` is null for a creation. */
public record AuditLogResponse(
    Long id,
    LocalDateTime occurredAt,
    Long actorId,
    String actorName,
    Role actorRole,
    AuditAction action,
    AuditResource resourceType,
    Long resourceId,
    String resourceLabel,
    Map<String, Object> previousState,
    Map<String, Object> newState
) {

    public static AuditLogResponse of(AuditLog log) {
        return new AuditLogResponse(
            log.getId(),
            log.getOccurredAt(),
            log.getActorId(),
            log.getActorName(),
            log.getActorRole(),
            log.getAction(),
            log.getResourceType(),
            log.getResourceId(),
            log.getResourceLabel(),
            log.getPreviousState(),
            log.getNewState()
        );
    }
}
