package com.g105.prms_backend.model.dto.skill;

import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** SCR-13/14/15 row shape: staff, skill, current → requested level, result, status. */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class SkillRequestDto {

    private Long id;
    private Integer staffId;
    private String staffName;
    private String teamName;

    private Integer skillsetId;
    private String skillName;

    private String currentLevelName;
    private Integer requestedLevelId;
    private String requestedLevelName;

    private String justification;
    private String evidence;
    private String status;

    // Teamlead evaluation (UC-17)
    private String assessedLevelName;
    private String tlComment;
    private String recommendation;
    private String assessedByName;
    private OffsetDateTime assessedAt;

    // HR decision (UC-16)
    private String hrComment;
    private String decidedByName;
    private OffsetDateTime decidedAt;

    private OffsetDateTime createdAt;
}
