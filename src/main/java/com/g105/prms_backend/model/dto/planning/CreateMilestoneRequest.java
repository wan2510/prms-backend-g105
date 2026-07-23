package com.g105.prms_backend.model.dto.planning;

import java.time.LocalDate;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** SCR-29 / UC-21 — tạo milestone. */
@Data
public class CreateMilestoneRequest {

    @NotNull(message = "projectId là bắt buộc")
    private Long projectId;

    @NotBlank(message = "Tên milestone là bắt buộc")
    @Size(max = 150)
    private String name;

    @NotNull(message = "Start date là bắt buộc")
    private LocalDate startDate;

    @NotNull(message = "End date là bắt buộc")
    private LocalDate endDate;

    @Size(max = 500)
    private String description;
}
