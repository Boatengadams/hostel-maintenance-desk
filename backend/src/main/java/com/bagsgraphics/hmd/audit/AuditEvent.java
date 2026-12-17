package com.bagsgraphics.hmd.audit;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import org.hibernate.annotations.Immutable;

/** One append-only audit row. The database trigger rejects UPDATE and DELETE. */
@Entity
@Immutable
@Table(name = "audit_events")
public class AuditEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(nullable = false, updatable = false)
    private Instant createdAt;

    private UUID actorId;

    @Column(length = 254)
    private String actorEmail;

    @Column(nullable = false, length = 60)
    private String action;

    @Column(length = 60)
    private String targetType;

    @Column(length = 64)
    private String targetId;

    @Column(columnDefinition = "text")
    private String details;

    @Column(length = 64)
    private String ip;

    protected AuditEvent() {}

    public AuditEvent(UUID actorId, String actorEmail, String action, String targetType, String targetId,
                      String details, String ip) {
        this.createdAt = Instant.now();
        this.actorId = actorId;
        this.actorEmail = actorEmail;
        this.action = action;
        this.targetType = targetType;
        this.targetId = targetId;
        this.details = details;
        this.ip = ip;
    }

    public UUID getId() { return id; }
    public Instant getCreatedAt() { return createdAt; }
    public UUID getActorId() { return actorId; }
    public String getActorEmail() { return actorEmail; }
    public String getAction() { return action; }
    public String getTargetType() { return targetType; }
    public String getTargetId() { return targetId; }
    public String getDetails() { return details; }
    public String getIp() { return ip; }
}
