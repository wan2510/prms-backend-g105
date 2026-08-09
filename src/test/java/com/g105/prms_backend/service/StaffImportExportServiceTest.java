package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.crypto.password.PasswordEncoder;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.hr.StaffImportResultDto;
import com.g105.prms_backend.model.entity.ImportBatch;
import com.g105.prms_backend.model.entity.JobLevel;
import com.g105.prms_backend.model.entity.JobPosition;
import com.g105.prms_backend.model.entity.Role;
import com.g105.prms_backend.model.entity.Skillset;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.Team;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.ImportBatchRepository;
import com.g105.prms_backend.repository.JobLevelRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
import com.g105.prms_backend.repository.RoleRepository;
import com.g105.prms_backend.repository.SkillsetRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.TeamRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

/**
 * Unit test cho {@link StaffImportExportService} — UC-13/UC-14. Đây là
 * service phức tạp nhất trong toàn bộ codebase (501 dòng, tự viết parser
 * CSV/XLSX tay). Test dùng {@link MockMultipartFile} với nội dung CSV thật
 * (không mock việc parse) để đảm bảo parser + validate hoạt động đúng cùng
 * nhau, đúng với input thật FE gửi lên.
 *
 * <p>Header CSV (TEMPLATE_COLUMNS): employee_code, full_name, email,
 * username, phone, team, job_position, job_level, skills, contract_type,
 * start_date.
 */
@ExtendWith(MockitoExtension.class)
class StaffImportExportServiceTest {

    @Mock private StaffMemberRepository staffRepo;
    @Mock private UserAccountRepository userRepo;
    @Mock private TeamRepository teamRepo;
    @Mock private RoleRepository roleRepo;
    @Mock private JobPositionRepository jobPositionRepo;
    @Mock private JobLevelRepository jobLevelRepo;
    @Mock private SkillsetRepository skillsetRepo;
    @Mock private ImportBatchRepository importBatchRepo;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private CurrentUserService currentUser;
    @Mock private AuditService audit;

    private StaffImportExportService service;

    private static final String HEADER =
        "employee_code,full_name,email,username,phone,team,job_position,job_level,skills,contract_type,start_date\n";

    @BeforeEach
    void setUp() {
        service = new StaffImportExportService(staffRepo, userRepo, teamRepo, roleRepo,
            jobPositionRepo, jobLevelRepo, skillsetRepo, importBatchRepo, passwordEncoder, currentUser, audit);
        lenient().when(currentUser.getAccount()).thenReturn(UserAccount.builder().userId(1).username("hr1").build());
        // Mọi lần chạy thật (dryRun=false) đều chạm tới importBatchRepo.save(...) ở
        // cuối importStaff() để ghi ImportBatch — không riêng gì test kiểm tra
        // ImportBatch cụ thể. Không stub sẽ trả về null mặc định -> NPE ở
        // batch.getBatchId() dù bài test đang muốn kiểm tra logic khác hoàn toàn.
        lenient().when(importBatchRepo.save(any(ImportBatch.class))).thenAnswer(inv -> {
            ImportBatch b = inv.getArgument(0);
            b.setBatchId(1L);
            return b;
        });
    }

    private MockMultipartFile csvFile(String content) {
        return new MockMultipartFile("file", "staff.csv", "text/csv",
            content.getBytes(StandardCharsets.UTF_8));
    }

    private String validRow(String code) {
        return code + ",Nguyen Van A,a@company.com,,0900000000,,,,,,"
            + LocalDate.now().minusDays(1) + "\n";
    }

    @Nested
    class FileFormatValidation {

        @Test
        void whenUnsupportedExtension_throwsBadRequest() {
            MockMultipartFile file = new MockMultipartFile("file", "staff.txt", "text/plain", "x".getBytes());

            assertThatThrownBy(() -> service.importStaff(file, true))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenNoDataRows_throwsBadRequest() {
            MockMultipartFile file = csvFile(HEADER); // chỉ có header, không có dòng dữ liệu

            assertThatThrownBy(() -> service.importStaff(file, true))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }
    }

    @Nested
    class RowValidation {

        @Test
        void whenEmployeeCodeBlank_collectsRowError() {
            String csv = HEADER + ",Nguyen Van A,a@company.com,,,,,,,,"
                + LocalDate.now() + "\n";
            MockMultipartFile file = csvFile(csv);

            StaffImportResultDto result = service.importStaff(file, true);

            assertThat(result.getFailedCount()).isEqualTo(1);
            assertThat(result.getErrors().get(0).getError()).contains("Employee Code là bắt buộc");
        }

        @Test
        void whenEmailInvalid_collectsRowError() {
            String csv = HEADER + "EMP001,Nguyen Van A,not-an-email,,,,,,,,"
                + LocalDate.now() + "\n";
            MockMultipartFile file = csvFile(csv);

            StaffImportResultDto result = service.importStaff(file, true);

            assertThat(result.getErrors().get(0).getError()).contains("Email không hợp lệ");
        }

        @Test
        void whenStartDateInFuture_collectsRowError() {
            String csv = HEADER + "EMP001,Nguyen Van A,a@company.com,,,,,,,,"
                + LocalDate.now().plusDays(5) + "\n";
            MockMultipartFile file = csvFile(csv);

            StaffImportResultDto result = service.importStaff(file, true);

            assertThat(result.getErrors().get(0).getError()).contains("Start Date không được sau ngày hôm nay");
        }

        @Test
        void whenStartDateWrongFormat_collectsRowError() {
            String csv = HEADER + "EMP001,Nguyen Van A,a@company.com,,,,,,,,31/12/2026\n";
            MockMultipartFile file = csvFile(csv);

            StaffImportResultDto result = service.importStaff(file, true);

            assertThat(result.getErrors().get(0).getError()).contains("yyyy-MM-dd");
        }

        @Test
        void whenContractTypeInvalid_collectsRowError() {
            String csv = HEADER + "EMP001,Nguyen Van A,a@company.com,,,,,,,Wrong,"
                + LocalDate.now().minusDays(1) + "\n";
            MockMultipartFile file = csvFile(csv);

            StaffImportResultDto result = service.importStaff(file, true);

            assertThat(result.getErrors().get(0).getError()).contains("contract_type không hợp lệ");
        }

        @Test
        void whenUnknownJobPosition_collectsRowError() {
            when(jobPositionRepo.findByActiveTrueOrderByName()).thenReturn(Collections.emptyList());
            String csv = HEADER + "EMP001,Nguyen Van A,a@company.com,,,,BogusPosition,,,,"
                + LocalDate.now().minusDays(1) + "\n";
            MockMultipartFile file = csvFile(csv);

            StaffImportResultDto result = service.importStaff(file, true);

            assertThat(result.getErrors().get(0).getError()).contains("job_position: BogusPosition");
        }

        @Test
        void whenUnknownSkill_collectsRowError() {
            when(skillsetRepo.findByActiveTrueOrderByName()).thenReturn(Collections.emptyList());
            String csv = HEADER + "EMP001,Nguyen Van A,a@company.com,,,,,,BogusSkill,,"
                + LocalDate.now().minusDays(1) + "\n";
            MockMultipartFile file = csvFile(csv);

            StaffImportResultDto result = service.importStaff(file, true);

            assertThat(result.getErrors().get(0).getError()).contains("skill: BogusSkill");
        }
    }

    @Nested
    class UniquenessWithinFile {

        @Test
        void duplicateEmployeeCodeInSameFile_secondRowFails() {
            String csv = HEADER + validRow("EMP001") + validRow("EMP001").replace("a@company.com", "b@company.com");
            MockMultipartFile file = csvFile(csv);

            StaffImportResultDto result = service.importStaff(file, true);

            assertThat(result.getFailedCount()).isEqualTo(1);
            assertThat(result.getErrors().get(0).getError()).contains("Employee Code bị trùng");
        }

        @Test
        void duplicateEmailInSameFile_secondRowFails() {
            String row1 = "EMP001,A,dup@company.com,,,,,,,," + LocalDate.now().minusDays(1) + "\n";
            String row2 = "EMP002,B,dup@company.com,,,,,,,," + LocalDate.now().minusDays(1) + "\n";
            MockMultipartFile file = csvFile(HEADER + row1 + row2);

            StaffImportResultDto result = service.importStaff(file, true);

            assertThat(result.getFailedCount()).isEqualTo(1);
            assertThat(result.getErrors().get(0).getError()).contains("Email bị trùng");
        }
    }

    @Nested
    class DryRunVsReal {

        @Test
        void dryRun_doesNotSaveAnythingOrCreateBatch() {
            MockMultipartFile file = csvFile(HEADER + validRow("EMP001"));

            StaffImportResultDto result = service.importStaff(file, true);

            assertThat(result.isDryRun()).isTrue();
            assertThat(result.getImportBatchId()).isNull();
            verify(staffRepo, never()).save(any());
            verify(userRepo, never()).save(any());
            verify(importBatchRepo, never()).save(any());
        }

        @Test
        void dryRun_reportsCreatedWhenEmployeeCodeNotExisting() {
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001")).thenReturn(Optional.empty());
            when(userRepo.findByEmailAndDeletedFalse(any())).thenReturn(Optional.empty());
            MockMultipartFile file = csvFile(HEADER + validRow("EMP001"));

            StaffImportResultDto result = service.importStaff(file, true);

            assertThat(result.getCreatedCount()).isEqualTo(1);
            assertThat(result.getUpdatedCount()).isZero();
        }

        @Test
        void dryRun_reportsUpdatedWhenEmployeeCodeExists() {
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001"))
                .thenReturn(Optional.of(StaffMember.builder().staffId(1).build()));
            when(userRepo.findByEmailAndDeletedFalse(any())).thenReturn(Optional.empty());
            MockMultipartFile file = csvFile(HEADER + validRow("EMP001"));

            StaffImportResultDto result = service.importStaff(file, true);

            assertThat(result.getUpdatedCount()).isEqualTo(1);
            assertThat(result.getCreatedCount()).isZero();
        }

        @Test
        void realRun_createsImportBatchWithCorrectCounts() {
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001")).thenReturn(Optional.empty());
            when(userRepo.findByEmailAndDeletedFalse(any())).thenReturn(Optional.empty());
            when(userRepo.findByUsernameAndDeletedFalse(any())).thenReturn(Optional.empty());
            when(roleRepo.findByCode("STAFF")).thenReturn(Optional.of(Role.builder().roleId(1).code("STAFF").build()));
            when(staffRepo.save(any(StaffMember.class))).thenAnswer(inv -> inv.getArgument(0));
            when(passwordEncoder.encode(any())).thenReturn("hashed");
            when(importBatchRepo.save(any(ImportBatch.class))).thenAnswer(inv -> {
                ImportBatch b = inv.getArgument(0);
                b.setBatchId(1L);
                return b;
            });

            MockMultipartFile file = csvFile(HEADER + validRow("EMP001"));

            StaffImportResultDto result = service.importStaff(file, false);

            assertThat(result.getImportBatchId()).isEqualTo(1L);
            verify(staffRepo).save(any(StaffMember.class));
            verify(userRepo).save(any(UserAccount.class));
        }
    }

    @Nested
    class CreateNewStaff {

        @Test
        void whenUsernameBlank_derivesFromEmailLocalPart() {
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001")).thenReturn(Optional.empty());
            when(userRepo.findByEmailAndDeletedFalse(any())).thenReturn(Optional.empty());
            when(userRepo.findByUsernameAndDeletedFalse("a")).thenReturn(Optional.empty());
            when(roleRepo.findByCode("STAFF")).thenReturn(Optional.of(Role.builder().roleId(1).code("STAFF").build()));
            when(staffRepo.save(any(StaffMember.class))).thenAnswer(inv -> inv.getArgument(0));
            when(passwordEncoder.encode(any())).thenReturn("hashed");

            MockMultipartFile file = csvFile(HEADER + validRow("EMP001")); // email a@company.com, username trống

            service.importStaff(file, false);

            var captor = org.mockito.ArgumentCaptor.forClass(UserAccount.class);
            verify(userRepo).save(captor.capture());
            assertThat(captor.getValue().getUsername()).isEqualTo("a");
        }

        @Test
        void whenUsernameAlreadyTaken_collectsRowError() {
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001")).thenReturn(Optional.empty());
            when(userRepo.findByEmailAndDeletedFalse(any())).thenReturn(Optional.empty());
            when(userRepo.findByUsernameAndDeletedFalse("a")).thenReturn(
                Optional.of(UserAccount.builder().userId(999).build()));

            MockMultipartFile file = csvFile(HEADER + validRow("EMP001"));

            StaffImportResultDto result = service.importStaff(file, false);

            assertThat(result.getFailedCount()).isEqualTo(1);
            assertThat(result.getErrors().get(0).getError()).contains("Username đã tồn tại");
            verify(staffRepo, never()).save(any());
        }

        @Test
        void whenEmailUsedByDifferentStaff_collectsRowError() {
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001")).thenReturn(Optional.empty());
            UserAccount otherOwner = UserAccount.builder().userId(999)
                .staff(StaffMember.builder().staffId(555).build()).build();
            when(userRepo.findByEmailAndDeletedFalse("a@company.com")).thenReturn(Optional.of(otherOwner));

            MockMultipartFile file = csvFile(HEADER + validRow("EMP001"));

            StaffImportResultDto result = service.importStaff(file, false);

            assertThat(result.getErrors().get(0).getError()).contains("Email đã được sử dụng bởi nhân viên khác");
        }
    }

    @Nested
    class UpdateExistingStaff {

        @Test
        void whenSkillsProvided_replacesEntireSkillSet() {
            StaffMember existing = StaffMember.builder().staffId(1).employeeCode("EMP001")
                .skills(new java.util.HashSet<>(java.util.Set.of(
                    Skillset.builder().skillsetId(99).name("Old Skill").active(true).build())))
                .build();
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001")).thenReturn(Optional.of(existing));
            when(userRepo.findByEmailAndDeletedFalse(any())).thenReturn(Optional.empty());
            Skillset newSkill = Skillset.builder().skillsetId(1).name("Java").active(true).build();
            when(skillsetRepo.findByActiveTrueOrderByName()).thenReturn(List.of(newSkill));
            when(staffRepo.save(any(StaffMember.class))).thenAnswer(inv -> inv.getArgument(0));
            when(userRepo.findByStaff_StaffIdAndDeletedFalse(1)).thenReturn(Optional.empty());

            String row = "EMP001,Nguyen Van A,a@company.com,,,,,,Java,,"
                + LocalDate.now().minusDays(1) + "\n";
            MockMultipartFile file = csvFile(HEADER + row);

            service.importStaff(file, false);

            assertThat(existing.getSkills()).containsExactly(newSkill);
        }

        @Test
        void whenPhoneBlank_keepsExistingPhone() {
            StaffMember existing = StaffMember.builder().staffId(1).employeeCode("EMP001")
                .phone("0911111111").skills(new java.util.HashSet<>()).build();
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001")).thenReturn(Optional.of(existing));
            when(userRepo.findByEmailAndDeletedFalse(any())).thenReturn(Optional.empty());
            when(staffRepo.save(any(StaffMember.class))).thenAnswer(inv -> inv.getArgument(0));
            when(userRepo.findByStaff_StaffIdAndDeletedFalse(1)).thenReturn(Optional.empty());

            String row = "EMP001,Nguyen Van A,a@company.com,,,,,,,," // phone trống ở cột thứ 5 (index 4)
                + LocalDate.now().minusDays(1) + "\n";
            MockMultipartFile file = csvFile(HEADER + row);

            service.importStaff(file, false);

            assertThat(existing.getPhone()).isEqualTo("0911111111"); // giữ nguyên
        }

        @Test
        void whenLinkedAccountEmailDiffers_updatesAccountEmail() {
            StaffMember existing = StaffMember.builder().staffId(1).employeeCode("EMP001")
                .skills(new java.util.HashSet<>()).build();
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001")).thenReturn(Optional.of(existing));
            when(userRepo.findByEmailAndDeletedFalse("new@company.com")).thenReturn(Optional.empty());
            when(staffRepo.save(any(StaffMember.class))).thenAnswer(inv -> inv.getArgument(0));
            UserAccount linkedAccount = UserAccount.builder().userId(1).email("old@company.com").build();
            when(userRepo.findByStaff_StaffIdAndDeletedFalse(1)).thenReturn(Optional.of(linkedAccount));
            when(userRepo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            String row = "EMP001,Nguyen Van A,new@company.com,,,,,,,,"
                + LocalDate.now().minusDays(1) + "\n";
            MockMultipartFile file = csvFile(HEADER + row);

            service.importStaff(file, false);

            assertThat(linkedAccount.getEmail()).isEqualTo("new@company.com");
        }
    }

    @Nested
    class ExportNewStaffAccounts {

        @Test
        void whenDatesMissing_throwsBadRequest() {
            assertThatThrownBy(() -> service.exportNewStaffAccounts(null, LocalDate.now(), "csv"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenNoAccountsInPeriod_throwsNotFound() {
            when(userRepo.findCreatedBetween(any(), any())).thenReturn(Collections.emptyList());

            assertThatThrownBy(() -> service.exportNewStaffAccounts(
                LocalDate.now().minusDays(7), LocalDate.now(), "csv"))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void whenAccountsExist_returnsNonEmptyFile() {
            UserAccount acc = UserAccount.builder().userId(1).username("a").email("a@company.com")
                .staff(StaffMember.builder().staffId(1).fullName("A").employeeCode("EMP001").build())
                .status("ACTIVE").build();
            when(userRepo.findCreatedBetween(any(), any())).thenReturn(List.of(acc));

            byte[] result = service.exportNewStaffAccounts(
                LocalDate.now().minusDays(7), LocalDate.now(), "csv");

            assertThat(result).isNotEmpty();
        }
    }

    @Nested
    class ImportTemplate {

        @Test
        void returnsNonEmptyCsv() {
            byte[] result = service.importTemplate();

            assertThat(result).isNotEmpty();
            assertThat(new String(result, StandardCharsets.UTF_8)).contains("employee_code");
        }
    }
}
