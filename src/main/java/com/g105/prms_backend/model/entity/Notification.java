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
 * FT-22 — Thông báo trong hệ thống (in-app). Bảng notification_log.
 * Hiện chỉ gửi qua kênh IN_APP; các kênh EMAIL/TEAMS để mở rộng sau.
 */
@Entity
@Table(name = "notification_log")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class Notification {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "notification_log_id")
    private Long notificationLogId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "recipient_account_id", nullable = false)
    private Account recipient;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    /** NVARCHAR bắt buộc: tiêu đề là tiếng Việt, để varchar sẽ mất dấu thành "?". */
    @Column(name = "title", columnDefinition = "NVARCHAR(250)")
    private String title;

    @Column(name = "message", columnDefinition = "NVARCHAR(MAX)")
    private String message;

    @Column(name = "channel", nullable = false, length = 30)
    private String channel;

    @Column(name = "status", nullable = false, length = 30)
    private String status;

    @Column(name = "sent_at")
    private OffsetDateTime sentAt;

    @Column(name = "read_at")
    private OffsetDateTime readAt;

    @Column(name = "error_detail", columnDefinition = "NVARCHAR(MAX)")
    private String errorDetail;

    @Column(name = "created_at", nullable = false)
    private OffsetDateTime createdAt;

    @PrePersist
    void prePersist() {
        if (createdAt == null) createdAt = OffsetDateTime.now();
        if (channel == null) channel = "IN_APP";
        if (status == null) status = "SENT";
    }
}
