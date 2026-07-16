package com.g105.prms_backend.model.dto.admin;
import lombok.*;
import java.time.OffsetDateTime;

@Data @Builder
public class AuditLogDto {
    Long           auditId;
    Integer        actorUserId;
    String         entityType;
    String         entityId;
    String         action;
    String         oldValue;
    String         newValue;
    String         ipAddress;
    OffsetDateTime timestamp;
}
