package com.g105.prms_backend.model.entity;

import java.time.OffsetDateTime;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "department")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Team {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "department_id")
    private Integer teamId;

    @Column(name = "name", nullable = false, length = 150)
    private String teamName;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "leader_staff_id")
    private StaffMember teamLead;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "is_deleted", nullable = false, columnDefinition = "bit not null default 0")
    private boolean deleted;

    @Column(name = "code", nullable = false, length = 50)
    private String code;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
        if (code == null)
            code = "DEP-" + java.util.UUID.randomUUID().toString().substring(0, 8);
        active = true;
    }
}