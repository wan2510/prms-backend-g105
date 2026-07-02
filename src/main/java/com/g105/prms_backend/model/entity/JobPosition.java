package com.g105.prms_backend.model.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity @Table(name = "JobPosition")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class JobPosition {
    @Id @Column(name = "job_position_id") UUID jobPositionId;
    @Column(name = "code", nullable = false, unique = true) String code;
    @Column(name = "name", nullable = false) String name;
    @Column(name = "description", columnDefinition = "NVARCHAR(MAX)") String description;
    @Column(name = "is_active") boolean active;
    @Column(name = "created_at") OffsetDateTime createdAt;
    @Column(name = "updated_at") OffsetDateTime updatedAt;

    @PrePersist public void prePersist() {
        if (jobPositionId == null) jobPositionId = UUID.randomUUID();
        active = true;
        createdAt = updatedAt = OffsetDateTime.now();
    }
}
