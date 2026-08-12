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
import com.g105.prms_backend.model.dto.escalation.CreateEscalationRequest;
import com.g105.prms_backend.model.dto.escalation.DirectorDecisionRequest;
import com.g105.prms_backend.model.dto.escalation.EscalationDto;
import com.g105.prms_backend.model.dto.escalation.ImplementRequest;
import com.g105.prms_backend.model.entity.ConflictCase;
import com.g105.prms_backend.model.entity.Role;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.ConflictCaseRepository;
import com.g105.prms_backend.repository.RoleRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

/**
 * Integration test luồng thứ 2 — phức tạp hơn {@link ProjectMilestoneFlowIT}:
 * RM đẩy vụ xung đột lên Director (Escalate) -> Director ra quyết định ->
 * RM thực thi quyết định -> đóng cả EscalationCase lẫn ConflictCase gốc.
 * Xuyên suốt qua đúng API HTTP thật, với 2 vai trò khác nhau (RM/Director)
 * cần 2 JWT riêng biệt.
 *
 * <p>{@code ConflictCase} không có API POST tạo trực tiếp (được sinh tự động
 * qua business logic khi assignment vượt ngưỡng, đã kiểm chứng kỹ ở Unit
 * test {@code ConflictServiceTest}) -- nên ở đây dựng sẵn 1 ConflictCase qua
 * repository thật, rồi bắt đầu luồng HTTP thật từ bước Escalate trở đi, đúng
 * trọng tâm cần integration-test: nhiều role tương tác qua nhiều bước.
 */
class ConflictEscalationFlowIT extends AbstractIntegrationTest {

    @Autowired private TestRestTemplate rest;
    @Autowired private JwtUtil jwtUtil;
    @Autowired private RoleRepository roleRepo;
    @Autowired private StaffMemberRepository staffRepo;
    @Autowired private UserAccountRepository userRepo;
    @Autowired private ConflictCaseRepository conflictRepo;

    private String rmToken;
    private String directorToken;
    private Long conflictCaseId;

    @BeforeEach
    void setUp() {
        Role rmRole = roleRepo.findByCode("RESOURCE_MANAGER")
            .orElseGet(() -> roleRepo.save(Role.builder()
                .code("RESOURCE_MANAGER").name("Resource Manager").active(true).build()));
        Role directorRole = roleRepo.findByCode("DIRECTOR")
            .orElseGet(() -> roleRepo.save(Role.builder()
                .code("DIRECTOR").name("Director").active(true).build()));

        StaffMember rm = staffRepo.save(StaffMember.builder()
            .employeeCode("IT-RM-" + System.nanoTime()).fullName("RM Integration Test")
            .contractType("FULL_TIME").status("ACTIVE").activeFrom(LocalDate.now().minusYears(1))
            .build());
        StaffMember director = staffRepo.save(StaffMember.builder()
            .employeeCode("IT-DIR-" + System.nanoTime()).fullName("Director Integration Test")
            .contractType("FULL_TIME").status("ACTIVE").activeFrom(LocalDate.now().minusYears(1))
            .build());
        StaffMember affected = staffRepo.save(StaffMember.builder()
            .employeeCode("IT-STF-" + System.nanoTime()).fullName("Nhan Vien Bi Anh Huong")
            .contractType("FULL_TIME").status("ACTIVE").activeFrom(LocalDate.now().minusYears(1))
            .build());

        UserAccount rmAccount = userRepo.save(UserAccount.builder()
            .username("it_rm_" + System.nanoTime()).email("it_rm" + System.nanoTime() + "@x.com")
            .staff(rm).role(rmRole).status("ACTIVE").failedLoginCount(0).deleted(false).build());
        UserAccount directorAccount = userRepo.save(UserAccount.builder()
            .username("it_dir_" + System.nanoTime()).email("it_dir" + System.nanoTime() + "@x.com")
            .staff(director).role(directorRole).status("ACTIVE").failedLoginCount(0).deleted(false).build());

        rmToken = jwtUtil.generateToken(rmAccount.getUsername(), "RESOURCE_MANAGER",
            String.valueOf(rm.getStaffId()), rm.getFullName());
        directorToken = jwtUtil.generateToken(directorAccount.getUsername(), "DIRECTOR",
            String.valueOf(director.getStaffId()), director.getFullName());

        ConflictCase conflictCase = conflictRepo.save(ConflictCase.builder()
            .staff(affected).conflictType("OVER_ALLOCATION").status("ANALYSING")
            .description("IT Test - Xung đột nghiêm trọng cần Director quyết định")
            .build());
        conflictCaseId = conflictCase.getConflictCaseId();
    }

    @AfterEach
    void tearDown() {
        userRepo.deleteAll(userRepo.findAll().stream()
            .filter(a -> a.getUsername() != null && a.getUsername().startsWith("it_"))
            .toList());
        staffRepo.deleteAll(staffRepo.findAll().stream()
            .filter(s -> s.getEmployeeCode() != null && s.getEmployeeCode().startsWith("IT-"))
            .toList());
        conflictRepo.deleteById(conflictCaseId);
    }

    private HttpHeaders authHeaders(String token) {
        HttpHeaders headers = new HttpHeaders();
        headers.setBearerAuth(token);
        headers.setContentType(MediaType.APPLICATION_JSON);
        return headers;
    }

    @Test
    void rmEscalates_directorDecides_rmImplements_closesConflictCase() {
        // 1) RM đẩy vụ xung đột lên Director qua API thật.
        CreateEscalationRequest escalateReq = new CreateEscalationRequest();
        escalateReq.setConflictCaseId(conflictCaseId);
        escalateReq.setRecommendedOption("Giảm tải cho nhân viên, chuyển bớt task sang người khác");
        escalateReq.setFinalAnalysis("Đã thử mọi phương án nội bộ nhưng không giải quyết được");

        ResponseEntity<EscalationDto> escalateResp = rest.exchange(
            "/api/escalations", HttpMethod.POST,
            new HttpEntity<>(escalateReq, authHeaders(rmToken)), EscalationDto.class);

        assertThat(escalateResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        Long escalationId = escalateResp.getBody().getEscalationId();
        assertThat(escalateResp.getBody().getStatus()).isEqualTo("PENDING");

        // 2) Director ra quyết định qua API thật -- dùng JWT khác (role DIRECTOR).
        DirectorDecisionRequest decisionReq = new DirectorDecisionRequest();
        decisionReq.setDecisionText("Đồng ý giảm 30% tải cho nhân viên, chuyển task sang team khác");

        ResponseEntity<EscalationDto> decisionResp = rest.exchange(
            "/api/escalations/" + escalationId + "/decision", HttpMethod.POST,
            new HttpEntity<>(decisionReq, authHeaders(directorToken)), EscalationDto.class);

        assertThat(decisionResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(decisionResp.getBody().getStatus()).isEqualTo("DECIDED");

        // 3) RM thực thi quyết định qua API thật -- đóng cả EscalationCase lẫn
        // ConflictCase gốc, xác nhận đúng trạng thái PascalCase "Closed" ở
        // ConflictCase (khác UPPERCASE "CLOSED" dùng ở ConflictService thường).
        ImplementRequest implementReq = new ImplementRequest();
        implementReq.setImplementationNotes("Đã điều chỉnh phân bổ, chuyển 2 task sang nhân viên khác");

        ResponseEntity<EscalationDto> implementResp = rest.exchange(
            "/api/escalations/" + escalationId + "/implement", HttpMethod.POST,
            new HttpEntity<>(implementReq, authHeaders(rmToken)), EscalationDto.class);

        assertThat(implementResp.getStatusCode()).isEqualTo(HttpStatus.OK);
        assertThat(implementResp.getBody().getStatus()).isEqualTo("CLOSED");

        // 4) Xác nhận trực tiếp trong DB: ConflictCase gốc phải chuyển "Closed".
        ConflictCase reloaded = conflictRepo.findById(conflictCaseId).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo("Closed");
    }

    @Test
    void directorEndpoint_rejectsResourceManagerRole() {
        // RM (không phải Director) cố gọi endpoint chỉ dành cho Director -> 403.
        DirectorDecisionRequest req = new DirectorDecisionRequest();
        req.setDecisionText("RM không được phép làm việc này");

        ResponseEntity<String> resp = rest.exchange(
            "/api/escalations/999999/decision", HttpMethod.POST,
            new HttpEntity<>(req, authHeaders(rmToken)), String.class);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.FORBIDDEN);
    }
}
