package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.AllocationRequest;

/**
 * Truy vấn allocation request — yêu cầu xin nhân sự do PM tạo, TL chọn ứng viên,
 * PM duyệt. Mọi truy vấn ở đây đều loại bản ghi đã xoá mềm (deleted = true).
 * Trạng thái nghiệp vụ do service ghi: SUBMITTED, REVIEWED, ALLOCATED,
 * CONFLICTED, CANCELLED — nên các query so sánh trạng thái đều bỏ qua hoa/thường.
 */
public interface AllocationRequestRepository extends JpaRepository<AllocationRequest, Long> {

    /** PM xem yêu cầu do mình tạo (SCR-47). */
    List<AllocationRequest> findByRequestedByPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(Integer pmStaffId);

    /** Danh sách theo trạng thái (TL xem các yêu cầu đang mở). */
    List<AllocationRequest> findByStatusIgnoreCaseAndDeletedFalseOrderByCreatedAtDesc(String status);

    List<AllocationRequest> findByDeletedFalseOrderByCreatedAtDesc();

    /**
     * Tất cả yêu cầu của 1 dự án — dùng để chặn TL gửi trùng 1 nhân sự
     * cho 2 yêu cầu khác nhau của cùng dự án (SCR-48).
     */
    List<AllocationRequest> findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(Long projectId);

    /** Đếm yêu cầu theo trạng thái — phục vụ badge/dashboard (SCR-23). */
    long countByStatusIgnoreCaseAndDeletedFalse(String status);

    /**
     * Các yêu cầu đang "giữ chỗ" 1 nhân sự (TL đã gửi, PM chưa duyệt). Dùng để
     * hiển thị tải sắp tới của ứng viên bên cạnh phần đã phân bổ chính thức.
     */
    List<AllocationRequest> findByRequestedStaff_StaffIdAndDeletedFalse(Integer staffId);

    /**
     * Tất cả yêu cầu con của MỘT nhóm (cùng một lần PM tạo). RM dùng để dựng "giỏ"
     * ứng viên và đếm số lượng tuyển theo trạng thái trong từng vị trí.
     */
    List<AllocationRequest> findByGroupIdAndDeletedFalseOrderByIdAsc(Long groupId);

    /**
     * Hộp thư của 1 TL (SCR-48). ĐỊNH TUYẾN THEO VỊ TRÍ (bỏ cơ chế PM chỉ định TL):
     * TL thấy một yêu cầu khi
     *   (a) yêu cầu đã được TL này nhận xử lý (reviewedByTl = TL — set khi TL gửi
     *       ứng viên / báo xung đột), HOẶC
     *   (b) TL phụ trách một phòng ban có Vị trí công việc TRÙNG với vị trí mà yêu
     *       cầu đòi hỏi (department.jobPosition = request.jobPosition).
     * Yêu cầu dữ liệu cũ không có jobPosition chỉ hiện qua nhánh (a).
     * status = null → lấy mọi trạng thái.
     */
    @Query("SELECT a FROM AllocationRequest a WHERE a.deleted = false "
            + "AND (a.reviewedByTl.staffId = :tlStaffId "
            + "     OR EXISTS (SELECT 1 FROM Department d WHERE d.deleted = false "
            + "                AND d.teamLead.staffId = :tlStaffId "
            + "                AND d.jobPosition.jobPositionId = a.jobPosition.jobPositionId)) "
            + "AND (:status IS NULL OR UPPER(a.status) = UPPER(:status)) "
            + "ORDER BY a.createdAt DESC")
    List<AllocationRequest> findForTl(@Param("tlStaffId") Integer tlStaffId,
                                      @Param("status") String status);

    /**
     * Hộp thư của RM (không giới hạn theo dự án/PM nào — RM giám sát toàn bộ):
     * status rỗng → mặc định PENDING + REVIEWED (hai điểm RM cần hành động),
     * status cụ thể → đúng như PM/TL, để RM lọc xem lịch sử ALLOCATED/CANCELLED.
     */
    @Query("SELECT a FROM AllocationRequest a WHERE a.deleted = false "
            + "AND ((:status IS NULL AND UPPER(a.status) IN ('PENDING','REVIEWED')) "
            + "     OR (:status IS NOT NULL AND UPPER(a.status) = UPPER(:status))) "
            + "ORDER BY a.createdAt DESC")
    List<AllocationRequest> findForRm(@Param("status") String status);
}