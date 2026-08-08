package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.notification.NotificationDto;
import com.g105.prms_backend.model.entity.Account;
import com.g105.prms_backend.model.entity.Notification;
import com.g105.prms_backend.repository.NotificationRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

/**
 * FT-22 — Thông báo in-app. Các service khác gọi {@link #notify} để đẩy thông báo;
 * người dùng đọc qua NotificationController. Chưa gửi email (kênh IN_APP).
 */
@Service
@RequiredArgsConstructor
public class NotificationService {

    /** Mã sự kiện — dùng chung BE/FE, FE map sang icon nên không được đổi tuỳ tiện. */
    public static final String EVT_ASSIGNMENT          = "ASSIGNMENT";
    public static final String EVT_CONFLICT_CREATED    = "CONFLICT_CREATED";
    public static final String EVT_RESOLUTION_PROPOSED = "RESOLUTION_PROPOSED";
    public static final String EVT_RESOLUTION_ACCEPTED = "RESOLUTION_ACCEPTED";
    public static final String EVT_CONFLICT_ESCALATED  = "CONFLICT_ESCALATED";
    public static final String EVT_ESCALATION_DECIDED  = "ESCALATION_DECIDED";
    public static final String EVT_LEAVE_DECIDED       = "LEAVE_DECIDED";
    public static final String EVT_LEAVE_REOPENED      = "LEAVE_REOPENED";

    /** Số dòng mặc định/tối đa khi đọc danh sách. */
    public static final int DEFAULT_LIMIT = 50;
    public static final int MAX_LIMIT     = 200;

    private static final String ACTIVE = "ACTIVE";

    private final NotificationRepository notificationRepo;
    private final UserAccountRepository accountRepo;
    private final CurrentUserService currentUser;

    // ── Ghi thông báo (gọi từ các luồng nghiệp vụ) ──────────────────────

    /**
     * Đẩy thông báo cho 1 account.
     *
     * <p>REQUIRES_NEW là bắt buộc, không phải tuỳ chọn: nếu chạy chung transaction
     * với hàm gọi thì một lỗi khi ghi notification sẽ đánh dấu transaction là
     * rollback-only, và cả hành động nghiệp vụ (tạo conflict, duyệt đơn...) sẽ đổ
     * lúc commit — dù try/catch bên dưới đã nuốt exception ở tầng Java. Tách
     * transaction riêng thì hỏng thông báo chỉ mất thông báo.</p>
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void notify(Integer accountId, String eventType, String title, String message) {
        if (accountId == null) return;
        try {
            Account recipient = accountRepo.findById(accountId).orElse(null);
            if (recipient == null) return;
            notificationRepo.save(Notification.builder()
                    .recipient(recipient)
                    .eventType(eventType)
                    .title(title)
                    .message(message)
                    .channel("IN_APP")
                    .status("SENT")
                    .sentAt(OffsetDateTime.now())
                    .build());
        } catch (Exception ignore) {
            // thông báo lỗi không được làm hỏng hành động chính
        }
    }

    /** Tiện ích: đẩy thông báo theo staffId (tìm account gắn với staff). */
    public void notifyStaff(Integer staffId, String eventType, String title, String message) {
        if (staffId == null) return;
        accountRepo.findByStaff_StaffIdAndDeletedFalse(staffId)
                .ifPresent(acc -> notify(acc.getUserId(), eventType, title, message));
    }

    /**
     * Đẩy thông báo cho nhiều staff cùng lúc (nhiều PM/TL của các dự án liên quan).
     * Lọc trùng vì một người có thể liên quan qua nhiều dự án — nếu không sẽ nhận
     * cùng một nội dung vài lần.
     */
    public void notifyStaffIds(Collection<Integer> staffIds, String eventType,
                               String title, String message) {
        if (staffIds == null) return;
        for (Integer id : new LinkedHashSet<>(staffIds)) {
            notifyStaff(id, eventType, title, message);
        }
    }

    /** Đẩy thông báo cho mọi tài khoản ACTIVE của một vai trò (RM, DIRECTOR, HR...). */
    public void notifyRole(String roleCode, String eventType, String title, String message) {
        if (roleCode == null) return;
        for (var acc : accountRepo.findActiveByRoleCode(roleCode, ACTIVE)) {
            notify(acc.getUserId(), eventType, title, message);
        }
    }

    // ── Đọc (cho người dùng hiện tại) ───────────────────────────────────

    @Transactional(readOnly = true)
    public List<NotificationDto> listMine(int limit) {
        Integer me = currentUser.getAccount().getUserId();
        int size = Math.min(Math.max(limit, 1), MAX_LIMIT);
        return notificationRepo
                .findByRecipient_UserIdOrderByCreatedAtDesc(me, PageRequest.of(0, size)).stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional(readOnly = true)
    public long unreadCount() {
        Integer me = currentUser.getAccount().getUserId();
        return notificationRepo.countByRecipient_UserIdAndReadAtIsNull(me);
    }

    @Transactional
    public void markRead(Long id) {
        Integer me = currentUser.getAccount().getUserId();
        Notification n = notificationRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy thông báo", HttpStatus.NOT_FOUND));
        if (!n.getRecipient().getUserId().equals(me)) {
            throw new AppException("Không có quyền với thông báo này", HttpStatus.FORBIDDEN);
        }
        if (n.getReadAt() == null) {
            n.setReadAt(OffsetDateTime.now());
            n.setStatus("READ");
            notificationRepo.save(n);
        }
    }

    @Transactional
    public void markAllRead() {
        Integer me = currentUser.getAccount().getUserId();
        var now = OffsetDateTime.now();
        var list = notificationRepo.findByRecipient_UserIdOrderByCreatedAtDesc(me);
        for (Notification n : list) {
            if (n.getReadAt() == null) {
                n.setReadAt(now);
                n.setStatus("READ");
            }
        }
        notificationRepo.saveAll(list);
    }

    private NotificationDto toDto(Notification n) {
        return NotificationDto.builder()
                .id(n.getNotificationLogId())
                .eventType(n.getEventType())
                .title(n.getTitle())
                .message(n.getMessage())
                .status(n.getStatus())
                .read(n.getReadAt() != null)
                .createdAt(n.getCreatedAt())
                .build();
    }
}
