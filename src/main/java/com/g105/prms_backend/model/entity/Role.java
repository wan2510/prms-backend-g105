package com.g105.prms_backend.model.entity;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * Vai trò người dùng — bảng danh mục quyết định toàn bộ phân quyền của hệ thống.
 *
 * <p>{@link #code} là giá trị mà Spring Security dùng: mỗi {@link UserAccount}
 * trỏ tới đúng một Role, và code được nạp vào authority dạng "ROLE_" + code để
 * các @PreAuthorize ở tầng controller kiểm tra. Vì vậy đổi code của một bản
 * ghi ở đây đồng nghĩa với đổi quyền truy cập của mọi tài khoản mang vai trò đó.
 *
 * <p>Bảy vai trò của PRMS: ADMIN, DIRECTOR, HR, RESOURCE_MANAGER,
 * PROJECT_MANAGER, TEAM_LEAD, STAFF.
 */
@Entity
@Table(name = "role")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Role {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "role_id")
    private Integer roleId;

    @Column(name = "code", nullable = false, unique = true, length = 50)
    private String code;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    public void prePersist() {
        active = true;
        createdAt = updatedAt = OffsetDateTime.now();
    }
}
