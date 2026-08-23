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
 * Danh mục kỹ năng/công nghệ (Java, React, SQL Server...). Map bảng
 * `skill_set`, do ADMIN quản lý.
 *
 * <p>Là bản lề của việc ghép người với việc: hồ sơ nhân viên gắn nhiều kỹ năng
 * (bảng phụ staff_member_skillset), yêu cầu xin nhân sự và yêu cầu tuyển dụng
 * cũng liệt kê kỹ năng cần có, nhờ đó hệ thống lọc ra ứng viên phù hợp. Ngoài
 * ra mỗi {@link SkillUpdateRequest} là đề nghị nâng mức thành thạo của nhân
 * viên trên đúng một kỹ năng ở đây.
 *
 * <p>Ngừng dùng thì tắt {@link #active} thay vì xoá, để hồ sơ cũ không mất
 * tham chiếu.
 */
@Entity
@Table(name = "skill_set")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SkillSet {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "skill_id")
    private Integer skillsetId;

    @Column(name = "code", nullable = false, unique = true, length = 50)
    private String code;

    @Column(name = "name", nullable = false, length = 150)
    private String name;

    // NEW (DB: skill_set.category nullable) - did not exist on old entity
    // Nhóm kỹ năng (Backend, Frontend, Database...) dùng để gom nhóm khi hiển thị
    // danh sách kỹ năng vốn rất dài.
    @Column(name = "category", length = 100)
    private String category;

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
