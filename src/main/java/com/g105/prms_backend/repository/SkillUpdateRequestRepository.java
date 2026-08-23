package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.SkillUpdateRequest;

/**
 * Truy vấn skill update request — yêu cầu cập nhật kỹ năng do STAFF gửi, HR duyệt
 * rồi mở lịch đánh giá giao cho TL chấm. Mọi query đều bỏ bản ghi đã xoá mềm.
 *
 * LƯU Ý VỀ GIÁ TRỊ TRẠNG THÁI: CHECK constraint chk_sur_status của DB chỉ nhận
 * PENDING | TESTING | PASSED | NOT_PASSED | CANCELLED. Hai khái niệm nghiệp vụ
 * "đã lên lịch" và "đã có kết quả" cùng được lưu là TESTING (xem
 * {@code HrStatus.SKILL_REQ_SCHEDULED} / {@code SKILL_REQ_REVIEWED}), phân biệt
 * lúc chạy bằng cột assessedAt. Các query bên dưới lại liệt kê 'SCHEDULED' và
 * 'REVIEWED' — hai chuỗi đó không tồn tại trong DB; xem ghi chú tại từng method.
 */
public interface SkillUpdateRequestRepository extends JpaRepository<SkillUpdateRequest, Long> {

    /**
     * UC-05 BR-01: at most one open request per staff+skill.
     *
     * Chặn STAFF gửi hai yêu cầu cho cùng một kỹ năng khi yêu cầu cũ chưa đóng.
     * "Còn mở" ở đây được hiểu là chưa có kết luận: đã PASSED, NOT_PASSED hay
     * CANCELLED thì nhân viên được phép xin lại kỹ năng đó.
     *
     * Cần biết khi đọc: danh sách trạng thái ('PENDING','SCHEDULED','REVIEWED')
     * bỏ sót giá trị TESTING thực tế đang nằm trong DB, nên yêu cầu đang trong
     * giai đoạn chờ đánh giá không được guard này nhận ra.
     */
    @Query("SELECT COUNT(r) > 0 FROM SkillUpdateRequest r "
            + "WHERE r.staff.staffId = :staffId AND r.skillset.skillsetId = :skillsetId "
            + "AND r.status IN ('PENDING','SCHEDULED','REVIEWED') AND r.deleted = false")
    boolean existsOpenForStaffAndSkill(@Param("staffId") Integer staffId,
                                       @Param("skillsetId") Integer skillsetId);

    /** UC-52 BR-01: HR sees all requests, most recent first. */
    @Query("SELECT r FROM SkillUpdateRequest r WHERE r.deleted = false ORDER BY r.createdAt DESC")
    List<SkillUpdateRequest> findAllActive();

    /** SCR-13: Staff sees only their own requests. */
    @Query("SELECT r FROM SkillUpdateRequest r WHERE r.staff.staffId = :staffId "
            + "AND r.deleted = false ORDER BY r.createdAt DESC")
    List<SkillUpdateRequest> findByStaff(@Param("staffId") Integer staffId);

    /** SCR-13: TL sees only requests from members of the team they lead. */
    @Query("SELECT r FROM SkillUpdateRequest r WHERE r.staff.team.teamLead.staffId = :tlStaffId "
            + "AND r.deleted = false ORDER BY r.createdAt DESC")
    List<SkillUpdateRequest> findByTeamLead(@Param("tlStaffId") Integer tlStaffId);

    /**
     * HR dashboard widget: open skill-request count (UC-39).
     *
     * Đếm số yêu cầu HR còn phải xử lý, dùng cùng định nghĩa "còn mở" với
     * existsOpenForStaffAndSkill — và cũng thừa hưởng cùng vấn đề: bộ trạng thái
     * liệt kê không có 'TESTING' nên con số này chỉ phản ánh phần PENDING.
     */
    @Query("SELECT COUNT(r) FROM SkillUpdateRequest r "
            + "WHERE r.status IN ('PENDING','SCHEDULED','REVIEWED') AND r.deleted = false")
    long countOpen();
}
