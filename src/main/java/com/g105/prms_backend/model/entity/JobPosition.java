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
 * Danh mục vị trí công việc (Developer, Tester, BA...), do ADMIN quản lý.
 * Trả lời câu hỏi "người này làm nghề gì", trong khi {@link JobLevel} trả lời
 * "ở cấp bậc nào" và {@link SkillSet} trả lời "biết công nghệ gì".
 *
 * <p>Được tham chiếu bởi hồ sơ nhân viên, yêu cầu xin nhân sự và yêu cầu tuyển
 * dụng. Ngừng sử dụng thì tắt cờ {@link #active} chứ không xoá, để dữ liệu cũ
 * còn tham chiếu không bị hỏng.
 */
@Entity
@Table(name = "job_position")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JobPosition {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "job_position_id")
    private Integer jobPositionId;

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
