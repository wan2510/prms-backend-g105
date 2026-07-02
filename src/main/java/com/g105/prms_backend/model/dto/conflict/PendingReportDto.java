package com.g105.prms_backend.model.dto.conflict;

import java.util.UUID;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PendingReportDto {
    private UUID id;
    private String team;
    private String type;
    private String submitted;
}