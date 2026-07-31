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
 * Nhật ký hệ thống: mỗi bản ghi ghi lại một hành động thay đổi dữ liệu có ý
 * nghĩa nghiệp vụ (tạo yêu cầu, duyệt, từ chối, escalate, đăng nhập thất bại,
 * khoá/mở tài khoản, import nhân sự...). Bản ghi do AuditService sinh ra tự
 * động khi các service khác gọi log(), người dùng không bao giờ tạo tay và
 * cũng không có luồng nào sửa/xoá — bảng chỉ ghi thêm (append-only).
 *
 * <p>ADMIN là vai trò duy nhất đọc toàn bộ nhật ký này.
 *
 * <p>Bản ghi trỏ tới đối tượng bị tác động bằng cặp ({@link #entityType},
 * {@link #entityId}) chứ không bằng khoá ngoại, để một bảng log dùng chung
 * được cho mọi entity.
 */
@Entity
@Table(name = "audit_log")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class AuditLog {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "audit_log_id")
    private Long auditId;

    /**
     * Tài khoản gây ra hành động. Cho phép null vì có hành động do chính hệ
     * thống thực hiện, không gắn với người dùng nào (ví dụ job tự mở khoá tài
     * khoản sau khi hết thời gian khoá).
     */
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "actor_account_id")
    private UserAccount actorAccount;

    /** Tên entity bị tác động, ví dụ "HiringRequest", "Report", "SystemConfig". */
    @Column(name = "entity_name", nullable = false, length = 100)
    private String entityType;

    // DB: entity_id is NVARCHAR(50), not UUID -> generic string id of the target
    // row
    @Column(name = "entity_id", nullable = false, length = 50)
    private String entityId;

    /**
     * Loại hành động, được AuditService chuẩn hoá về chữ hoa trước khi lưu:
     * CREATE, UPDATE, APPROVE, REJECT, CANCEL, ESCALATE, REVIEW, SYNC_ERROR,
     * IMPORT, DIRECTOR_DECISION, HR_STATUS_UPDATE, SEND_CANDIDATE...
     */
    @Column(name = "action", nullable = false, length = 30)
    private String action;

    /**
     * Ảnh chụp trạng thái trước và sau, lưu dạng chuỗi JSON (thường chỉ gồm
     * vài field đổi, ví dụ {"status":"PENDING"}), để ADMIN đối chiếu được
     * "ai đã đổi cái gì" mà không cần bảng lịch sử riêng cho từng entity.
     */
    @Column(name = "old_value", columnDefinition = "NVARCHAR(MAX)")
    private String oldValue;

    @Column(name = "new_value", columnDefinition = "NVARCHAR(MAX)")
    private String newValue;

    /** Độ dài 45 để chứa được cả địa chỉ IPv6 dạng đầy đủ. */
    @Column(name = "ip_address", length = 45)
    private String ipAddress;

    // NEW (DB: audit_log.user_agent nullable)
    @Column(name = "user_agent", columnDefinition = "NVARCHAR(MAX)")
    private String userAgent;

    // Renamed from "timestamp" -> DB column is created_at
    @Column(name = "created_at", nullable = false)
    private OffsetDateTime timestamp;

    @PrePersist
    public void prePersist() {
        if (timestamp == null)
            timestamp = OffsetDateTime.now();
    }
}
