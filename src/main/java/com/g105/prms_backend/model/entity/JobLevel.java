package com.g105.prms_backend.model.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity @Table(name = "JobLevel")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class JobLevel {
    @Id @Column(name = "job_level_id") UUID jobLevelId;
    @Column(name = "code", nullable = false, unique = true) String code;
    @Column(name = "name", nullable = false) String name;
    @Column(name = "description", columnDefinition = "NVARCHAR(MAX)") String description;
    @Column(name = "sort_order") short sortOrder;
    @Column(name = "created_at") OffsetDateTime createdAt;
    @Column(name = "updated_at") OffsetDateTime updatedAt;

    @PrePersist public void prePersist() {
        if (jobLevelId == null) jobLevelId = UUID.randomUUID();
        createdAt = updatedAt = OffsetDateTime.now();
    }
}
