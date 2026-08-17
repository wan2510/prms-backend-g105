package com.g105.prms_backend.repository;

import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.Allocation;

/**
 * Truy vấn allocation (bản ghi phân bổ nhân sự vào dự án) — nguồn dữ liệu để
 * tính workload, phát hiện conflict case và xác định ai được giao task.
 * Quy ước "đang hiệu lực" ở tầng này: status thuộc {Confirmed, Active};
 * Proposed là phân bổ chưa chốt, chỉ tính khi cần nhìn tải tương lai.
 */
public interface AssignmentRepository extends JpaRepository<Allocation, Long> {

    /**
     * Các phân bổ đang thực sự chiếm công suất của 1 nhân sự (Confirmed hoặc Active).
     * Không lấy Proposed vì phân bổ đó chưa được chốt, cũng không lấy bản ghi đã xoá mềm.
     * So sánh chuỗi dựa vào collation không phân biệt hoa/thường của SQL Server.
     */
    @Query("SELECT a FROM Allocation a WHERE a.staff.staffId = :staffId "
            + "AND a.status IN ('Confirmed','Active') AND a.deleted = false")
    List<Allocation> findActiveByStaff(@Param("staffId") Integer staffId);


    /**
     * Bức tranh tải "kể cả sắp tới": ngoài Confirmed/Active còn tính cả Proposed —
     * phân bổ đã đề xuất nhưng chưa chốt. Dùng khi cần kiểm tra trùng dự án / trùng
     * khoảng thời gian trước lúc TL gửi ứng viên, để không đề xuất chồng lên chỗ đã giữ.
     */
    @Query("SELECT a FROM Allocation a WHERE a.staff.staffId = :staffId "
            + "AND a.status IN ('Proposed','Confirmed','Active') AND a.deleted = false")
    List<Allocation> findFutureActiveByStaff(@Param("staffId") Integer staffId);

    /**
     * Toàn bộ lịch sử phân bổ của 1 nhân sự, không lọc trạng thái — dùng cho màn
     * xem hồ sơ nguồn lực. Sắp xếp theo ngày bắt đầu giảm dần để việc gần nhất lên đầu.
     */
    @Query("SELECT a FROM Allocation a WHERE a.staff.staffId = :staffId AND a.deleted = false "
            + "ORDER BY a.startDate DESC")
    List<Allocation> findAllByStaffOrderByStartDateDesc(@Param("staffId") Integer staffId);

    /**
     * SCR-30: chỉ allocation đã sinh từ request PM duyệt mới là nguồn giao task.
     *
     * Trả lời câu hỏi "PM được giao task cho những ai trong dự án này?".
     * Hai điều kiện lọc là cố ý: allocationRequestId IS NOT NULL loại các bản ghi
     * nhập tay / dữ liệu cũ không đi qua luồng duyệt, còn CONFIRMED/ACTIVE loại
     * phân bổ mới chỉ ở mức đề xuất hoặc đã kết thúc.
     */
    @Query("SELECT a FROM Allocation a WHERE a.project.projectId = :projectId "
            + "AND a.deleted = false AND a.allocationRequestId IS NOT NULL "
            + "AND UPPER(a.status) IN ('CONFIRMED','ACTIVE') ORDER BY a.staff.fullName")
    List<Allocation> findTaskAssignableByProject(@Param("projectId") Long projectId);

    /**
     * Kiểm tra 1 nhân sự có đủ điều kiện nhận task của dự án này không —
     * cùng bộ điều kiện với findTaskAssignableByProject nhưng chỉ cần biết
     * có/không, dùng để chặn PM giao task cho người ngoài phân bổ chính thức.
     */
    @Query("SELECT COUNT(a) > 0 FROM Allocation a WHERE a.project.projectId = :projectId "
            + "AND a.staff.staffId = :staffId AND a.deleted = false "
            + "AND a.allocationRequestId IS NOT NULL "
            + "AND UPPER(a.status) IN ('CONFIRMED','ACTIVE')")
    boolean existsTaskAssignableByProjectAndStaff(@Param("projectId") Long projectId,
                                                  @Param("staffId") Integer staffId);

    /**
     * Trả lại công suất khi task hoàn thành: đóng các allocation gắn với task này
     * (CONFIRMED/ACTIVE -> COMPLETED) để chúng không còn được cộng vào
     * đỉnh tải theo ngày nữa.
     *
     * Dùng native query vì entity Allocation KHÔNG map cột task_id (chỉ có FK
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
    @Query("SELECT a FROM Allocation a WHERE a.staff.staffId = :staffId "
            + "AND a.deleted = false "
            + "AND a.allocationRequestId IS NOT NULL "
            + "AND UPPER(a.status) IN ('CONFIRMED', 'ACTIVE') "
            + "AND a.startDate <= :to AND a.endDate >= :from")
    List<Allocation> findReservationsByStaffInRange(@Param("staffId") Integer staffId,
                                                    @Param("from") java.time.LocalDate from,
                                                    @Param("to") java.time.LocalDate to);

    @Modifying(flushAutomatically = true)
    @Query(value = "UPDATE allocation SET status = N'COMPLETED', updated_at = SYSDATETIME() "
            + "WHERE task_id = :taskId AND is_deleted = 0 "
            + "AND UPPER(status) IN ('CONFIRMED','ACTIVE')", nativeQuery = true)
    int releaseAllocationsByTask(@Param("taskId") Long taskId);

    /**
     * Đếm số phân bổ đang hiệu lực gắn vào một task nhưng thuộc về NGƯỜI KHÁC.
     *
     * <p>Nền tảng của quy tắc "một task chỉ của một người": cột
     * {@code task.assigned_staff_id} đã là một-một, nhưng luồng yêu cầu nguồn lực
     * lại có thể sinh nhiều dòng allocation cùng trỏ vào một task nếu không kiểm.
     * Khi đó khối lượng của task bị hai người cùng gánh và không còn cách nào chia
     * giờ kế hoạch cho từng người, tức là %effort mất nghĩa.
     *
     * <p>Native query vì entity Allocation không map cột {@code task_id}.
     *
     * @param staffId người đang xét — không tính các dòng của chính người này
     */
    @Query(value = "SELECT COUNT(*) FROM allocation WHERE task_id = :taskId AND is_deleted = 0 "
            + "AND UPPER(status) IN ('CONFIRMED','ACTIVE') AND staff_id <> :staffId", nativeQuery = true)
    long countOtherActiveAllocationsOnTask(@Param("taskId") Long taskId,
                                           @Param("staffId") Integer staffId);
}
