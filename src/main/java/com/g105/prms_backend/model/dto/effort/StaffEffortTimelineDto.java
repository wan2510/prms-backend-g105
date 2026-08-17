package com.g105.prms_backend.model.dto.effort;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import lombok.Builder;
import lombok.Data;

/**
 * Bức tranh tải của MỘT nhân sự trong một khoảng thời gian, dùng cho màn xử lý
 * xung đột, kho nguồn lực và bảng chọn ứng viên của Department Lead.
 *
 * <p>Hai chuỗi số được giữ TÁCH BẠCH và không bao giờ trộn vào nhau, vì chúng trả
 * lời hai câu hỏi khác nhau. {@code reservedSegments} trả lời "còn nhận thêm dự án
 * được không" — đó là phần năng lực Project Manager đã giữ chỗ và được duyệt.
 * {@code plannedSegments} trả lời "người này thực sự đang bận bao nhiêu" — tính từ
 * giờ kế hoạch của các task đang hiệu lực. Một người có thể được giữ chỗ 80% nhưng
 * task mới dùng 20%; gộp hai con số này lại sẽ khiến báo cáo mức sử dụng nguồn lực
 * sai lệch.
 */
@Data
@Builder
public class StaffEffortTimelineDto {

    private Integer staffId;
    private String fullName;

    /** Khoảng thời gian mà hai chuỗi bên dưới được tính. */
    private LocalDate fromDate;
    private LocalDate toDate;

    /** Năng lực đã giữ chỗ, tính từ các phân bổ sinh ra từ yêu cầu đã được duyệt. */
    private List<EffortSegmentDto> reservedSegments;

    /** Khối lượng công việc đã lập kế hoạch, tính từ giờ kế hoạch của các task. */
    private List<EffortSegmentDto> plannedSegments;

    /** Mức giữ chỗ cao nhất trong khoảng; vượt 100% là Reservation Conflict. */
    private BigDecimal peakReservedPercent;

    /** Mức tải kế hoạch cao nhất trong khoảng, dùng cho chỉ số Utilization. */
    private BigDecimal peakPlannedPercent;

    /** Các đoạn có mức giữ chỗ vượt 100% — dữ liệu cho Reservation Conflict. */
    private List<EffortSegmentDto> reservationConflicts;

    /**
     * Các đoạn mà khối lượng task của một dự án vượt quá mức đã giữ chỗ cho chính
     * dự án đó — dấu hiệu PM giao việc quá phần nguồn lực được duyệt.
     */
    private List<ProjectOverloadDto> workloadConflicts;

    /**
     * Một đoạn quá tải ở phạm vi một dự án: task của dự án này đang tiêu thụ
     * {@code plannedPercent} trong khi chỉ được giữ chỗ {@code reservedPercent}.
     */
    @Data
    @Builder
    public static class ProjectOverloadDto {
        private Long projectId;
        private String projectName;
        private LocalDate fromDate;
        private LocalDate toDate;
        private BigDecimal plannedPercent;
        private BigDecimal reservedPercent;
    }
}
