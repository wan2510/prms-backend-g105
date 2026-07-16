package com.g105.prms_backend.service;

import java.security.SecureRandom;
import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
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
import com.g105.prms_backend.model.entity.JobLevel;
import com.g105.prms_backend.model.entity.JobPosition;
import com.g105.prms_backend.model.entity.Role;
import com.g105.prms_backend.model.entity.Skillset;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Team;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.AuditLogRepository;
import com.g105.prms_backend.repository.JobLevelRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
import com.g105.prms_backend.repository.RoleRepository;
import com.g105.prms_backend.repository.SkillsetRepository;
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
    private final RoleRepository roleRepo;
    private final AssignmentRepository assignmentRepo;
    // FT-01 completion (BUG-018/019)
    private final JobPositionRepository jobPositionRepo;
    private final JobLevelRepository jobLevelRepo;
    private final SkillsetRepository skillsetRepo;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogRepository auditLogRepo;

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
        for (int i = 0; i < 8; i++)
            sb.append(all.charAt(RANDOM.nextInt(all.length())));
        for (int i = sb.length() - 1; i > 0; i--) {
            int j = RANDOM.nextInt(i + 1);
            char tmp = sb.charAt(i);
            sb.setCharAt(i, sb.charAt(j));
            sb.setCharAt(j, tmp);
        }
        return sb.toString();
    }

    private UserAccount currentActor() {
        var authName = SecurityContextHolder.getContext().getAuthentication() != null
                ? SecurityContextHolder.getContext().getAuthentication().getName()
                : null;
        if (authName == null)
            return null;
        return userRepo.findByUsernameAndDeletedFalse(authName).orElse(null);
    }

    private Role resolveRole(String feRoleCode) {
        return roleRepo.findByCode(feRoleCode)
                .orElseThrow(() -> new AppException("Vai trò không hợp lệ: " + feRoleCode, HttpStatus.BAD_REQUEST));
    }

    private UserAccount findAccountByStaffId(Integer staffId) {
        return userRepo.findByStaff_StaffIdAndDeletedFalse(staffId).orElse(null);
    }

    // FT-01 completion (BUG-018/019): resolve Job Position / Job Level theo id, ném
    // lỗi rõ ràng
    // nếu FE gửi id không tồn tại (thay vì âm thầm bỏ qua).
    private JobPosition resolveJobPosition(Integer id) {
        if (id == null)
            return null;
        return jobPositionRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy vị trí công việc", HttpStatus.NOT_FOUND));
    }

    private JobLevel resolveJobLevel(Integer id) {
        if (id == null)
            return null;
        return jobLevelRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy level", HttpStatus.NOT_FOUND));
    }

    private Set<Skillset> resolveSkills(List<Integer> skillIds) {
        if (skillIds == null || skillIds.isEmpty())
            return new HashSet<>();
        List<Skillset> found = skillsetRepo.findAllById(skillIds);
        if (found.size() != new HashSet<>(skillIds).size()) {
            throw new AppException("Một hoặc nhiều kỹ năng không tồn tại", HttpStatus.NOT_FOUND);
        }
        return new HashSet<>(found);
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
                .systemRole(account != null ? account.getRole().getCode() : null)
                .status("Active".equalsIgnoreCase(s.getStatus()) ? "active" : "inactive")
                // FT-01 completion (BUG-018/019)
                .jobPositionId(s.getJobPosition() != null ? s.getJobPosition().getJobPositionId() : null)
                .jobPositionName(s.getJobPosition() != null ? s.getJobPosition().getName() : null)
                .jobLevelId(s.getJobLevel() != null ? s.getJobLevel().getJobLevelId() : null)
                .jobLevelName(s.getJobLevel() != null ? s.getJobLevel().getName() : null)
                .department(s.getDepartment())
                .skillIds(s.getSkills().stream().map(Skillset::getSkillsetId).collect(Collectors.toList()))
                .skillNames(s.getSkills().stream().map(Skillset::getName).collect(Collectors.toList()))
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
                // FT-01 completion (BUG-018/019)
                .jobPosition(resolveJobPosition(req.getJobPositionId()))
                .jobLevel(resolveJobLevel(req.getJobLevelId()))
                .department(req.getDepartment())
                .skills(resolveSkills(req.getSkillIds()))
                .build();
        staff = staffRepo.save(staff);

        UserAccount account = UserAccount.builder()
                .staff(staff)
                .username(req.getUsername())
                .email(req.getEmail())
                .passwordHash(passwordEncoder.encode(generateTemporaryPassword()))
                .role(resolveRole(req.getSystemRole()))
                .status("Active")
                .build();
        userRepo.save(account);

        return toDto(staff);
    }

    @Transactional
    public StaffMemberDto update(Integer id, UpdateStaffRequest req) {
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
        // FT-01 completion (BUG-018/019)
        staff.setJobPosition(resolveJobPosition(req.getJobPositionId()));
        staff.setJobLevel(resolveJobLevel(req.getJobLevelId()));
        staff.setDepartment(req.getDepartment());
        staff.getSkills().clear();
        staff.getSkills().addAll(resolveSkills(req.getSkillIds()));
        staff.setUpdatedAt(OffsetDateTime.now());
        staffRepo.save(staff);

        account.setEmail(req.getEmail());
        account.setRole(resolveRole(req.getSystemRole()));
        account.setUpdatedAt(OffsetDateTime.now());
        userRepo.save(account);

        return toDto(staff);
    }

    @Transactional
    public StaffMemberDto toggleStatus(Integer id) {
        StaffMember staff = staffRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy nhân viên", HttpStatus.NOT_FOUND));

        boolean activating = !"Active".equalsIgnoreCase(staff.getStatus());
        staff.setStatus(activating ? "Active" : "Terminated");
        staff.setUpdatedAt(OffsetDateTime.now());
        staffRepo.save(staff);

        UserAccount account = findAccountByStaffId(id);
        if (account != null) {
            account.setStatus(activating ? "Active" : "Disabled");
            account.setUpdatedAt(OffsetDateTime.now());
            userRepo.save(account);
        }

        if (!activating) {
            var futureAssignments = assignmentRepo.findFutureActiveByStaff(id);
            futureAssignments.forEach(a -> {
                a.setStatus("Cancelled");
                a.setUpdatedAt(OffsetDateTime.now());
            });
            assignmentRepo.saveAll(futureAssignments);
        }

        return toDto(staff);
    }
}