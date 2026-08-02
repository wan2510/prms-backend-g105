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
 * Danh mục cách xử lý xung đột nguồn lực (giảm tỉ lệ phân bổ, đổi người, lùi
 * lịch...). Map bảng `resolve_way`.
 *
 * <p>Khác các danh mục còn lại, bảng này KHÔNG chỉ do ADMIN nhập trước: khi
 * một {@link ResolutionProposal} dùng loại phương án chưa có trong danh mục,
 * ConflictService tự thêm bản ghi mới (code = tên loại phương án). Lý do là
 * cột vote.resolve_way_id là NOT NULL trong schema gốc nên mỗi {@link Vote}
 * bắt buộc phải trỏ tới một dòng ở đây, dù thiết kế hiện tại đã chuyển sang
 * bỏ phiếu theo từng phương án cụ thể.
 */
@Entity
@Table(name = "resolve_way")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ResolveWay {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "resolve_way_id")
    private Integer resolveWayId;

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
