package com.g105.prms_backend.model.dto.planning;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** SCR-29 / UC-22 — tạo scope item. */
@Data
public class CreateScopeItemRequest {

    @NotNull(message = "projectId là bắt buộc")
    private Long projectId;

    @NotBlank(message = "Mô tả scope là bắt buộc")
    @Size(max = 500)
    private String description;

    /** BR-01: bắt buộc chọn In-Scope (true) hay Out-of-Scope (false). */
    @NotNull(message = "Phải chọn In-Scope hoặc Out-of-Scope")
    private Boolean inScope;

    @Size(max = 500)
    private String notes;
}
