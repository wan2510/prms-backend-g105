package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.profile.ChangePasswordRequest;
import com.g105.prms_backend.model.dto.profile.ProfileDto;
import com.g105.prms_backend.model.dto.profile.UpdateProfileRequest;
import com.g105.prms_backend.model.entity.Skillset;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.UserAccountRepository;
import com.g105.prms_backend.util.HrStatus;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class ProfileService {

    private final UserAccountRepository userRepo;
    private final AssignmentRepository assignmentRepo;
    private final PasswordEncoder passwordEncoder;
    private final CurrentUserService currentUser;

    private ProfileDto toDto(UserAccount account) {
        StaffMember staff = account.getStaff();

        // admin/system account with no linked StaffMember record
        if (staff == null) {
            return ProfileDto.builder()
                    .email(account.getEmail())
                    .username(account.getUsername())
                    .systemRole(account.getRole().getCode())
                    .status(HrStatus.is(account.getStatus(), HrStatus.ACCOUNT_ACTIVE)
                            ? "active" : "inactive")
                    .build();
        }

        List<ProfileDto.AssignmentSummary> assignments =
                assignmentRepo.findActiveByStaff(staff.getStaffId()).stream()
                        .map(a -> ProfileDto.AssignmentSummary.builder()
                                .assignmentId(a.getAssignmentId())
                                .projectName(a.getProject() != null
                                        ? a.getProject().getProjectName() : null)
                                .allocationPercent(a.getAllocationPercent() != null
                                        ? a.getAllocationPercent().intValue() : null)
                                .startDate(a.getStartDate())
                                .endDate(a.getEndDate())
                                .status(a.getStatus())
                                .build())
                        .collect(Collectors.toList());

        return ProfileDto.builder()
                .staffId(staff.getStaffId())
                .employeeCode(staff.getEmployeeCode())
                .fullName(staff.getFullName())
                .email(account.getEmail())
                .username(account.getUsername())
                .phone(staff.getPhone())
                .team(staff.getTeam() != null ? staff.getTeam().getTeamName() : null)
                .contractType(staff.getContractType())
                .joinDate(staff.getActiveFrom())
                .systemRole(account.getRole().getCode())
                .status(HrStatus.is(staff.getStatus(), HrStatus.STAFF_ACTIVE)
                        ? "active" : "inactive")
                .jobPositionName(staff.getJobPosition() != null
                        ? staff.getJobPosition().getName() : null)
                .jobLevelName(staff.getJobLevel() != null
                        ? staff.getJobLevel().getName() : null)
                .skillNames(staff.getSkills().stream()
                        .map(Skillset::getName)
                        .collect(Collectors.toList()))
                .currentAssignments(assignments)
                .build();
    }

    public ProfileDto getMyProfile() {
        return toDto(currentUser.getAccount());
    }

    @Transactional
    public ProfileDto updateMyProfile(UpdateProfileRequest req) {
        var account = currentUser.getAccount();
        if (!account.getEmail().equalsIgnoreCase(req.getEmail())
                && userRepo.findByEmailAndDeletedFalse(req.getEmail()).isPresent()) {
            throw new AppException("Email đã được sử dụng bởi tài khoản khác.", HttpStatus.CONFLICT);
        }
        account.setEmail(req.getEmail().trim());
        account.setUpdatedAt(OffsetDateTime.now());
        userRepo.save(account);
        return toDto(account);
    }

    @Transactional
    public void changePassword(ChangePasswordRequest req) {
        var account = currentUser.getAccount();
        if (!passwordEncoder.matches(req.getCurrentPassword(), account.getPasswordHash())) {
            throw new AppException("Mật khẩu hiện tại không đúng.", HttpStatus.BAD_REQUEST);
        }
        // Đổi sang chính mật khẩu cũ là thao tác vô nghĩa — chặn để người dùng không
        // tưởng nhầm là đã đổi thành công.
        if (passwordEncoder.matches(req.getNewPassword(), account.getPasswordHash())) {
            throw new AppException("Mật khẩu mới phải khác mật khẩu hiện tại.",
                    HttpStatus.BAD_REQUEST);
        }
        account.setPasswordHash(passwordEncoder.encode(req.getNewPassword()));
        account.setUpdatedAt(OffsetDateTime.now());
        userRepo.save(account);
    }
}
