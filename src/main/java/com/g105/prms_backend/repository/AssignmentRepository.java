package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.Assignment;

/**
 * Truy vấn allocation (bản ghi phân bổ nhân sự vào dự án) — nguồn dữ liệu để
 * tính workload, phát hiện conflict case và xác định ai được giao task.
 * Quy ước "đang hiệu lực" ở tầng này: status thuộc {Confirmed, Active};
 * Proposed là phân bổ chưa chốt, chỉ tính khi cần nhìn tải tương lai.
 */
public interface AssignmentRepository extends JpaRepository<Assignment, Long> {

    /**
     * Các phân bổ đang thực sự chiếm công suất của 1 nhân sự (Confirmed hoặc Active).
     * Không lấy Proposed vì phân bổ đó chưa được chốt, cũng không lấy bản ghi đã xoá mềm.
     * So sánh chuỗi dựa vào collation không phân biệt hoa/thường của SQL Server.
     */
    @Query("SELECT a FROM Assignment a WHERE a.staff.staffId = :staffId "
            + "AND a.status IN ('Confirmed','Active') AND a.deleted = false")
    List<Assignment> findActiveByStaff(@Param("staffId") Integer staffId);

    /**
     * Tổng phần trăm công suất một nhân sự đang bị chiếm — con số dùng để cảnh báo
     * "[Vượt công suất]" khi vượt 100% và để sinh conflict case.
     * COALESCE trả 0 thay vì null khi nhân sự chưa có phân bổ nào, để bên gọi khỏi phải kiểm tra null.
     *
     * @return tổng allocationPercent của các phân bổ Confirmed/Active, 0 nếu không có
     */
    @Query("SELECT COALESCE(SUM(a.allocationPercent), 0) FROM Assignment a "
            + "WHERE a.staff.staffId = :staffId AND a.status IN ('Confirmed','Active') AND a.deleted = false")
    java.math.BigDecimal sumAllocationByStaff(@Param("staffId") Integer staffId);

    /**
     * Bức tranh tải "kể cả sắp tới": ngoài Confirmed/Active còn tính cả Proposed —
     * phân bổ đã đề xuất nhưng chưa chốt. Dùng khi cần kiểm tra trùng dự án / trùng
     * khoảng thời gian trước lúc TL gửi ứng viên, để không đề xuất chồng lên chỗ đã giữ.
     */
    @Query("SELECT a FROM Assignment a WHERE a.staff.staffId = :staffId "
            + "AND a.status IN ('Proposed','Confirmed','Active') AND a.deleted = false")
    List<Assignment> findFutureActiveByStaff(@Param("staffId") Integer staffId);

    /**
     * Toàn bộ lịch sử phân bổ của 1 nhân sự, không lọc trạng thái — dùng cho màn
     * xem hồ sơ nguồn lực. Sắp xếp theo ngày bắt đầu giảm dần để việc gần nhất lên đầu.
     */
    @Query("SELECT a FROM Assignment a WHERE a.staff.staffId = :staffId AND a.deleted = false "
            + "ORDER BY a.startDate DESC")
    List<Assignment> findAllByStaffOrderByStartDateDesc(@Param("staffId") Integer staffId);

    /**
     * SCR-30: chỉ allocation đã sinh từ request PM duyệt mới là nguồn giao task.
     *
     * Trả lời câu hỏi "PM được giao task cho những ai trong dự án này?".
     * Hai điều kiện lọc là cố ý: allocationRequestId IS NOT NULL loại các bản ghi
     * nhập tay / dữ liệu cũ không đi qua luồng duyệt, còn CONFIRMED/ACTIVE loại
     * phân bổ mới chỉ ở mức đề xuất hoặc đã kết thúc.
     */
    @Query("SELECT a FROM Assignment a WHERE a.project.projectId = :projectId "
            + "AND a.deleted = false AND a.allocationRequestId IS NOT NULL "
            + "AND UPPER(a.status) IN ('CONFIRMED','ACTIVE') ORDER BY a.staff.fullName")
    List<Assignment> findTaskAssignableByProject(@Param("projectId") Long projectId);

    /**
     * Kiểm tra 1 nhân sự có đủ điều kiện nhận task của dự án này không —
     * cùng bộ điều kiện với findTaskAssignableByProject nhưng chỉ cần biết
     * có/không, dùng để chặn PM giao task cho người ngoài phân bổ chính thức.
     */
    @Query("SELECT COUNT(a) > 0 FROM Assignment a WHERE a.project.projectId = :projectId "
            + "AND a.staff.staffId = :staffId AND a.deleted = false "
            + "AND a.allocationRequestId IS NOT NULL "
            + "AND UPPER(a.status) IN ('CONFIRMED','ACTIVE')")
    boolean existsTaskAssignableByProjectAndStaff(@Param("projectId") Long projectId,
                                                  @Param("staffId") Integer staffId);

    /**
     * Trả lại công suất khi task hoàn thành: đóng các allocation gắn với task này
     * (CONFIRMED/ACTIVE -> COMPLETED) để chúng không còn được cộng vào
     * sumAllocationByStaff nữa.
     *
     * Dùng native query vì entity Assignment KHÔNG map cột task_id (chỉ có FK
     * fk_alloc_task ở DB). 'COMPLETED' đã nằm sẵn trong chk_alloc_status nên
     * KHÔNG cần đổi schema.
     *
     * @return số dòng allocation đã được đóng (0 nếu task không giữ phân bổ nào)
     */
    /**
     * Các phân bổ đang giữ chỗ năng lực của một nhân sự và giao nhau với khoảng
     * [from, to] — đầu vào cho chuỗi Reserved Capacity.
     *
     * <p>Điều kiện allocation_request_id khác null là thứ phân biệt phân bổ CHÍNH
     * THỨC (sinh ra từ yêu cầu nguồn lực đã được PM duyệt) với các dòng phân bổ do
     * luồng khác tạo. Nhờ vậy mức giữ chỗ và khối lượng công việc theo task là hai
     * chuỗi số độc lập, không bao giờ đếm trùng cùng một bản ghi.
     */
    @Query("SELECT a FROM Assignment a WHERE a.staff.staffId = :staffId "
            + "AND a.deleted = false "
            + "AND a.allocationRequestId IS NOT NULL "
            + "AND UPPER(a.status) IN ('CONFIRMED', 'ACTIVE') "
            + "AND a.startDate <= :to AND a.endDate >= :from")
    List<Assignment> findReservationsByStaffInRange(@Param("staffId") Integer staffId,
                                                    @Param("from") java.time.LocalDate from,
                                                    @Param("to") java.time.LocalDate to);

    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE allocation SET status = N'COMPLETED', updated_at = SYSDATETIME() "
            + "WHERE task_id = :taskId AND is_deleted = 0 "
            + "AND UPPER(status) IN ('CONFIRMED','ACTIVE')", nativeQuery = true)
    int releaseAllocationsByTask(@Param("taskId") Long taskId);
}
