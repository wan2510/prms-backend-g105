package com.g105.prms_backend.model.dto.hr;

import java.time.LocalDate;
import java.util.List;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class CreateStaffRequest {
    @NotBlank String fullName;
    @NotBlank @Email String email;
    @NotBlank String username;
    @NotBlank String systemRole;
    String contractType;
    Integer teamId;
    @NotNull LocalDate startDate;
    LocalDate endDate;

    Integer jobPositionId;
    Integer jobLevelId;
    String department;
    List<Integer> skillIds;
}