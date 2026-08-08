package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Notification;

public interface NotificationRepository extends JpaRepository<Notification, Long> {

    /**
     * Thông báo của một account, mới nhất trước — KHÔNG giới hạn.
     * Chỉ dùng cho markAllRead (cần duyệt hết mới đánh dấu được toàn bộ);
     * màn hình đọc dùng bản có Pageable bên dưới.
     */
    List<Notification> findByRecipient_UserIdOrderByCreatedAtDesc(Integer accountId);

    /**
     * Bản có giới hạn cho chuông thông báo. Người dùng lâu năm có thể tích hàng
     * trăm dòng; tải hết mỗi lần mở chuông là lãng phí và chậm dần theo thời gian.
     */
    List<Notification> findByRecipient_UserIdOrderByCreatedAtDesc(Integer accountId, Pageable pageable);

    /** Đếm thông báo chưa đọc (read_at NULL) của account. */
    long countByRecipient_UserIdAndReadAtIsNull(Integer accountId);
}
