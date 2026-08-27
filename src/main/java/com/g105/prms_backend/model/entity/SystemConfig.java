package com.g105.prms_backend.model.entity;

import java.math.BigDecimal;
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
 * SCR-53 (UC-30/UC-47, FT-32/33/63) — cấu hình tích hợp Azure DevOps do Admin
 * quản lý qua UI, thay cho việc chỉ đọc từ application.properties.
 *
 * Bảng system_config KHÔNG có trong PRMS_DB gốc — bổ sung additive;
 * spring.jpa.hibernate.ddl-auto=update nên Hibernate tự tạo bảng khi chạy.
 * Thiết kế 1 dòng duy nhất (singleton row): SystemConfigService luôn đọc/ghi
 * dòng đầu tiên.
 *
 * LƯU Ý BẢO MẬT: patToken lưu nguyên văn trong DB (cùng mức bảo vệ với
 * DB credential hiện tại của dự án); API KHÔNG BAO GIỜ trả plaintext về FE
 * (chỉ trả dạng mask ••••+4 ký tự cuối). Mã hoá at-rest thuộc tầng hạ tầng
 * (TDE/secret manager) — xem báo cáo phiên.
 */
@Entity
@Table(name = "system_config")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class SystemConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "config_id")
    private Integer configId;

    /** Tên tổ chức Azure DevOps (phần sau https://dev.azure.com/). */
    @Column(name = "azure_organization", length = 200)
    private String organization;

    /** Personal Access Token — không bao giờ trả plaintext ra API. */
    @Column(name = "azure_pat", length = 512)
    private String patToken;

    @Column(name = "azure_api_version", length = 20)
    private String apiVersion;

    /** FDS: sync interval (phút) — hiện dùng cho hiển thị/kế hoạch scheduled sync. */
    @Column(name = "sync_interval_minutes")
    private Integer syncIntervalMinutes;

    /** Kết quả lần đồng bộ gần nhất, để ADMIN biết tích hợp còn chạy tốt hay không. */
    @Column(name = "last_sync_at")
    private OffsetDateTime lastSyncAt;

    /** SUCCESS | PARTIAL | FAILED. */
    @Column(name = "last_sync_status", length = 20)
    private String lastSyncStatus;

    /** Thông báo lỗi chi tiết của lần đồng bộ gần nhất (giới hạn 1000 ký tự). */
    @Column(name = "last_sync_message", length = 1000)
    private String lastSyncMessage;

    /** Tên ADMIN sửa cấu hình lần cuối, lưu dạng chuỗi chứ không phải khoá ngoại. */
    @Column(name = "updated_by", length = 100)
    private String updatedBy;

    // ── Tham số của mô hình tính effort ─────────────────────────────────
    // Ba con số dưới đây trước đây nằm trong application.properties, tức muốn đổi
    // phải sửa file rồi khởi động lại máy chủ. Đưa xuống DB để ADMIN tự chỉnh trên
    // giao diện, vì chúng là quy ước NGHIỆP VỤ của từng doanh nghiệp chứ không phải
    // thông số kỹ thuật của lần triển khai. Cả ba đều NULLable: null nghĩa là chưa
    // ai chỉnh, hệ thống dùng giá trị mặc định trong application.properties.

    /**
     * Số giờ làm việc tiêu chuẩn của một ngày công — chính là số 8 ở mẫu số trong
     * công thức effort = giờ kế hoạch / (số ngày công × số giờ chuẩn) × 100.
     * Doanh nghiệp làm 7 giờ/ngày hay 6 giờ/ngày chỉ cần đổi ở đây.
     */
    // DECIMAL để cho phép số giờ chuẩn lẻ (vd 8.5, 8.75 giờ/ngày công).
    @Column(name = "standard_hours_per_day", precision = 5, scale = 2)
    private BigDecimal standardHoursPerDay;

    /** Ngưỡng coi là quá tải, đơn vị phần trăm mỗi ngày công. */
    @Column(name = "over_allocation_threshold")
    private Integer overAllocationThreshold;

    /** Độ dài cửa sổ nhìn tới trước khi tính đỉnh tải, đơn vị ngày. */
    @Column(name = "planning_horizon_days")
    private Integer planningHorizonDays;

    /**
     * Ba cột dưới đây là di sản của thiết kế "bảng cấu hình dạng key-value"
     * và đều là NOT NULL, nên prePersist phải điền giá trị mặc định
     * ("azure.devops" / chuỗi rỗng / "JSON") cho đủ ràng buộc.
     * SystemConfigService KHÔNG đọc hay ghi ba cột này — cấu hình thật nằm ở
     * các cột azure_* phía trên.
     */
    @Column(name = "config_key", nullable = false, length = 150)
    private String configKey;

    @Column(name = "config_value", columnDefinition = "NVARCHAR(MAX)", nullable = false)
    private String configValue;

    @Column(name = "value_type", nullable = false, length = 30)
    private String valueType;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @Column(name = "updated_at")
    private OffsetDateTime updatedAt;

    @PrePersist
    void prePersist() {
        createdAt = updatedAt = OffsetDateTime.now();
        if (configKey == null) configKey = "azure.devops";
        if (configValue == null) configValue = "";
        if (valueType == null) valueType = "JSON";
    }
}
