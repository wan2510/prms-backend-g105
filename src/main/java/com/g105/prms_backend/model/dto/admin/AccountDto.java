package com.g105.prms_backend.model.dto.admin;

import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * SCR-06 Account List row — Username, Email, Role, Status, Lock State,
 * Last Login (FDS). fullName lấy từ staff profile liên kết (nếu có).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AccountDto {
    private Integer userId;
    private String username;
    private String email;
    private String fullName;
    private String roleCode;
    private String roleName;
    /** ACTIVE | LOCKED | DISABLED | PENDING_ACTIVATION (user_account.status). */
    private String status;
    /** Lock State cột riêng theo FDS (status == LOCKED). */
    private boolean locked;
    private OffsetDateTime lastLoginAt;
    private OffsetDateTime createdAt;
}
