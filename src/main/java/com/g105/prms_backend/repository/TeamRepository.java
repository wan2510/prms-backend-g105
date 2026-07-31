package com.g105.prms_backend.repository;
import java.util.List;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Team;

/**
 * Truy vấn team — đơn vị tổ chức gắn nhân sự với một Team Lead. Quan hệ
 * team.teamLead là gốc cho toàn bộ quyền xem "của team tôi" ở các repository khác
 * (đơn nghỉ phép, timesheet, conflict case, yêu cầu cập nhật kỹ năng).
 */
public interface TeamRepository extends JpaRepository<Team, Integer> {
    List<Team> findByDeletedFalseOrderByTeamName();
}
