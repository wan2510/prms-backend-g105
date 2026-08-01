package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.admin.AccountDto;
import com.g105.prms_backend.model.dto.admin.UpdateAccountRequest;
import com.g105.prms_backend.model.entity.Role;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.RoleRepository;
import com.g105.prms_backend.repository.UserAccountRepository;
import com.g105.prms_backend.util.HrStatus;
import com.g105.prms_backend.util.PasswordGenerator;

import lombok.RequiredArgsConstructor;

/**
 * SCR-06/07 (UC-46, FT-61/62) — Admin quản lý tài khoản: danh sách, đổi role,
 * khoá, reset mật khẩu, kích hoạt/vô hiệu hoá.
 *
 * Business Rules (FDS):
 * - Admin không được tự khoá / tự vô hiệu hoá tài khoản của chính mình.
 * - Không được gỡ Admin ACTIVE cuối cùng (đổi role khỏi ADMIN, khoá, hay
 *   vô hiệu hoá đều bị chặn nếu target là Admin active duy nhất).
 * - Vô hiệu hoá → huỷ (Cancelled) các assignment tương lai của staff liên kết
 *   (cascade close, cùng pattern với StaffManagementService.toggleStatus).
 *   Lưu ý: Task không có trạng thái CANCELLED trong enum 
 *   nên KHÔNG cascade sang task — xem ghi chú báo cáo.
 *
 * Unlock giữ nguyên ở AuthService.unlockAccount (JOB-01 auto-unlock cũng ở đó).
 */
@Service
@RequiredArgsConstructor
public class AccountAdminService {

    private final UserAccountRepository userRepo;
    private final RoleRepository roleRepo;
    private final AssignmentRepository assignmentRepo;
    private final PasswordEncoder passwordEncoder;
    private final CurrentUserService currentUser;
    private final AuditService audit;

    // ── SCR-06: danh sách ───────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<AccountDto> list() {
        return userRepo.findAllWithRoleAndStaff().stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    // ── SCR-07: đổi role ────────────────────────────────────────────────

    @Transactional
    public AccountDto updateRole(Integer id, UpdateAccountRequest req) {
        UserAccount target = requireAccount(id);
        Role newRole = roleRepo.findByCode(req.getRoleCode())
                .orElseThrow(() -> new AppException("Role không hợp lệ", HttpStatus.BAD_REQUEST));

        boolean losingAdmin = "ADMIN".equals(target.getRole().getCode())
                && !"ADMIN".equals(newRole.getCode());
        if (losingAdmin) requireNotLastActiveAdmin(target);

        String oldRole = target.getRole().getCode();
        target.setRole(newRole);
        target.setUpdatedAt(OffsetDateTime.now());
        userRepo.save(target);

        audit.log(currentUser.getAccount(), "UserAccount", target.getUserId(), "UPDATE",
                "{\"role\":\"" + oldRole + "\"}", "{\"role\":\"" + newRole.getCode() + "\"}");
        return toDto(target);
    }

    // ── SCR-06/07: khoá tài khoản (unlock ở AuthService) ────────────────

    @Transactional
    public AccountDto lock(Integer id) {
        UserAccount target = requireAccount(id);
        requireNotSelf(target, "Không thể tự khoá tài khoản của chính mình");
        if (HrStatus.is(target.getStatus(), HrStatus.ACCOUNT_LOCKED)) {
            throw new AppException("Tài khoản này đã bị khoá", HttpStatus.BAD_REQUEST);
        }
        if ("ADMIN".equals(target.getRole().getCode())) requireNotLastActiveAdmin(target);

        String oldStatus = target.getStatus();
        target.setStatus(HrStatus.ACCOUNT_LOCKED);
        target.setUpdatedAt(OffsetDateTime.now());
        userRepo.save(target);

        audit.log(currentUser.getAccount(), "UserAccount", target.getUserId(), "UPDATE",
                "{\"status\":\"" + oldStatus + "\"}", "{\"status\":\"LOCKED\"}");
        return toDto(target);
    }

    // ── SCR-07: reset mật khẩu ──────────────────────────────────────────

    /**
     * FDS mô tả "gửi reset link qua email" nhưng hệ thống chưa có hạ tầng
     * email — dùng cùng cơ chế với luồng tạo staff (UC-13): sinh mật khẩu
     * tạm và trả về MỘT LẦN cho Admin chuyển tay. Hash lưu DB, plaintext
     * không được lưu lại ở đâu khác.
     */
    @Transactional
    public String resetPassword(Integer id) {
        UserAccount target = requireAccount(id);
        String temporaryPassword = PasswordGenerator.generate();
        target.setPasswordHash(passwordEncoder.encode(temporaryPassword));
        target.setFailedLoginCount(0);
        target.setUpdatedAt(OffsetDateTime.now());
        userRepo.save(target);

        audit.log(currentUser.getAccount(), "UserAccount", target.getUserId(), "UPDATE",
                null, "{\"action\":\"RESET_PASSWORD\"}");
        return temporaryPassword;
    }

    // ── SCR-07: kích hoạt / vô hiệu hoá ─────────────────────────────────

    @Transactional
    public AccountDto toggleActive(Integer id) {
        UserAccount target = requireAccount(id);
        requireNotSelf(target, "Không thể tự vô hiệu hoá tài khoản của chính mình");

        boolean activating = !HrStatus.is(target.getStatus(), HrStatus.ACCOUNT_ACTIVE);
        if (!activating && "ADMIN".equals(target.getRole().getCode())) {
            requireNotLastActiveAdmin(target);
        }

        String oldStatus = target.getStatus();
        target.setStatus(activating ? HrStatus.ACCOUNT_ACTIVE : HrStatus.ACCOUNT_DISABLED);
        target.setFailedLoginCount(0);
        target.setUpdatedAt(OffsetDateTime.now());
        userRepo.save(target);

        // FDS SCR-07: deactivate → cascade huỷ assignment tương lai của staff liên kết
        if (!activating && target.getStaff() != null) {
            var futureAssignments = assignmentRepo.findFutureActiveByStaff(target.getStaff().getStaffId());
            futureAssignments.forEach(a -> {
                a.setStatus("Cancelled");
                a.setUpdatedAt(OffsetDateTime.now());
            });
            assignmentRepo.saveAll(futureAssignments);
        }

        audit.log(currentUser.getAccount(), "UserAccount", target.getUserId(), "UPDATE",
                "{\"status\":\"" + oldStatus + "\"}",
                "{\"status\":\"" + target.getStatus() + "\"}");
        return toDto(target);
    }

    // ── helpers ─────────────────────────────────────────────────────────

    private UserAccount requireAccount(Integer id) {
        return userRepo.findById(id)
                .filter(u -> !u.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy tài khoản", HttpStatus.NOT_FOUND));
    }

    private void requireNotSelf(UserAccount target, String message) {
        if (target.getUserId().equals(currentUser.getAccount().getUserId())) {
            throw new AppException(message, HttpStatus.BAD_REQUEST);
        }
    }

    /** BR: không được gỡ Admin ACTIVE cuối cùng khỏi hệ thống. */
    private void requireNotLastActiveAdmin(UserAccount target) {
        long activeAdmins = userRepo.countByRole_CodeAndStatusAndDeletedFalse(
                "ADMIN", HrStatus.ACCOUNT_ACTIVE);
        boolean targetIsActiveAdmin = "ADMIN".equals(target.getRole().getCode())
                && HrStatus.is(target.getStatus(), HrStatus.ACCOUNT_ACTIVE);
        if (targetIsActiveAdmin && activeAdmins <= 1) {
            throw new AppException("Không thể gỡ Admin đang hoạt động cuối cùng của hệ thống",
                    HttpStatus.BAD_REQUEST);
        }
    }

    private AccountDto toDto(UserAccount u) {
        return AccountDto.builder()
                .userId(u.getUserId())
                .username(u.getUsername())
                .email(u.getEmail())
                .fullName(u.getStaff() != null ? u.getStaff().getFullName() : null)
                .roleCode(u.getRole().getCode())
                .roleName(u.getRole().getName())
                .status(u.getStatus())
                .locked(HrStatus.is(u.getStatus(), HrStatus.ACCOUNT_LOCKED))
                .lastLoginAt(u.getLastLoginAt())
                .createdAt(u.getCreatedAt())
                .build();
    }
}
