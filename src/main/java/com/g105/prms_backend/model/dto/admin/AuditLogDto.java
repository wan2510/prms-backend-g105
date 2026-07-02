package com.g105.prms_backend.model.dto.admin;
import lombok.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Data @Builder
public class AuditLogDto {
    UUID           auditId;
    UUID           actorUserId;
    String         entityType;
    UUID           entityId;
    String         action;
    String         oldValue;
    String         newValue;
    String         ipAddress;
    OffsetDateTime timestamp;
}
