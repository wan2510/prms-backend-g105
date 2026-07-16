package com.g105.prms_backend.model.dto.conflict;



import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PendingReportDto {
    private Long id;
    private String team;
    private String type;
    private String submitted;
}