package com.g105.prms_backend.model.dto.conflict;
import lombok.*; 
import java.math.BigDecimal; 
import java.time.LocalDate; 
import java.util.List; 
import java.util.UUID;
@Data @Builder public class AllocationAnalysisDto {
    BigDecimal totalAllocation; List<AssignmentSummary> assignments;
    @Data @Builder public static class AssignmentSummary {
        UUID assignmentId; String projectName; LocalDate startDate; LocalDate endDate;
        BigDecimal allocationPercent; String status;
    }
}
