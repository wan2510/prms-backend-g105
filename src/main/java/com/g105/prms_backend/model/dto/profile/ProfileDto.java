package com.g105.prms_backend.model.dto.profile;

import java.time.LocalDate;
import java.util.UUID;

import lombok.Builder;
import lombok.Data;

@Data @Builder
public class ProfileDto {
    UUID staffId;
    String fullName;
    String email;
    String username;
    String team;           // view-only
    String contractType;   // view-only
    LocalDate joinDate;    // active_from, view-only
    String systemRole;     // view-only
    String status;         // active | inactive, view-only
}