package com.g105.prms_backend.model.dto.admin;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/** SCR-07 Edit Account Dialog — hiện chỉ cho đổi Role (các thao tác khác là endpoint riêng). */
@Data
public class UpdateAccountRequest {
    /** role.code: ADMIN | DIRECTOR | HR | RESOURCE_MANAGER | PROJECT_MANAGER | TEAM_LEAD | STAFF. */
    @NotBlank
    private String roleCode;
}
