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
 * Danh mục loại báo cáo (báo cáo tuần, báo cáo tiến độ dự án...), do ADMIN
 * quản lý. Mỗi {@link Report} do TL/PM nộp lên đều phải chọn một loại ở đây,
 * và người xem lọc danh sách báo cáo theo loại này.
 *
 * <p>Đây là bảng danh mục duy nhất trong nhóm báo cáo có sẵn trong schema gốc;
 * bảng `report` chứa dữ liệu báo cáo thật là phần bổ sung sau.
 * Ngừng dùng thì tắt {@link #active} thay vì xoá.
 */
@Entity
@Table(name = "report_type")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ReportType {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "report_type_id")
    private Integer reportTypeId;

    @Column(name = "code", nullable = false, unique = true, length = 50)
    private String code;

    @Column(name = "name", nullable = false, length = 150)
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
