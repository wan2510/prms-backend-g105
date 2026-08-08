package com.g105.prms_backend.model.dto.notification;

import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

/** FT-22 — 1 dòng thông báo in-app trả về cho client. */
@Data
@Builder
@AllArgsConstructor
public class NotificationDto {
    private Long id;
    private String eventType;
    private String title;
    private String message;
    private String status;
    private boolean read;
    private OffsetDateTime createdAt;
}
