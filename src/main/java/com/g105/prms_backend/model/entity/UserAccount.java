package com.g105.prms_backend.model.entity;

import java.time.OffsetDateTime;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.OneToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Entity @Table(name = "UserAccount")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class UserAccount {
    @Id @Column(name = "user_id") UUID userId;
    @Column(name = "username", nullable = false, unique = true) String username;
    @Column(name = "email",    nullable = false, unique = true) String email;
    @Column(name = "password_hash") String passwordHash;
    @Column(name = "auth_method")   String authMethod;
    @Column(name = "role")          String role;   // matches DB CHECK values
    @Column(name = "status")        String status;
    @Column(name = "failed_login_count") short failedLoginCount;
    @Column(name = "is_deleted")    boolean deleted;
    @Column(name = "created_at")    OffsetDateTime createdAt;
    @Column(name = "updated_at")    OffsetDateTime updatedAt;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "staff_id", nullable = false) StaffMember staff;

    @PrePersist void prePersist() {
        if (userId == null) userId = UUID.randomUUID();
        createdAt = updatedAt = OffsetDateTime.now();
    }
}
