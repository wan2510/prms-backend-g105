package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.resttestclient.TestRestTemplate;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import com.g105.prms_backend.config.JwtUtil;
import com.g105.prms_backend.integration.support.AbstractIntegrationTest;
import com.g105.prms_backend.model.dto.team.TlAssignRequest;
import com.g105.prms_backend.model.entity.ConflictCase;
import com.g105.prms_backend.model.entity.Project;
import com.g105.prms_backend.model.entity.ProjectType;
import com.g105.prms_backend.model.entity.Role;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Team;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.ProjectRepository;
import com.g105.prms_backend.repository.ProjectTypeRepository;
import com.g105.prms_backend.repository.RoleRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.TeamRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

/**
 * Integration test luồng thứ 3 — KHÁC 2 luồng trước ở chỗ không dựng sẵn dữ
 * liệu trung gian qua repository, mà kiểm chứng đúng CƠ CHẾ PHÁT HIỆN TỰ
 * ĐỘNG: TL gán nhân sự 2 lần liên tiếp qua API thật, tổng % phân bổ vượt
 * ngưỡng (mặc định 100%, xem {@code conflict.over-allocation-threshold}) ->
 * hệ thống phải TỰ SINH {@link ConflictCase}, không ai gọi API tạo conflict
 * trực tiếp cả — đây chính là luồng nghiệp vụ thật quan trọng nhất của module
 * Conflict, nối tiếp đúng luồng {@link ConflictEscalationFlowIT} đã làm
 * (dùng conflict tự sinh ra ở đây để escalate tiếp cũng được, nhưng ở đây chỉ
 * tập trung xác nhận việc PHÁT HIỆN tự động).
 */
class TlAssignConflictDetectionFlowIT extends AbstractIntegrationTest {

    @Autowired private TestRestTemplate rest;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private RoleRepository roleRepo;
    @Autowired private StaffMemberRepository staffRepo;
    @Autowired private UserAccountRepository userRepo;
    @Autowired private TeamRepository teamRepo;
    @Autowired private ProjectRepository projectRepo;
    @Autowired private ProjectTypeRepository projectTypeRepo;
    @Autowired private ConflictCaseRepository conflictRepo;

    private String tlToken;
    private StaffMember affectedStaff;
    private Long projectId;

    @BeforeEach
    void setUp() {
        Role tlRole = roleRepo.findByCode("TEAM_LEAD")
            .orElseGet(() -> roleRepo.save(Role.builder()
                .code("TEAM_LEAD").name("Team Lead").active(true).build()));

        StaffMember tl = staffRepo.save(StaffMember.builder()
            .employeeCode("IT-TL-" + System.nanoTime()).fullName("TL Integration Test")
            .contractType("FULL_TIME").status("ACTIVE").activeFrom(LocalDate.now().minusYears(1))
            .build());

        Team team = teamRepo.save(Team.builder()
            .teamName("IT Test Team").code("ITTM" + System.nanoTime()).teamLead(tl).build());

        affectedStaff = staffRepo.save(StaffMember.builder()
            .employeeCode("IT-STF-" + System.nanoTime()).fullName("Nhan Vien Se Bi Vuot Tai")
            .contractType("FULL_TIME").status("ACTIVE").activeFrom(LocalDate.now().minusYears(1))
            .team(team).build());

        UserAccount tlAccount = userRepo.save(UserAccount.builder()
            .username("it_tl_" + System.nanoTime()).email("it_tl" + System.nanoTime() + "@x.com")
            .staff(tl).role(tlRole).status("ACTIVE").failedLoginCount(0).deleted(false).build());

        tlToken = jwtUtil.generateToken(tlAccount.getUsername(), "TEAM_LEAD",
            String.valueOf(tl.getStaffId()), tl.getFullName());

        ProjectType type = new ProjectType();
        type.setCode("IT_SW_" + System.nanoTime());
        type.setName("Software (IT test)");
        type.setActive(true);
        type = projectTypeRepo.save(type);
        Project project = projectRepo.save(Project.builder()
            .projectName("IT Test - Dự án vượt tải").ownerPm(tl) // không quan trọng ai là PM ở test này
            .projectTypeId(type.getProjectTypeId()).status("ACTIVE").build());
        projectId = project.getProjectId();
    }

    @AfterEach
    void tearDown() {
        conflictRepo.deleteAll(conflictRepo.findAll().stream()
            .filter(c -> c.getStaff() != null && affectedStaff.getStaffId().equals(c.getStaff().getStaffId()))
            .toList());
        userRepo.deleteAll(userRepo.findAll().stream()
            .filter(a -> a.getUsername() != null && a.getUsername().startsWith("it_"))
            .toList());
        teamRepo.deleteAll(teamRepo.findAll().stream()
            .filter(t -> t.getTeamName() != null && t.getTeamName().startsWith("IT Test"))
            .toList());
        staffRepo.deleteAll(staffRepo.findAll().stream()
            .filter(s -> s.getEmployeeCode() != null && s.getEmployeeCode().startsWith("IT-"))
            .toList());
    }

    private HttpHeaders authHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(tlToken);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    private TlAssignRequest assignRequest(int percent) {
        TlAssignRequest req = new TlAssignRequest();
        req.setStaffId(affectedStaff.getStaffId());
        req.setProjectId(projectId);
        req.setAllocationPercent(percent);
        req.setStartDate(LocalDate.now());
        req.setEndDate(LocalDate.now().plusMonths(3));
        req.setSyncToAzure(false);
        return req;
    }

    @Test
    void twoAssignmentsExceedingThreshold_automaticallyCreatesConflictCase() {
        // 1) Gán lần 1 -- 70%, chưa vượt ngưỡng -> KHÔNG có conflict nào.
        ResponseEntity<Void> first = rest.exchange(
            "/api/tl/team/assignments", HttpMethod.POST,
            new HttpEntity<>(assignRequest(70), authHeaders()), Void.class);
        assertThat(first.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        List<ConflictCase> afterFirst = conflictRepo.findAll().stream()
            .filter(c -> affectedStaff.getStaffId().equals(c.getStaff().getStaffId()))
            .toList();
        assertThat(afterFirst).isEmpty();

        // 2) Gán lần 2 -- thêm 50% nữa, tổng 120% > ngưỡng 100% -> hệ thống
        // TỰ SINH ConflictCase, không ai gọi API tạo conflict trực tiếp.
        ResponseEntity<Void> second = rest.exchange(
            "/api/tl/team/assignments", HttpMethod.POST,
            new HttpEntity<>(assignRequest(50), authHeaders()), Void.class);
        assertThat(second.getStatusCode()).isEqualTo(HttpStatus.CREATED);

        List<ConflictCase> afterSecond = conflictRepo.findAll().stream()
            .filter(c -> affectedStaff.getStaffId().equals(c.getStaff().getStaffId()))
            .toList();
        assertThat(afterSecond)
            .as("Tổng 120%% phân bổ phải TỰ ĐỘNG sinh ConflictCase, không cần ai gọi API tạo conflict")
            .hasSize(1);
        assertThat(afterSecond.get(0).getConflictType()).isEqualTo("OVER_ALLOCATION");
    }

    @Test
    void singleAssignmentUnderThreshold_doesNotCreateConflict() {
        ResponseEntity<Void> resp = rest.exchange(
            "/api/tl/team/assignments", HttpMethod.POST,
            new HttpEntity<>(assignRequest(50), authHeaders()), Void.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        List<ConflictCase> conflicts = conflictRepo.findAll().stream()
            .filter(c -> affectedStaff.getStaffId().equals(c.getStaff().getStaffId()))
            .toList();
        assertThat(conflicts).isEmpty();
    }
}
