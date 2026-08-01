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
 * Danh mục cấp bậc nghề nghiệp (Fresher, Junior, Senior...). Do ADMIN quản lý
 * trong màn hình danh mục; các entity khác chỉ tham chiếu tới chứ không tự tạo.
 *
 * <p>Được dùng ở ba chỗ trong nghiệp vụ: cấp bậc hiện tại của nhân viên
 * ({@link StaffMember}), cấp bậc PM/RM yêu cầu khi xin người hoặc xin tuyển
 * ({@link AllocationRequest}, {@link HiringRequest}), và cấp bậc mục tiêu /
 * cấp bậc TL chấm được trong một {@link SkillUpdateRequest}.
 *
 * <p>Bản ghi không bị xoá cứng mà chỉ tắt cờ {@link #active}, vì các dòng dữ
 * liệu lịch sử vẫn trỏ tới cấp bậc cũ.
 */
@Entity
@Table(name = "job_level")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class JobLevel {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "job_level_id")
    private Integer jobLevelId;

    /** Mã duy nhất, là thứ code nghiệp vụ dựa vào; đổi tên hiển thị không ảnh hưởng. */
    @Column(name = "code", nullable = false, unique = true, length = 50)
    private String code;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "description", length = 500)
    private String description;

    /**
     * Thứ tự cấp bậc từ thấp lên cao. Cần cột riêng vì cấp bậc có tôn ti
     * (Junior thấp hơn Senior) mà tên gọi thì không tự sắp xếp được.
     */
    @Column(name = "sort_order", nullable = false)
    private int sortOrder;

    // NEW (DB: job_level.is_active NOT NULL DEFAULT 1) - old entity had no active
    // flag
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
