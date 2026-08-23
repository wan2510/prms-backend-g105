package com.g105.prms_backend.model.entity;

import java.time.OffsetDateTime;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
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

/**
 * Department (phòng ban) — nhóm nhân sự do một TEAM_LEAD phụ trách. Map bảng
 * `department`, nên trong code cùng một khái niệm khi thì gọi là team khi thì
 * gọi là department.
 *
 * <p>Vai trò nghiệp vụ: team là ranh giới phân quyền của TEAM_LEAD. TL chỉ
 * được xem workload, chọn ứng viên cho yêu cầu nhân sự, mở lịch đánh giá kỹ
 * năng và duyệt việc cho những nhân viên thuộc team mình.
 *
 * <p>Do ADMIN/HR quản lý; ngừng dùng thì tắt {@link #active} hoặc xoá mềm qua
 * {@link #deleted} chứ không xoá cứng vì nhân viên vẫn trỏ về team cũ.
 */
@Entity
@Table(name = "department")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Department {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "department_id")
    private Integer teamId;

    @Column(name = "name", nullable = false, length = 150)
    private String teamName;

    /**
     * Trưởng nhóm. Bản thân TL cũng là một nhân viên và thường thuộc chính
     * team này, nên đây là quan hệ tự tham chiếu gián tiếp qua staff. Null khi
     * team chưa có người phụ trách — lúc đó không ai xử lý được yêu cầu nhân
     * sự định tuyến về team.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "leader_staff_id")
    private Staff teamLead;

    /**
     * Vị trí công việc mà phòng ban này phụ trách (bảng `job_position`). Là căn cứ
     * để hệ thống TỰ ĐỊNH TUYẾN một yêu cầu nguồn lực: PM chỉ chọn Vị trí/Cấp bậc,
     * hệ thống tìm phòng ban có {@code jobPosition} khớp rồi đưa yêu cầu về đúng
     * {@link #teamLead} của phòng ban đó — PM không còn chỉ định TL bằng tay.
     *
     * <p>Khớp giả định "mỗi thành viên trong một team có cùng vị trí" (team đồng
     * nhất theo nghề). Nullable để dữ liệu cũ (team chưa gán vị trí) không hỏng;
     * team chưa gán sẽ không nhận được yêu cầu định tuyến theo vị trí.
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "job_position_id")
    private JobPosition jobPosition;

    @Column(name = "description", length = 500)
    private String description;

    @Column(name = "is_deleted", nullable = false, columnDefinition = "bit not null default 0")
    private boolean deleted;

    /** Mã team; tự sinh dạng DEP-xxxxxxxx nếu không nhập, vì cột là NOT NULL. */
    @Column(name = "code", nullable = false, length = 50)
    private String code;

    @Column(name = "is_active", nullable = false)
    private boolean active;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
        if (code == null)
            code = "DEP-" + java.util.UUID.randomUUID().toString().substring(0, 8);
        active = true;
    }
}