package com.g105.prms_backend.service;

import java.util.Set;

/**
 * Nguồn DUY NHẤT ánh xạ Resolution Type (loại phương án đã chốt làm Final Decision)
 * sang HÀNH ĐỘNG được phép thực thi trên màn xử lý xung đột.
 *
 * <p>Cả hai con đường xử lý xung đột dùng chung lớp này để KHÔNG nhân đôi business
 * logic (yêu cầu #7): luồng thống nhất thường (PM/RM/TL bỏ phiếu) và luồng Director
 * escalation cùng ghi một {@code Conflict.finalDecisionType}, rồi mọi nơi cần biết
 * "hành động nào được phép" đều hỏi lại đúng lớp này.
 *
 * <p>Chỉ dùng các Resolution Type ĐÃ CÓ trong hệ thống — không tạo type mới:
 * <ul>
 *   <li>{@code REBALANCE_ALLOCATION}, {@code ADJUST_TIMELINE} → EDIT_ALLOCATION (Sửa phân bổ)</li>
 *   <li>{@code SUBSTITUTE_STAFF} → CHANGE_STAFF (Thay người)</li>
 *   <li>{@code INITIATE_TRAINING} → TRAINING (không có hành động allocation, và KHÔNG tự resolve)</li>
 * </ul>
 *
 * <p>Create Hiring Request KHÔNG phải một Resolution Type (quyết định của BA): vì
 * vậy khi đã chốt Final Decision, hành động này không khớp bất kỳ type nào và bị
 * khoá. Trước khi chốt thì không bị lớp này ràng buộc.
 */
public final class ResolutionPolicy {

    private ResolutionPolicy() {}

    /** Hành động thực thi tương ứng một Final Decision. */
    public enum ConflictAction {
        /** Sửa phân bổ (đổi ngày/giờ → % effort). */
        EDIT_ALLOCATION,
        /** Thay / phân công lại nhân sự. */
        CHANGE_STAFF,
        /** Lập kế hoạch đào tạo — không đổi allocation. */
        TRAINING,
        /** Không khớp Final Decision đã chốt (vd Create Hiring khi type khác). */
        NONE
    }

    /** Các Resolution Type hợp lệ để chốt làm Final Decision.
     *  OTHER = phương án TỰ NHẬP (text tự do, vd "tuyển nhân sự ngoài"): khi đã chốt
     *  loại này thì RM được MỞ KHOÁ toàn bộ hành động thực thi (Sửa phân bổ / Thay
     *  người / Tạo yêu cầu tuyển dụng) thay vì bị bó vào đúng một hành động. */
    public static final Set<String> VALID_RESOLUTION_TYPES = Set.of(
            "REBALANCE_ALLOCATION", "ADJUST_TIMELINE", "SUBSTITUTE_STAFF", "INITIATE_TRAINING", "OTHER");

    public static boolean isValidResolutionType(String type) {
        return type != null && VALID_RESOLUTION_TYPES.contains(type.trim().toUpperCase());
    }

    /** Hành động ĐƯỢC PHÉP khi Final Decision là {@code resolutionType}. */
    public static ConflictAction allowedAction(String resolutionType) {
        if (resolutionType == null) return ConflictAction.NONE;
        return switch (resolutionType.trim().toUpperCase()) {
            case "REBALANCE_ALLOCATION", "ADJUST_TIMELINE" -> ConflictAction.EDIT_ALLOCATION;
            case "SUBSTITUTE_STAFF" -> ConflictAction.CHANGE_STAFF;
            case "INITIATE_TRAINING" -> ConflictAction.TRAINING;
            default -> ConflictAction.NONE;
        };
    }

    /** Thông điệp chuẩn khi một hành động không khớp Final Decision đã chốt. */
    public static final String MISMATCH_MESSAGE =
            "Action is unavailable because it does not match the confirmed final decision.";
}
