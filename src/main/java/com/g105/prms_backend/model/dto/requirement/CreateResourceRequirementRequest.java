package com.g105.prms_backend.model.dto.requirement;

import java.time.LocalDate;
import java.util.List;

import lombok.Data;

@Data
public class CreateResourceRequirementRequest {
    private String title;
    private Long projectId;         
    private Integer jobPositionId;    
    private LocalDate neededBy;
    private int headcount;
    private String justification;
    private String priority; // HIGH, MEDIUM, LOW
    private List<SkillRequestDto> skills;

    @Data
    public static class SkillRequestDto {
        private String skillName;
        private String level;
        private int quantity;
    }
}