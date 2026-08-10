package com.g105.prms_backend.repository;

import java.time.LocalDate;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.Task;

/**
 * Truy vấn task (công việc) do PM tạo trong dự án và giao cho nhân sự đã được
 * phân bổ chính thức. Task xoá là xoá mềm nên mọi query đều lọc deleted = false.
 * Riêng workflow nộp/duyệt task nằm ở TaskWorkflowRepository.
 */
public interface TaskRepository extends JpaRepository<Task, Long> {

    List<Task> findByProject_ProjectIdAndDeletedFalseOrderByCreatedAtDesc(Long projectId);

    List<Task> findByProject_OwnerPm_StaffIdAndDeletedFalseOrderByCreatedAtDesc(Integer pmStaffId);

    /** SCR-28 — Director xem read-only toàn bộ task (chưa xoá mềm). */
    List<Task> findByDeletedFalseOrderByCreatedAtDesc();

    /** SCR-53 — bảng "Synced data": task đã liên kết work item Azure. */
    List<Task> findByAzureWorkItemIdNotNullAndDeletedFalseOrderByUpdatedAtDesc();

    /**
     * Các task đang chiếm nguồn lực của một nhân sự và giao nhau với khoảng
     * [from, to] — đầu vào để tính mức tải theo ngày.
     *
     * <p>Chỉ lấy task có đủ giờ kế hoạch và khoảng ngày, vì thiếu một trong ba thứ
     * đó thì không tính ra được effort. Danh sách trạng thái còn hiệu lực do
     * EffortCalculationService.ACTIVE_TASK_STATUSES quyết định và truyền vào — quy tắc
     * nghiệp vụ thuộc về service, repository chỉ nhận tham số và truy vấn.
     *
     * <p>Điều kiện giao nhau viết theo dạng startDate &lt;= to AND dueDate &gt;= from
     * để tận dụng được chỉ mục, thay vì gọi hàm ngày trên từng dòng.
     */
    @Query("SELECT t FROM Task t WHERE t.assignedStaff.staffId = :staffId "
            + "AND t.deleted = false "
            + "AND t.plannedHours IS NOT NULL "
            + "AND t.startDate IS NOT NULL AND t.dueDate IS NOT NULL "
            + "AND UPPER(t.status) IN :activeStatuses "
            + "AND t.startDate <= :to AND t.dueDate >= :from")
    List<Task> findPlannedWorkByStaff(@Param("staffId") Integer staffId,
                                      @Param("from") LocalDate from,
                                      @Param("to") LocalDate to,
                                      @Param("activeStatuses") java.util.Collection<String> activeStatuses);

    /**
     * Cùng điều kiện như trên nhưng cho NHIỀU nhân sự trong một truy vấn — dùng khi
     * dựng danh sách (kho nguồn lực, bảng điều khiển) để tránh mỗi người một lần
     * đi lại CSDL.
     */
    @Query("SELECT t FROM Task t WHERE t.assignedStaff.staffId IN :staffIds "
            + "AND t.deleted = false "
            + "AND t.plannedHours IS NOT NULL "
            + "AND t.startDate IS NOT NULL AND t.dueDate IS NOT NULL "
            + "AND UPPER(t.status) IN :activeStatuses "
            + "AND t.startDate <= :to AND t.dueDate >= :from")
    List<Task> findPlannedWorkByStaffIds(@Param("staffIds") java.util.Collection<Integer> staffIds,
                                         @Param("from") LocalDate from,
                                         @Param("to") LocalDate to,
                                         @Param("activeStatuses") java.util.Collection<String> activeStatuses);
}
