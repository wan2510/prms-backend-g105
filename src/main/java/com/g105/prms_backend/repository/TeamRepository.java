package com.g105.prms_backend.repository;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Department;

/**
 * Truy vấn team — đơn vị tổ chức gắn nhân sự với một Department Lead. Quan hệ
 * team.teamLead là gốc cho toàn bộ quyền xem "của team tôi" ở các repository khác
 * (đơn nghỉ phép, timesheet, conflict case, yêu cầu cập nhật kỹ năng).
 */
public interface TeamRepository extends JpaRepository<Department, Integer> {
    List<Department> findByDeletedFalseOrderByTeamName();

    /**
     * Các phòng ban phụ trách một vị trí công việc — dùng để TỰ ĐỊNH TUYẾN yêu cầu
     * nguồn lực: PM chọn Vị trí, hệ thống lấy phòng ban khớp rồi đưa yêu cầu về
     * {@code teamLead} của phòng ban đó. Bỏ team đã xoá mềm.
     */
    List<Department> findByJobPosition_JobPositionIdAndDeletedFalse(Integer jobPositionId);

    /**
     * TL đang đăng nhập có phụ trách phòng ban nào ứng với vị trí này không — dùng
     * để kiểm quyền khi TL thao tác trên một yêu cầu được định tuyến theo vị trí
     * (thay cho cơ chế PM chỉ định TL cũ).
     */
    boolean existsByTeamLead_StaffIdAndJobPosition_JobPositionIdAndDeletedFalse(
            Integer teamLeadStaffId, Integer jobPositionId);
}
