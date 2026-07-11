package com.g105.prms_backend.model.dto.hr;

import java.time.LocalDate;
import java.util.UUID;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class UpdateStaffRequest {

    @NotBlank
    String fullName;
    @NotBlank
    @Email
    String email;
    @NotBlank
    String systemRole;
    String contractType;
    UUID teamId;
    LocalDate startDate;
    LocalDate endDate;
}
