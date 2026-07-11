package com.g105.prms_backend.service;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;
import java.util.stream.Collectors;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.hr.CreateStaffRequest;
import com.g105.prms_backend.model.dto.hr.StaffMemberDto;
import com.g105.prms_backend.model.dto.hr.UpdateStaffRequest;
import com.g105.prms_backend.model.entity.AuditLog;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Team;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.AuditLogRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.TeamRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StaffManagementService {

    private final StaffMemberRepository staffRepo;
    private final UserAccountRepository userRepo;
    private final TeamRepository teamRepo;
    private final AssignmentRepository assignmentRepo;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogRepository auditLogRepo;

    // BUG-010: previously a single hardcoded constant ("Password@123") shared by every new
    // account — a predictable credential that let anyone log in as any freshly onboarded user.
    // Each account now gets its own random temporary password instead. NOTE: because
    // CreateStaffRequest/StaffMemberDto must not change in this fix (out of scope), the
    // generated password is not returned to the caller or logged anywhere (passwords must
    // never appear in logs). Handing the temporary credential to the new hire remains the
    // existing out-of-band HR process; building an in-app delivery/forced-reset flow would
    // require new DTO/endpoint work and is a separate, follow-up change.
    private static final SecureRandom RANDOM = new SecureRandom();
    private static final String PWD_UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final String PWD_LOWER = "abcdefghijkmnpqrstuvwxyz";
    private static final String PWD_DIGIT = "23456789";
    private static final String PWD_SPECIAL = "!@#$%&*";

    private String generateTemporaryPassword() {
        String all = PWD_UPPER + PWD_LOWER + PWD_DIGIT + PWD_SPECIAL;
        StringBuilder sb = new StringBuilder();
        sb.append(PWD_UPPER.charAt(RANDOM.nextInt(PWD_UPPER.length())));
        sb.append(PWD_LOWER.charAt(RANDOM.nextInt(PWD_LOWER.length())));
        sb.append(PWD_DIGIT.charAt(RANDOM.nextInt(PWD_DIGIT.length())));
        sb.append(PWD_SPECIAL.charAt(RANDOM.nextInt(PWD_SPECIAL.length())));
        for (int i = 0; i < 8; i++) sb.append(all.charAt(RANDOM.nextInt(all.length())));
        // shuffle
        for (int i = sb.length() - 1; i > 0; i--) {
            int j = RANDOM.nextInt(i + 1);
            char tmp = sb.charAt(i);
            sb.setCharAt(i, sb.charAt(j));
            sb.setCharAt(j, tmp);
        }
        return sb.toString();
    }

    private UUID currentActorUserId() {
        var authName = SecurityContextHolder.getContext().getAuthentication() != null
                ? SecurityContextHolder.getContext().getAuthentication().getName() : null;
        if (authName == null) return null;
        return userRepo.findByUsernameAndDeletedFalse(authName).map(UserAccount::getUserId).orElse(null);
    }

    // ── Role mapping: FE (UPPER_SNAKE) <-> DB (PascalCase), đồng bộ với AuthService/CustomUserDetailsService ──
    private String feToDbRole(String fe) {
        return switch (fe) {
            case "ADMIN" ->
                "Admin";
            case "HR" ->
                "HR";
            case "DIRECTOR" ->
                "Director";
            case "RESOURCE_MANAGER" ->
                "ResourceManager";
            case "PROJECT_MANAGER" ->
                "ProjectManager";
            case "TEAM_LEAD" ->
                "TeamLead";
            case "STAFF" ->
                "StaffMember";
            default ->
                throw new AppException("Vai trò không hợp lệ: " + fe, HttpStatus.BAD_REQUEST);
        };
    }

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

    private UserAccount findAccountByStaffId(UUID staffId) {
        return userRepo.findByStaff_StaffIdAndDeletedFalse(staffId).orElse(null);
    }

    private StaffMemberDto toDto(StaffMember s) {
        UserAccount account = findAccountByStaffId(s.getStaffId());
        return StaffMemberDto.builder()
                .id(s.getStaffId())
                .fullName(s.getFullName())
                .email(account != null ? account.getEmail() : null)
                .username(account != null ? account.getUsername() : null)
                .team(s.getTeam() != null ? s.getTeam().getTeamName() : null)
                .teamId(s.getTeam() != null ? s.getTeam().getTeamId() : null)
                .contractType(s.getContractType())
                .startDate(s.getActiveFrom())
                .endDate(s.getActiveTo())
                .systemRole(account != null ? dbToFeRole(account.getRole()) : null)
                .status("Active".equals(s.getStatus()) ? "active" : "inactive")
                .build();
    }

    public List<StaffMemberDto> list() {
        return staffRepo.findAll().stream()
                .filter(s -> !s.isDeleted())
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    @Transactional
    public StaffMemberDto create(CreateStaffRequest req) {
        boolean dup = userRepo.findByUsernameAndDeletedFalse(req.getUsername()).isPresent()
                || userRepo.findByEmailAndDeletedFalse(req.getEmail()).isPresent();
        if (dup) {
            throw new AppException("Username hoặc email đã tồn tại trong hệ thống.", HttpStatus.CONFLICT);
        }

        Team team = null;
        if (req.getTeamId() != null) {
            team = teamRepo.findById(req.getTeamId())
                    .orElseThrow(() -> new AppException("Không tìm thấy team", HttpStatus.NOT_FOUND));
        }

        StaffMember staff = StaffMember.builder()
                .fullName(req.getFullName())
                .contractType(req.getContractType() != null ? req.getContractType() : "FullTime")
                .activeFrom(req.getStartDate())
                .activeTo(req.getEndDate())
                .status("Active")
                .team(team)
                .build();
        staff = staffRepo.save(staff);

        UserAccount account = UserAccount.builder()
                .staff(staff)
                .username(req.getUsername())
                .email(req.getEmail())
                .passwordHash(passwordEncoder.encode(generateTemporaryPassword()))
                .authMethod("Local")
                .role(feToDbRole(req.getSystemRole()))
                .status("Active")
                .build();
        userRepo.save(account);

        return toDto(staff);
    }

    @Transactional
    public StaffMemberDto update(UUID id, UpdateStaffRequest req) {
        StaffMember staff = staffRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy nhân viên", HttpStatus.NOT_FOUND));

        UserAccount account = findAccountByStaffId(id);
        if (account == null) {
            throw new AppException("Không tìm thấy tài khoản gắn với nhân viên này", HttpStatus.NOT_FOUND);
        }

        if (!account.getEmail().equalsIgnoreCase(req.getEmail())
                && userRepo.findByEmailAndDeletedFalse(req.getEmail()).isPresent()) {
            throw new AppException("Email đã được sử dụng bởi tài khoản khác.", HttpStatus.CONFLICT);
        }

        Team team = null;
        if (req.getTeamId() != null) {
            team = teamRepo.findById(req.getTeamId())
                    .orElseThrow(() -> new AppException("Không tìm thấy team", HttpStatus.NOT_FOUND));
        }

        staff.setFullName(req.getFullName());
        staff.setContractType(req.getContractType());
        staff.setActiveFrom(req.getStartDate());
        staff.setActiveTo(req.getEndDate());
        staff.setTeam(team);
        staff.setUpdatedAt(OffsetDateTime.now());
        staffRepo.save(staff);

        account.setEmail(req.getEmail());
        account.setRole(feToDbRole(req.getSystemRole()));
        account.setUpdatedAt(OffsetDateTime.now());
        userRepo.save(account);

        return toDto(staff);
    }

    /**
     * Vô hiệu hóa / kích hoạt lại nhân viên Khi vô hiệu hóa: khóa UserAccount
     * (không login được): tự động hủy (Cancelled) toàn bộ Assignment
     * đang Proposed/Confirmed/Active của nhân viên đó.
     */
    @Transactional
    public StaffMemberDto toggleStatus(UUID id) {
        StaffMember staff = staffRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy nhân viên", HttpStatus.NOT_FOUND));

        boolean activating = !"Active".equals(staff.getStatus());
        staff.setStatus(activating ? "Active" : "Terminated");
        staff.setUpdatedAt(OffsetDateTime.now());
        staffRepo.save(staff);

        UserAccount account = findAccountByStaffId(id);
        if (account != null) {
            account.setStatus(activating ? "Active" : "Disabled");
            account.setUpdatedAt(OffsetDateTime.now());
            userRepo.save(account);
        }

        // JOB-05: cascade hủy assignment khi deactivate (không áp dụng chiều ngược lại khi kích hoạt lại)
        if (!activating) {
            var futureAssignments = assignmentRepo.findFutureActiveByStaff(id);
            futureAssignments.forEach(a -> {
                a.setStatus("Cancelled");
                a.setUpdatedAt(OffsetDateTime.now());
            });
            assignmentRepo.saveAll(futureAssignments);
        }

        // BUG-005: GBR-03 requires staff deactivation/reactivation to be permanently audited.
        if (account != null) {
            auditLogRepo.save(AuditLog.builder()
                    .actorUserId(currentActorUserId())
                    .entityType("UserAccount")
                    .entityId(account.getUserId())
                    .action(activating ? "StaffReactivated" : "StaffDeactivated")
                    .oldValue("{\"status\":\"" + (activating ? "Disabled" : "Active") + "\"}")
                    .newValue("{\"status\":\"" + (activating ? "Active" : "Disabled") + "\"}")
                    .build());
        }

        return toDto(staff);
    }
}
