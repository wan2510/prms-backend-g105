package com.g105.prms_backend.model.dto.allocation;

import java.util.UUID;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class CreateAllocationRequest {
    @NotNull(message = "Nhân viên không được để trống")
    private UUID staffId;
    
    @NotNull(message = "Dự án không được để trống")
    private UUID projectId;
    
    @NotBlank(message = "Ngày bắt đầu không được để trống")
    private String startDate;
    
    @NotBlank(message = "Ngày kết thúc không được để trống")
    private String endDate;
    
    @Min(value = 1, message = "Allocation tối thiểu là 1%")
    @Max(value = 200, message = "Allocation tối đa là 200%")
    private int allocationPercent;
    
    private String role;
}