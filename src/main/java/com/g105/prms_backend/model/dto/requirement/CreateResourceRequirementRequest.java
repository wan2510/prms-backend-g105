package com.g105.prms_backend.model.dto.requirement;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * UC-49 request fields (SCR-25 "Create Hiring Request"). Field shape kept
 * identical to the existing FE contract; validation added per the UCS:
 * BR-01 (positive headcount, >=1 required skillset), AF-01 (justification
 * required), AF-02 (confirmDuplicate acknowledges a duplicate PENDING request).
 */
@Data
public class CreateResourceRequirementRequest {

    @Size(max = 200)
    private String title;

    private Long projectId;

    @NotNull(message = "Vị trí công việc là bắt buộc")
    private Integer jobPositionId;

    /** Optional desired level — hiring_request.job_level_id (nullable FK). */
    private Integer jobLevelId;

    private LocalDate neededBy;

    /** UC-49 BR-01: positive integer. */
    @Min(value = 1, message = "Số lượng phải là số nguyên dương")
    private int headcount;

    /** UC-49 AF-01: justification is required to submit a hiring request. */
    @NotBlank(message = "Justification is required to submit a hiring request.")
    @Size(max = 1000)
    private String justification;

    private String priority; // HIGH, MEDIUM, LOW

    /** UC-49 BR-01: at least one required Skillset (matched by name). */
    @NotEmpty(message = "Chọn ít nhất một kỹ năng yêu cầu")
    private List<SkillRequestDto> skills;

    /**
     * UC-49 AF-02 — a duplicate PENDING request for the same position returns
     * 409 with a warning; resubmitting with confirmDuplicate=true proceeds.
     */
    private boolean confirmDuplicate;

    @Data
    public static class SkillRequestDto {
        @NotBlank(message = "Tên kỹ năng là bắt buộc")
        private String skillName;
        private String level;
        private int quantity;
    }
}
