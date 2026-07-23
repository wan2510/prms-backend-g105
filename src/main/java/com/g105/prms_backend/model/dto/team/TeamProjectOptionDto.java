package com.g105.prms_backend.model.dto.team;

import lombok.AllArgsConstructor;
import lombok.Data;

/** Dự án TL có thể gán thành viên vào. */
@Data
@AllArgsConstructor
public class TeamProjectOptionDto {
    private Long projectId;
    private String projectName;
    private boolean azureLinked;
}
