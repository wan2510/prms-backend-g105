package com.g105.prms_backend.model.dto.hr;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CreateStaffRequest {
    @NotBlank String fullName;
    @NotBlank @Email String email;
    @NotBlank String username;
    @NotBlank String systemRole;      // ADMIN | HR | DIRECTOR | RESOURCE_MANAGER | PROJECT_MANAGER | TEAM_LEAD | STAFF
    String contractType;              // FullTime | PartTime | Contractor | Intern | Freelance (mặc định FullTime nếu bỏ trống)
    UUID teamId;                      // optional
    @NotNull LocalDate startDate;
    LocalDate endDate;
}