package com.g105.prms_backend.model.dto.hr;

import java.time.LocalDate;
import java.util.List;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class StaffMemberDto {

    Integer id;
    String fullName;
    String email;
    String username;
    String team;
    Integer teamId;
    String contractType;
    LocalDate startDate;
    LocalDate endDate;
    String systemRole;
    String status;

    Integer jobPositionId;
    String jobPositionName;
    Integer jobLevelId;
    String jobLevelName;
    String department;
    List<Integer> skillIds;
    List<String> skillNames;
}