package com.g105.prms_backend.util;

public final class HrStatus {

    private HrStatus() {
    }

    // ── StaffMember.status (Active | OnLeave | Resigned | Terminated) ──
    public static final String STAFF_ACTIVE = "ACTIVE";
    public static final String STAFF_ON_LEAVE = "ON_LEAVE";
    public static final String STAFF_RESIGNED = "RESIGNED";
    public static final String STAFF_TERMINATED = "TERMINATED";

    // ── UserAccount.status (matches CustomUserDetailsService checks) ──
    public static final String ACCOUNT_ACTIVE = "ACTIVE";
    public static final String ACCOUNT_LOCKED = "LOCKED";
    public static final String ACCOUNT_DISABLED = "DISABLED";
    public static final String ACCOUNT_PENDING_ACTIVATION = "PENDING_ACTIVATION";

    // ── SkillUpdateRequest.status ──
    // Khớp DB chk_sur_status: PENDING | TESTING | PASSED | NOT_PASSED | CANCELLED.
    // DB không có ô riêng cho "đã lên lịch" (SCHEDULED) vs "đã có kết quả" (REVIEWED)
    // nên cả hai đều lưu TESTING; phân biệt runtime bằng SkillUpdateRequest.assessedAt
    // (đã có kết quả khi assessedAt != null).
    public static final String SKILL_REQ_PENDING = "PENDING";
    public static final String SKILL_REQ_SCHEDULED = "TESTING";
    public static final String SKILL_REQ_REVIEWED = "TESTING";
    public static final String SKILL_REQ_COMPLETED = "PASSED";
    public static final String SKILL_REQ_REJECTED = "NOT_PASSED";
    public static final String SKILL_REQ_CANCELLED = "CANCELLED";

    // ── EvaluationSchedule.status ──
    public static final String SCHEDULE_PENDING = "PENDING";
    public static final String SCHEDULE_ACCEPTED = "ACCEPTED";
    public static final String SCHEDULE_DECLINED = "DECLINED";
    public static final String SCHEDULE_CANCELLED = "CANCELLED";
    public static final String SCHEDULE_COMPLETED = "COMPLETED";

    // ── LeaveRequest.status (khớp DB CHECK chk_leave_status:
    //    PENDING | ACCEPTED | REJECTED | CANCELLED) ──
    public static final String LEAVE_PENDING = "PENDING";
    /** DB dùng ACCEPTED (không phải APPROVED) — nhãn hiển thị vẫn "Đã duyệt". */
    public static final String LEAVE_APPROVED = "ACCEPTED";
    public static final String LEAVE_REJECTED = "REJECTED";
    public static final String LEAVE_CANCELLED = "CANCELLED";

    /** Case-insensitive status comparison for legacy rows with mixed casing. */
    public static boolean is(String actual, String expected) {
        return actual != null && actual.equalsIgnoreCase(expected);
    }
}
