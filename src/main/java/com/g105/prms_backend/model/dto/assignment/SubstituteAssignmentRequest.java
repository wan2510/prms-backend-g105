package com.g105.prms_backend.model.dto.assignment;



import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SubstituteAssignmentRequest {
    @NotNull(message = "Mã nhân sự mới không được để trống")
    private Integer newStaffId;
    private String reason;
}