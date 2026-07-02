package com.g105.prms_backend.model.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity @Table(name = "AuditLog")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class AuditLog {
    @Id @Column(name = "audit_id") UUID auditId;
    @Column(name = "actor_user_id") UUID actorUserId;
    @Column(name = "entity_type", nullable = false) String entityType;
    @Column(name = "entity_id",   nullable = false) UUID entityId;
    @Column(name = "action",      nullable = false) String action;
    @Column(name = "old_value",   columnDefinition = "NVARCHAR(MAX)") String oldValue;
    @Column(name = "new_value",   columnDefinition = "NVARCHAR(MAX)") String newValue;
    @Column(name = "ip_address")  String ipAddress;
    @Column(name = "user_agent",  columnDefinition = "NVARCHAR(MAX)") String userAgent;
    @Column(name = "timestamp")   OffsetDateTime timestamp;

    @PrePersist void prePersist() {
        if (auditId == null) auditId = UUID.randomUUID();
        if (timestamp == null) timestamp = OffsetDateTime.now();
    }
}
