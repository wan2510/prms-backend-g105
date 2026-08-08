package com.g105.prms_backend.controller;

import java.util.List;
import java.util.Map;

import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import com.g105.prms_backend.model.dto.notification.NotificationDto;
import com.g105.prms_backend.service.NotificationService;

import lombok.RequiredArgsConstructor;

/** FT-22 — Thông báo in-app cho người dùng đang đăng nhập (mọi role). */
@RestController
@RequestMapping("/api/notifications")
@RequiredArgsConstructor
@PreAuthorize("isAuthenticated()")
public class NotificationController {

    private final NotificationService svc;

    /**
     * Danh sách thông báo của tôi (mới nhất trước).
     * Mặc định 50 dòng cho chuông; "Xem thêm" gọi lại với limit lớn hơn, trần 200.
     */
    @GetMapping
    public List<NotificationDto> listMine(
            @RequestParam(defaultValue = "" + NotificationService.DEFAULT_LIMIT) int limit) {
        return svc.listMine(limit);
    }

    /** Số thông báo chưa đọc (cho badge trên chuông). */
    @GetMapping("/unread-count")
    public Map<String, Long> unreadCount() {
        return Map.of("count", svc.unreadCount());
    }

    /** Đánh dấu 1 thông báo đã đọc. */
    @PatchMapping("/{id}/read")
    public Map<String, Boolean> markRead(@PathVariable Long id) {
        svc.markRead(id);
        return Map.of("ok", true);
    }

    /** Đánh dấu tất cả đã đọc. */
    @PatchMapping("/read-all")
    public Map<String, Boolean> markAllRead() {
        svc.markAllRead();
        return Map.of("ok", true);
    }
}
