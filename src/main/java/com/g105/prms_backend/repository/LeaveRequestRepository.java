package com.g105.prms_backend.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.LeaveRequest;

/**
 * Truy vấn đơn nghỉ phép (leave request): STAFF gửi đơn, TEAM_LEAD duyệt, RM có
 * thể mở lại đơn đã quyết định. Mọi query đều bỏ bản ghi đã xoá mềm.
 *
 * LƯU Ý VỀ GIÁ TRỊ TRẠNG THÁI: trong DB (CHECK constraint chk_leave_status) đơn
 * được duyệt lưu là 'ACCEPTED', KHÔNG phải 'APPROVED' — hằng số
 * {@code HrStatus.LEAVE_APPROVED} chính là chuỗi "ACCEPTED" và đó là giá trị
 * service ghi xuống. Các query bên dưới đang so sánh với chuỗi 'APPROVED';
 * xem ghi chú tại từng method.
 */
public interface LeaveRequestRepository extends JpaRepository<LeaveRequest, Long> {

    /** UC-07 BR-01: staff see only their own leave requests. */
    @Query("SELECT l FROM LeaveRequest l WHERE l.staff.staffId = :staffId "
            + "AND l.deleted = false ORDER BY l.createdAt DESC")
    List<LeaveRequest> findByStaff(@Param("staffId") Integer staffId);

    /** UC-07 BR-01: RM sees leave requests for all staff. */
    @Query("SELECT l FROM LeaveRequest l WHERE l.deleted = false ORDER BY l.createdAt DESC")
    List<LeaveRequest> findAllActive();

    /**
     * Overlap guard: an already APPROVED or PENDING request covering the same period.
     *
     * Chặn một nhân sự gửi hai đơn nghỉ đè lên nhau. Điều kiện
     * {@code startDate <= :endDate AND endDate >= :startDate} là công thức giao nhau
     * của hai khoảng ngày đóng — chỉ cần chạm nhau đúng 1 ngày cũng bị coi là trùng.
     *
     * Giả định "đơn còn ràng buộc" = trạng thái nằm trong ('PENDING','APPROVED');
     * đơn REJECTED hoặc CANCELLED cố ý không tính, vì nhân sự được phép xin lại
     * đúng khoảng thời gian đó.
     *
     * Cần biết khi đọc: trạng thái đã duyệt trong DB là 'ACCEPTED', nên nhánh
     * 'APPROVED' của câu lệnh này không khớp bản ghi nào — trên thực tế guard chỉ
     * còn chặn được đơn đang PENDING.
     *
     * @param startDate ngày bắt đầu của đơn đang xin, tính cả ngày này
     * @param endDate   ngày kết thúc của đơn đang xin, tính cả ngày này
     * @return true nếu đã tồn tại đơn khác phủ lên khoảng thời gian này
     */
    @Query("SELECT COUNT(l) > 0 FROM LeaveRequest l WHERE l.staff.staffId = :staffId "
            + "AND l.status IN ('PENDING','APPROVED') AND l.deleted = false "
            + "AND l.startDate <= :endDate AND l.endDate >= :startDate")
    boolean existsOverlapping(@Param("staffId") Integer staffId,
                              @Param("startDate") LocalDate startDate,
                              @Param("endDate") LocalDate endDate);

    /**
     * Approved-leave markers in a period (workload/dashboard views, UC-23/UC-39).
     *
     * Trả lời "trong khoảng này có ai đang nghỉ phép đã được duyệt?" — kết quả được
     * vẽ thành leave marker trên biểu đồ workload và dùng để đếm số người nghỉ
     * trong ngày trên dashboard HR. Cùng công thức giao khoảng ngày như
     * existsOverlapping: lấy cả đơn chỉ phủ một phần khoảng cần xem.
     *
     * Cần biết khi đọc: query lọc theo chuỗi 'APPROVED', trong khi đơn được duyệt
     * lưu trong DB là 'ACCEPTED' — nên hiện tại nó không trả về đơn nào.
     */
    @Query("SELECT l FROM LeaveRequest l WHERE l.status = 'APPROVED' AND l.deleted = false "
            + "AND l.startDate <= :endDate AND l.endDate >= :startDate")
    List<LeaveRequest> findApprovedInPeriod(@Param("startDate") LocalDate startDate,
                                            @Param("endDate") LocalDate endDate);
}
