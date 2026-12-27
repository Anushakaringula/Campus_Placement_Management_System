package com.iiitbasar.placement.entity;

import com.iiitbasar.placement.enums.AuditAction;
import com.iiitbasar.placement.enums.AuditResource;
import com.iiitbasar.placement.enums.Role;
import jakarta.persistence.*;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.time.LocalDateTime;
import java.util.Map;

/**
 * One successful action. It has no setters and Hibernate never updates it. A database trigger
 * refuses changes too. Only AuditService creates it.
 */
@Entity
@Immutable
@Table(name = "audit_logs")
public class AuditLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "occurred_at", nullable = false)
    private LocalDateTime occurredAt;

    /** A plain id, not a relation. The name and role are copies from the moment of the action. Null together with the role: the system did it. */
    @Column(name = "actor_id")
    private Long actorId;

    @Column(name = "actor_name", nullable = false, length = 100)
    private String actorName;

    @Enumerated(EnumType.STRING)
    @Column(name = "actor_role", length = 20)
    private Role actorRole;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private AuditAction action;

    @Enumerated(EnumType.STRING)
    @Column(name = "resource_type", nullable = false, length = 30)
    private AuditResource resourceType;

    @Column(name = "resource_id", nullable = false)
    private Long resourceId;

    @Column(name = "resource_label", nullable = false)
    private String resourceLabel;

    /** Null when the action created the resource. */
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "previous_state")
    private Map<String, Object> previousState;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "new_state", nullable = false)
    private Map<String, Object> newState;

    protected AuditLog() {
    }

    /** `actor` is null for an action of the system. */
    public AuditLog(
            LocalDateTime occurredAt,
            User actor,
            AuditAction action,
            Long resourceId,
            String resourceLabel,
            Map<String, Object> previousState,
            Map<String, Object> newState) {

        this.occurredAt = occurredAt;
        this.actorId = actor == null ? null : actor.getId();
        this.actorName = actor == null ? "System" : actor.getName();
        this.actorRole = actor == null ? null : actor.getRole();
        this.action = action;
        this.resourceType = action.resource();
        this.resourceId = resourceId;
        this.resourceLabel = resourceLabel;
        this.previousState = previousState;
        this.newState = newState;
    }

    public Long getId() {
        return id;
    }

    public LocalDateTime getOccurredAt() {
        return occurredAt;
    }

    public Long getActorId() {
        return actorId;
    }

    public String getActorName() {
        return actorName;
    }

    public Role getActorRole() {
        return actorRole;
    }

    public AuditAction getAction() {
        return action;
    }

    public AuditResource getResourceType() {
        return resourceType;
    }

    public Long getResourceId() {
        return resourceId;
    }

    public String getResourceLabel() {
        return resourceLabel;
    }

    public Map<String, Object> getPreviousState() {
        return previousState;
    }

    public Map<String, Object> getNewState() {
        return newState;
    }
}
