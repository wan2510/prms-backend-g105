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
 * Danh mục loại hình dự án (ví dụ Outsourcing, Product, Maintenance), do ADMIN
 * quản lý. Dùng để phân nhóm dự án khi làm báo cáo và thống kê.
 *
 * <p>LƯU Ý: {@link Project} tham chiếu loại dự án bằng cột số nguyên
 * project_type_id thô chứ không khai báo quan hệ @ManyToOne tới entity này,
 * nên JPA không tự kiểm tra tính toàn vẹn — phần đó do service tự lo.
 * Ngừng dùng thì tắt {@link #active} thay vì xoá.
 */
@Entity @Table(name = "project_type")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ProjectType {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "project_type_id")
    private Integer projectTypeId;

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
