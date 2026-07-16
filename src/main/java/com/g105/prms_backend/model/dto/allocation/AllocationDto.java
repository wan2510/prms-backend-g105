package com.g105.prms_backend.model.dto.allocation;



import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AllocationDto {
    private Long assignmentId;
    private Integer staffId;
    private String staffName;
    private Long projectId;
    private String projectName;
    private String role;
    private String startDate;
    private String endDate;
    private int allocationPercent;
    private String status; // "ACTIVE", "UPCOMING", "ENDED"
}