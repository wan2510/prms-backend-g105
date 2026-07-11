package com.g105.prms_backend.model.dto.hr;

import java.time.LocalDate;
import java.util.UUID;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class StaffMemberDto {

    UUID id;
    String fullName;
    String email;
    String username;
    String team;          // team name (null nếu chưa gán team)
    UUID teamId;
    String contractType;
    LocalDate startDate;   // active_from
    LocalDate endDate;     // active_to
    String systemRole;     // ADMIN | HR | DIRECTOR | RESOURCE_MANAGER | PROJECT_MANAGER | TEAM_LEAD | STAFF
    String status;         // active | inactive (map từ StaffMember.status)
}
