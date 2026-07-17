package com.g105.prms_backend.model.dto.skill;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * UC-16 request fields: Decision (Approve and apply | Reject), new
 * skillset/level reference when approving, optional HR comment.
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class HrSkillDecisionRequest {

    @NotBlank(message = "Quyết định là bắt buộc")
    @Pattern(regexp = "APPROVE|REJECT", message = "Quyết định phải là APPROVE hoặc REJECT")
    private String decision;

    /**
     * JobLevel to apply when approving a level change. Defaults to the TL-assessed
     * level, then to the requested level, when omitted.
     */
    private Integer newLevelId;

    @Size(max = 300, message = "Nhận xét tối đa 300 ký tự")
    private String hrComment;
}
