package com.g105.prms_backend.integration;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;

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
import com.g105.prms_backend.model.dto.planning.CreateMilestoneRequest;
import com.g105.prms_backend.model.dto.planning.MilestoneDto;
import com.g105.prms_backend.model.dto.project.CreateProjectRequest;
import com.g105.prms_backend.model.dto.project.ProjectDto;
import com.g105.prms_backend.model.entity.ProjectType;
import com.g105.prms_backend.model.entity.Role;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.ProjectTypeRepository;
import com.g105.prms_backend.repository.RoleRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

/**
 * Integration test đầu tiên — luồng đơn giản nhất để xác nhận toàn bộ hạ
 * tầng (Controller thật -> Service thật -> Repository thật -> SQL Server
 * Express local thật) hoạt động ăn khớp: PM tạo Project -> tạo Milestone ->
 * xem lại danh sách qua đúng API HTTP thật (không mock bất kỳ tầng nào).
 *
 * <p>Khác các Repository test trước đó (chỉ load lát cắt JPA), lớp này gọi
 * request HTTP THẬT qua {@link TestRestTemplate} vào cổng ngẫu nhiên do
 * {@code @SpringBootTest(webEnvironment = RANDOM_PORT)} cấp — đi qua toàn bộ
 * Spring Security filter chain thật, nên cần JWT hợp lệ (tự sinh bằng
 * {@link JwtUtil} thật, không mock) thay vì bỏ qua bảo mật như slice test.
 *
 * <p>KHÔNG dựng dữ liệu qua {@code TestEntityManager} như Repository test —
 * cố tình tạo Role/StaffMember/UserAccount qua repository thật + gọi API thật
 * để giống đúng luồng người dùng thật nhất có thể.
 */
class ProjectMilestoneFlowIT extends AbstractIntegrationTest {

    @Autowired private TestRestTemplate rest;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private RoleRepository roleRepo;
    @Autowired private StaffMemberRepository staffRepo;
    @Autowired private UserAccountRepository userRepo;
    @Autowired private ProjectTypeRepository projectTypeRepo;

    private String pmToken;
    private Integer pmStaffId;

    @BeforeEach
    void setUp() {
        Role pmRole = roleRepo.findByCode("PROJECT_MANAGER")
            .orElseGet(() -> roleRepo.save(Role.builder()
                .code("PROJECT_MANAGER").name("Project Manager").active(true).build()));

        StaffMember pm = staffRepo.save(StaffMember.builder()
            .employeeCode("IT-PM-" + System.nanoTime()).fullName("PM Integration Test")
            .contractType("FULL_TIME").status("ACTIVE").activeFrom(LocalDate.now().minusYears(1))
            .build());
        pmStaffId = pm.getStaffId();

        UserAccount account = userRepo.save(UserAccount.builder()
            .username("it_pm_" + System.nanoTime()).email("it_pm" + System.nanoTime() + "@x.com")
            .staff(pm).role(pmRole).status("ACTIVE").failedLoginCount(0).deleted(false).build());

        // JWT thật, tự sinh bằng đúng JwtUtil của ứng dụng -- không mock.
        pmToken = jwtUtil.generateToken(account.getUsername(), "PROJECT_MANAGER",
            String.valueOf(pmStaffId), pm.getFullName());

        if (!projectTypeRepo.existsByCode("IT_SOFTWARE")) {
            ProjectType type = new ProjectType();
            type.setCode("IT_SOFTWARE");
            type.setName("Software (IT test)");
            type.setActive(true);
            projectTypeRepo.save(type);
        }
    }

    @AfterEach
    void tearDown() {
        // Dữ liệu tạo qua HTTP KHÔNG nằm trong transaction test (khác
        // Repository test dùng @DataJpaTest tự rollback) -- @SpringBootTest
        // không tự rollback, nên phải tự dọn thủ công để không tồn đọng qua
        // các lần chạy khác trên cùng database local.
        userRepo.deleteAll(userRepo.findAll().stream()
            .filter(a -> a.getUsername() != null && a.getUsername().startsWith("it_pm_"))
            .toList());
        staffRepo.deleteAll(staffRepo.findAll().stream()
            .filter(s -> s.getEmployeeCode() != null && s.getEmployeeCode().startsWith("IT-PM-"))
            .toList());
    }

    private HttpHeaders authHeaders() {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(pmToken);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    @Test
    void pmCreatesProjectThenMilestone_thenSeesItInList() {
        // 1) Tạo Project thật qua API thật.
        CreateProjectRequest projectReq = new CreateProjectRequest();
        projectReq.setProjectName("IT Test - Dự án tích hợp");
        projectReq.setStartDate(LocalDate.now());
        projectReq.setEndDate(LocalDate.now().plusMonths(6));
        projectReq.setCreateAzureProject(false);

        ResponseEntity<ProjectDto> projectResp = rest.exchange(
            "/api/pm/projects", HttpMethod.POST,
            new HttpEntity<>(projectReq, authHeaders()), ProjectDto.class);

        assertThat(projectResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        Long projectId = projectResp.getBody().getProjectId();
        assertThat(projectId).isNotNull();

        // 2) Tạo Milestone thuộc đúng Project vừa tạo, qua API thật.
        CreateMilestoneRequest milestoneReq = new CreateMilestoneRequest();
        milestoneReq.setProjectId(projectId);
        milestoneReq.setName("IT Test - Milestone 1");
        milestoneReq.setStartDate(LocalDate.now());
        milestoneReq.setEndDate(LocalDate.now().plusMonths(1));

        ResponseEntity<MilestoneDto> milestoneResp = rest.exchange(
            "/api/pm/planning/milestones", HttpMethod.POST,
            new HttpEntity<>(milestoneReq, authHeaders()), MilestoneDto.class);

        assertThat(milestoneResp.getStatusCode()).isEqualTo(HttpStatus.CREATED);
        assertThat(milestoneResp.getBody().getStatus()).isEqualTo("PENDING");

        // 3) Xem lại danh sách milestone của đúng project đó qua API thật --
        // xác nhận toàn bộ chuỗi Controller->Service->Repository->DB khớp nhau.
        ResponseEntity<MilestoneDto[]> listResp = rest.exchange(
            "/api/pm/planning/milestones?projectId=" + projectId, HttpMethod.GET,
            new HttpEntity<>(authHeaders()), MilestoneDto[].class);

        assertThat(listResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(listResp.getBody()).hasSize(1);
        assertThat(listResp.getBody()[0].getName()).isEqualTo("IT Test - Milestone 1");
    }

    @Test
    void withoutToken_returnsUnauthorized() {
        CreateProjectRequest projectReq = new CreateProjectRequest();
        projectReq.setProjectName("Không có token");
        projectReq.setStartDate(LocalDate.now());
        projectReq.setEndDate(LocalDate.now().plusMonths(1));

        HttpHeaders noAuthHeaders = new HttpHeaders();
        noAuthHeaders.setContentType(MediaType.APPLICATION_JSON);

        ResponseEntity<String> resp = rest.exchange(
            "/api/pm/projects", HttpMethod.POST,
            new HttpEntity<>(projectReq, noAuthHeaders), String.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }
}
