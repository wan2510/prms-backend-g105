package com.g105.prms_backend.model.dto.allocationrequest;

import java.math.BigDecimal;
import java.util.List;

import lombok.Builder;
import lombok.Data;

/**
 * A.6 / B.39 — Khi RM duyệt một yêu cầu, cần thấy ngay "phòng ban nào phụ trách
 * Vị trí này và ở đó còn ai rảnh", để quyết định duyệt/từ chối có căn cứ thay vì
 * duyệt mù. DTO này trả về các phòng ban khớp Vị trí của yêu cầu, kèm danh sách
 * nhân sự (role STAFF) của mỗi phòng ban và mức tải hiện tại của họ TRONG ĐÚNG
 * khoảng thời gian yêu cầu.
 *
 * <p>Các con số tải lấy từ {@code EffortCalculationService.checkCapacity} — đỉnh
 * tải theo ngày, cùng nguồn với màn chọn ứng viên của TL, nên nhất quán.
 */
@Data
@Builder
public class MatchingTeamDto {

    private Integer jobPositionId;
    private String jobPositionName;
    private Integer jobLevelId;
    private String jobLevelName;

    /** Các phòng ban phụ trách Vị trí này (có thể 0, 1 hoặc nhiều). */
    private List<Team> teams;

    @Data
    @Builder
    public static class Team {
        private Integer teamId;
        private String teamName;
        private String teamLeadName;
        private int memberCount;
        /** Số nhân sự còn nhận thêm được yêu cầu này mà chưa vượt trần. */
        private int availableCount;
        private List<Member> members;
    }

    @Data
    @Builder
    public static class Member {
        private Integer staffId;
        private String fullName;
        private String employeeCode;
        private String jobLevelName;
        /** Đỉnh tải theo ngày đang bị chiếm trong khoảng yêu cầu. */
        private BigDecimal usedPercent;
        /** true = nhận thêm yêu cầu này chưa vượt trần công suất. */
        private boolean available;
    }
}
