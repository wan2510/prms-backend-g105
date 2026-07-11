package com.g105.prms_backend.service;

import java.time.OffsetDateTime;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.profile.ChangePasswordRequest;
import com.g105.prms_backend.model.dto.profile.ProfileDto;
import com.g105.prms_backend.model.dto.profile.UpdateProfileRequest;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

/**
 * Profile cá nhân — áp dụng chung cho mọi role đã đăng nhập, không phân biệt
 * @PreAuthorize theo role.
 */
@Service
@RequiredArgsConstructor
public class ProfileService {

    private final UserAccountRepository userRepo;
    private final PasswordEncoder passwordEncoder;

    // Đồng bộ đúng convention role mapping đang dùng ở AuthService/CustomUserDetailsService/StaffManagementService
    private String dbToFeRole(String db) {
        return switch (db) {
            case "Admin" ->
                "ADMIN";
            case "HR" ->
                "HR";
            case "Director" ->
                "DIRECTOR";
            case "ResourceManager" ->
                "RESOURCE_MANAGER";
            case "ProjectManager" ->
                "PROJECT_MANAGER";
            case "TeamLead" ->
                "TEAM_LEAD";
            case "StaffMember" ->
                "STAFF";
            default ->
                db.toUpperCase();
        };
    }

    private UserAccount currentAccount() {
        String username = SecurityContextHolder.getContext().getAuthentication().getName();
        return userRepo.findByUsernameAndDeletedFalse(username)
                .orElseThrow(() -> new AppException("User not found", HttpStatus.UNAUTHORIZED));
    }

    private ProfileDto toDto(UserAccount account) {
        var staff = account.getStaff();
        return ProfileDto.builder()
                .staffId(staff.getStaffId())
                .fullName(staff.getFullName())
                .email(account.getEmail())
                .username(account.getUsername())
                .team(staff.getTeam() != null ? staff.getTeam().getTeamName() : null)
                .contractType(staff.getContractType())
                .joinDate(staff.getActiveFrom())
                .systemRole(dbToFeRole(account.getRole()))
                .status("Active".equals(staff.getStatus()) ? "active" : "inactive")
                .build();
    }

    public ProfileDto getMyProfile() {
        return toDto(currentAccount());
    }

    @Transactional
    public ProfileDto updateMyProfile(UpdateProfileRequest req) {
        var account = currentAccount();
        if (!account.getEmail().equalsIgnoreCase(req.getEmail())
                && userRepo.findByEmailAndDeletedFalse(req.getEmail()).isPresent()) {
            throw new AppException("Email đã được sử dụng bởi tài khoản khác.", HttpStatus.CONFLICT);
        }
        account.setEmail(req.getEmail());
        account.setUpdatedAt(OffsetDateTime.now());
        userRepo.save(account);
        return toDto(account);
    }

    @Transactional
    public void changePassword(ChangePasswordRequest req) {
        var account = currentAccount();
        if (!passwordEncoder.matches(req.getCurrentPassword(), account.getPasswordHash())) {
            throw new AppException("Mật khẩu hiện tại không đúng.", HttpStatus.BAD_REQUEST);
        }
        account.setPasswordHash(passwordEncoder.encode(req.getNewPassword()));
        account.setUpdatedAt(OffsetDateTime.now());
        userRepo.save(account);
    }
}
