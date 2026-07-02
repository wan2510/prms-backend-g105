package com.g105.prms_backend.model.entity;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity @Table(name = "Team")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class Team {
    @Id @Column(name = "team_id") UUID teamId;
    @Column(name = "team_name", nullable = false) String teamName;
    @Column(name = "description") String description;
    @Column(name = "is_deleted") boolean deleted;
    @Column(name = "created_at") OffsetDateTime createdAt;
    @Column(name = "updated_at") OffsetDateTime updatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "team_lead_id") StaffMember teamLead;

    @PrePersist void prePersist() {
        if (teamId == null) teamId = UUID.randomUUID();
        createdAt = updatedAt = OffsetDateTime.now();
    }
}
