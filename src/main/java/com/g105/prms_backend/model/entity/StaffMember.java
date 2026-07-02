package com.g105.prms_backend.model.entity;

import java.time.LocalDate;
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

@Entity @Table(name = "StaffMember")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class StaffMember {
    @Id @Column(name = "staff_id") UUID staffId;
    @Column(name = "full_name",    nullable = false) String fullName;
    @Column(name = "contract_type") String contractType;
    @Column(name = "active_from")  LocalDate activeFrom;
    @Column(name = "active_to")    LocalDate activeTo;
    @Column(name = "status")       String status;
    @Column(name = "is_deleted")   boolean deleted;
    @Column(name = "created_at")   OffsetDateTime createdAt;
    @Column(name = "updated_at")   OffsetDateTime updatedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "team_id") Team team;

    @PrePersist void prePersist() {
        if (staffId == null) staffId = UUID.randomUUID();
        createdAt = updatedAt = OffsetDateTime.now();
    }
}
