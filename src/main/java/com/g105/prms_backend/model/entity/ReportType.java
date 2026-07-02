package com.g105.prms_backend.model.entity;

import jakarta.persistence.*;
import lombok.*;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity @Table(name = "ReportType")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ReportType {
    @Id @Column(name = "report_type_id") UUID reportTypeId;
    @Column(name = "code", nullable = false, unique = true) String code;
    @Column(name = "name", nullable = false) String name;
    @Column(name = "description", columnDefinition = "NVARCHAR(MAX)") String description;
    @Column(name = "is_active") boolean active;
    @Column(name = "created_at") OffsetDateTime createdAt;
    @Column(name = "updated_at") OffsetDateTime updatedAt;

    @PrePersist public void prePersist() {
        if (reportTypeId == null) reportTypeId = UUID.randomUUID();
        active = true;
        createdAt = updatedAt = OffsetDateTime.now();
    }
}
