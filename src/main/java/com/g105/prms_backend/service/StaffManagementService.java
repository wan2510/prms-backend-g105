package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.common.PagedResponse;
import com.g105.prms_backend.model.dto.hr.CreateStaffRequest;
import com.g105.prms_backend.model.dto.hr.StaffMemberDto;
import com.g105.prms_backend.model.dto.hr.StaffOptionDto;
import com.g105.prms_backend.model.dto.hr.UpdateStaffRequest;
import com.g105.prms_backend.model.entity.JobLevel;
import com.g105.prms_backend.model.entity.JobPosition;
import com.g105.prms_backend.model.entity.Role;
import com.g105.prms_backend.model.entity.SkillSet;
import com.g105.prms_backend.model.entity.Staff;
import com.g105.prms_backend.model.entity.Department;
import com.g105.prms_backend.model.entity.Account;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.JobLevelRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
import com.g105.prms_backend.repository.RoleRepository;
import com.g105.prms_backend.repository.SkillsetRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.TeamRepository;
import com.g105.prms_backend.repository.UserAccountRepository;
import com.g105.prms_backend.util.HrStatus;
import com.g105.prms_backend.util.PasswordGenerator;
import com.g105.prms_backend.util.StaffAccountGenerator;

import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class StaffManagementService {

    private final StaffMemberRepository staffRepo;
    private final UserAccountRepository userRepo;
    private final TeamRepository teamRepo;
    private final RoleRepository roleRepo;
    private final AssignmentRepository assignmentRepo;
    private final JobPositionRepository jobPositionRepo;
    private final JobLevelRepository jobLevelRepo;
    private final SkillsetRepository skillsetRepo;
    private final PasswordEncoder passwordEncoder;
    private final CurrentUserService currentUser;
    private final AuditService audit;

    // ─────────────────────────── helpers ───────────────────────────

    private Role resolveRole(String feRoleCode) {
        return roleRepo.findByCode(feRoleCode)
                .orElseThrow(() -> new AppException("Vai trò không hợp lệ: " + feRoleCode,
                        HttpStatus.BAD_REQUEST));
    }

    private Account findAccountByStaffId(Integer staffId) {
        return userRepo.findByStaff_StaffIdAndDeletedFalse(staffId).orElse(null);
    }

    /** must reference an existing, active Job Position. */
    private JobPosition resolveJobPosition(Integer id) {
        JobPosition p = jobPositionRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy vị trí công việc",
                        HttpStatus.NOT_FOUND));
        if (!p.isActive()) {
            throw new AppException("Vị trí công việc không còn hoạt động", HttpStatus.BAD_REQUEST);
        }
        return p;
    }

    /** must reference an existing, active Job Level. */
    private JobLevel resolveJobLevel(Integer id) {
        JobLevel l = jobLevelRepo.findById(id)
                .orElseThrow(() -> new AppException("Không tìm thấy level", HttpStatus.NOT_FOUND));
        if (!l.isActive()) {
            throw new AppException("Level không còn hoạt động", HttpStatus.BAD_REQUEST);
        }
        return l;
    }

    /** at least one skillset, all from the active dictionary. */
    private Set<SkillSet> resolveSkills(List<Integer> skillIds) {
        if (skillIds == null || skillIds.isEmpty()) {
            throw new AppException("Chọn ít nhất một kỹ năng", HttpStatus.BAD_REQUEST);
        }
        List<SkillSet> found = skillsetRepo.findAllById(skillIds);
        if (found.size() != new HashSet<>(skillIds).size()) {
            throw new AppException("Một hoặc nhiều kỹ năng không tồn tại", HttpStatus.NOT_FOUND);
        }
        for (SkillSet s : found) {
            if (!s.isActive()) {
                throw new AppException("Kỹ năng '" + s.getName() + "' không còn hoạt động",
                        HttpStatus.BAD_REQUEST);
            }
        }
        return new HashSet<>(found);
    }

    private Department resolveTeam(Integer teamId) {
        if (teamId == null) {
            return null;
        }
        return teamRepo.findById(teamId)
                .orElseThrow(() -> new AppException("Không tìm thấy team", HttpStatus.NOT_FOUND));
    }

    /** employee code unique across all Staff records. */
    private void assertEmployeeCodeFree(String code, Integer exceptStaffId) {
        staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse(code)
                .filter(s -> exceptStaffId == null || !s.getStaffId().equals(exceptStaffId))
                .ifPresent(s -> {
                    throw new AppException("This employee code or email is already in use.",
                            HttpStatus.CONFLICT);
                });
    }

    StaffMemberDto toDto(Staff s) {
        Account account = findAccountByStaffId(s.getStaffId());
        return StaffMemberDto.builder()
                .id(s.getStaffId())
                .employeeCode(s.getEmployeeCode())
                .fullName(s.getFullName())
                .email(account != null ? account.getEmail() : null)
                .username(account != null ? account.getUsername() : null)
                .phone(s.getPhone())
                .team(s.getTeam() != null ? s.getTeam().getTeamName() : null)
                .teamId(s.getTeam() != null ? s.getTeam().getTeamId() : null)
                .contractType(s.getContractType())
                .coreEmployee(s.getCoreEmployee())
                .startDate(s.getActiveFrom())
                .endDate(s.getActiveTo())
                .systemRole(account != null ? account.getRole().getCode() : null)
                .status(HrStatus.is(s.getStatus(), HrStatus.STAFF_ACTIVE) ? "active" : "inactive")
                .jobPositionId(s.getJobPosition() != null ? s.getJobPosition().getJobPositionId() : null)
                .jobPositionName(s.getJobPosition() != null ? s.getJobPosition().getName() : null)
                .jobLevelId(s.getJobLevel() != null ? s.getJobLevel().getJobLevelId() : null)
                .jobLevelName(s.getJobLevel() != null ? s.getJobLevel().getName() : null)
                .department(s.getDepartment())
                .skillIds(s.getSkills().stream().map(SkillSet::getSkillsetId).collect(Collectors.toList()))
                .skillNames(s.getSkills().stream().map(SkillSet::getName).collect(Collectors.toList()))
                .build();
    }

    // ─────────────────────────── list ───────────────────────────

    /** Legacy unpaged list, kept for the existing FE table (soft-delete aware). */
    public List<StaffMemberDto> list() {
        return staffRepo.findByDeletedFalse().stream()
                .map(this::toDto)
                .collect(Collectors.toList());
    }

    /**
     * SCR-30 — danh sách rút gọn (id + tên) các staff đang ACTIVE, dùng cho ô
     * chọn "Người được giao" khi PM gán task. Không lộ field nhạy cảm.
     */
    public List<StaffOptionDto> options() {
        return staffRepo.findByDeletedFalse().stream()
                .filter(s -> HrStatus.is(s.getStatus(), HrStatus.STAFF_ACTIVE))
                .map(s -> StaffOptionDto.builder().id(s.getStaffId()).fullName(s.getFullName()).build())
                .collect(Collectors.toList());
    }

    public PagedResponse<StaffMemberDto> search(Integer jobLevelId, Integer jobPositionId,
                                                Integer skillsetId, String status, String search,
                                                int page, int size) {
        String normalizedStatus = null;
        if (status != null && !status.isBlank()) {
            // filter exposes ACTIVE / INACTIVE; INACTIVE maps to the terminated state
            if ("INACTIVE".equalsIgnoreCase(status)) {
                normalizedStatus = HrStatus.STAFF_TERMINATED;
            } else if ("ACTIVE".equalsIgnoreCase(status)) {
                normalizedStatus = HrStatus.STAFF_ACTIVE;
            } else {
                normalizedStatus = status;
            }
        }
        var pageable = PageRequest.of(Math.max(page - 1, 0), Math.min(Math.max(size, 1), 100),
                Sort.by(Sort.Direction.ASC, "fullName"));
        var result = staffRepo.search(jobLevelId, jobPositionId, skillsetId,
                        normalizedStatus, (search == null || search.isBlank()) ? null : search, pageable)
                .map(this::toDto);
        return PagedResponse.of(result);
    }

    public StaffMemberDto detail(Integer id) {
        Staff staff = staffRepo.findById(id)
                .filter(s -> !s.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy nhân viên", HttpStatus.NOT_FOUND));
        return toDto(staff);
    }

    // ─────────────────────────── create ───────────────────────────

    @Transactional
    public StaffMemberDto create(CreateStaffRequest req) {
        // Email luôn phải duy nhất. Mã nhân viên / tên đăng nhập nay TỰ SINH khi để
        // trống (theo vai trò + họ tên + số thứ tự = id nhân sự do DB sinh, an toàn
        // khi hai HR tạo cùng lúc). Nếu luồng import có gửi thì vẫn kiểm tra trùng.
        if (userRepo.findByEmailAndDeletedFalse(req.getEmail()).isPresent()) {
            throw new AppException("Email này đã được sử dụng.", HttpStatus.CONFLICT);
        }
        boolean genCode = isBlank(req.getEmployeeCode());
        boolean genUser = isBlank(req.getUsername());
        if (!genCode) {
            assertEmployeeCodeFree(req.getEmployeeCode(), null);
        }
        if (!genUser && userRepo.findByUsernameAndDeletedFalse(req.getUsername()).isPresent()) {
            throw new AppException("Tên đăng nhập này đã được sử dụng.", HttpStatus.CONFLICT);
        }
        if (req.getEndDate() != null && req.getEndDate().isBefore(req.getStartDate())) {
            throw new AppException("Ngày kết thúc phải sau ngày bắt đầu", HttpStatus.BAD_REQUEST);
        }

        Role role = resolveRole(req.getSystemRole());

        // Cột employee_code ở DB là NOT NULL nên KHÔNG chèn null ở lần insert đầu.
        // Khi tự sinh: chèn một mã TẠM duy nhất để lấy staffId (DB tự tăng), rồi
        // cập nhật sang mã thật theo id ngay bên dưới.
        Staff staff = Staff.builder()
                .employeeCode(genCode
                        ? "TMP-" + java.util.UUID.randomUUID().toString().substring(0, 12)
                        : req.getEmployeeCode())
                .fullName(req.getFullName())
                .phone(req.getPhone())
                .contractType(req.getContractType() != null ? req.getContractType() : "FULL_TIME")
                .coreEmployee(req.getCoreEmployee())
                .activeFrom(req.getStartDate())
                .activeTo(req.getEndDate())
                .status(HrStatus.STAFF_ACTIVE) // new profile is created ACTIVE
                .team(resolveTeam(req.getTeamId()))
                .jobPosition(resolveJobPosition(req.getJobPositionId()))
                .jobLevel(resolveJobLevel(req.getJobLevelId()))
                .department(req.getDepartment())
                .skills(resolveSkills(req.getSkillIds()))
                .build();
        staff = staffRepo.save(staff); // lấy staffId (DB tự tăng) = số thứ tự

        int seq = staff.getStaffId();
        String employeeCode = genCode
                ? uniqueEmployeeCode(role.getCode(), seq)
                : req.getEmployeeCode();
        staff.setEmployeeCode(employeeCode);
        staff = staffRepo.save(staff);

        String username = genUser
                ? uniqueUsername(req.getFullName(), seq)
                : req.getUsername();

        // Mật khẩu mặc định cố định (123456) — không còn sinh ngẫu nhiên. HR bàn
        // giao cho nhân viên đổi lại sau lần đăng nhập đầu.
        String temporaryPassword = PasswordGenerator.DEFAULT_PASSWORD;
        Account account = Account.builder()
                .staff(staff)
                .username(username)
                .email(req.getEmail())
                .passwordHash(passwordEncoder.encode(temporaryPassword))
                .role(role)
                .status(HrStatus.ACCOUNT_ACTIVE)
                .build();
        userRepo.save(account);

        audit.log(currentUser.getAccount(), "StaffMember", staff.getStaffId(), "CREATE",
                null, "{\"employeeCode\":\"" + staff.getEmployeeCode() + "\"}");

        StaffMemberDto dto = toDto(staff);
        dto.setTemporaryPassword(temporaryPassword);
        return dto;
    }

    private static boolean isBlank(String s) {
        return s == null || s.trim().isEmpty();
    }

    /** Mã nhân viên tự sinh (ROLE-###), đảm bảo không trùng (rất hiếm khi phải nới). */
    private String uniqueEmployeeCode(String roleCode, int seq) {
        String base = StaffAccountGenerator.employeeCode(roleCode, seq);
        String code = base;
        int n = 0;
        while (staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse(code).isPresent()) {
            code = base + "-" + (++n);
        }
        return code;
    }

    /** Tên đăng nhập tự sinh (vd quanna31), đảm bảo không trùng. */
    private String uniqueUsername(String fullName, int seq) {
        String base = StaffAccountGenerator.username(fullName, seq);
        String username = base;
        int n = 0;
        while (userRepo.findByUsernameAndDeletedFalse(username).isPresent()) {
            username = base + (++n);
        }
        return username;
    }

    // ─────────────────────────── update ───────────────────────────

    @Transactional
    public StaffMemberDto update(Integer id, UpdateStaffRequest req) {
        Staff staff = staffRepo.findById(id)
                .filter(s -> !s.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy nhân viên", HttpStatus.NOT_FOUND));

        Account account = findAccountByStaffId(id);
        if (account == null) {
            throw new AppException("Không tìm thấy tài khoản gắn với nhân viên này",
                    HttpStatus.NOT_FOUND);
        }

        assertEmployeeCodeFree(req.getEmployeeCode(), id);
        if (!account.getEmail().equalsIgnoreCase(req.getEmail())
                && userRepo.findByEmailAndDeletedFalse(req.getEmail()).isPresent()) {
            throw new AppException("This employee code or email is already in use.",
                    HttpStatus.CONFLICT);
        }
        if (req.getEndDate() != null && req.getEndDate().isBefore(req.getStartDate())) {
            throw new AppException("Ngày kết thúc phải sau ngày bắt đầu", HttpStatus.BAD_REQUEST);
        }

        staff.setEmployeeCode(req.getEmployeeCode());
        staff.setFullName(req.getFullName());
        staff.setPhone(req.getPhone());
        staff.setContractType(req.getContractType());
        staff.setCoreEmployee(req.getCoreEmployee());
        staff.setActiveFrom(req.getStartDate());
        staff.setActiveTo(req.getEndDate());
        staff.setTeam(resolveTeam(req.getTeamId()));
        staff.setJobPosition(resolveJobPosition(req.getJobPositionId()));
        staff.setJobLevel(resolveJobLevel(req.getJobLevelId()));
        staff.setDepartment(req.getDepartment());
        staff.getSkills().clear();
        staff.getSkills().addAll(resolveSkills(req.getSkillIds()));
        // LastModifiedAt stamp; actor recorded in the audit trail
        staff.setUpdatedAt(OffsetDateTime.now());
        staffRepo.save(staff);

        account.setEmail(req.getEmail());
        account.setRole(resolveRole(req.getSystemRole()));
        account.setUpdatedAt(OffsetDateTime.now());
        userRepo.save(account);

        audit.log(currentUser.getAccount(), "StaffMember", id, "UPDATE",
                null, "{\"employeeCode\":\"" + req.getEmployeeCode() + "\"}");
        return toDto(staff);
    }

    // ─────────────────────────── deactivate / reactivate ───────────────────────────

    @Transactional
    public StaffMemberDto toggleStatus(Integer id) {
        Staff staff = staffRepo.findById(id)
                .filter(s -> !s.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy nhân viên", HttpStatus.NOT_FOUND));

        boolean activating = !HrStatus.is(staff.getStatus(), HrStatus.STAFF_ACTIVE);
        String oldStatus = staff.getStatus();
        staff.setStatus(activating ? HrStatus.STAFF_ACTIVE : HrStatus.STAFF_TERMINATED);
        staff.setUpdatedAt(OffsetDateTime.now());
        staffRepo.save(staff);

        Account account = findAccountByStaffId(id);
        if (account != null) {
            account.setStatus(activating ? HrStatus.ACCOUNT_ACTIVE : HrStatus.ACCOUNT_DISABLED);
            account.setUpdatedAt(OffsetDateTime.now());
            userRepo.save(account);
        }

        // UCS status workflow: CONFIRMED/ACTIVE assignments → CANCELLED on deactivation
        if (!activating) {
            var futureAssignments = assignmentRepo.findFutureActiveByStaff(id);
            futureAssignments.forEach(a -> {
                a.setStatus("Cancelled");
                a.setUpdatedAt(OffsetDateTime.now());
            });
            assignmentRepo.saveAll(futureAssignments);
        }

        audit.log(currentUser.getAccount(), "StaffMember", id,
                activating ? "ACTIVATE" : "DEACTIVATE",
                "{\"status\":\"" + oldStatus + "\"}", "{\"status\":\"" + staff.getStatus() + "\"}");
        return toDto(staff);
    }
}