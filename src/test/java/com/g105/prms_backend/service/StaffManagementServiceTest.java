package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import org.springframework.security.crypto.password.PasswordEncoder;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.hr.CreateStaffRequest;
import com.g105.prms_backend.model.dto.hr.StaffMemberDto;
import com.g105.prms_backend.model.dto.hr.UpdateStaffRequest;
import com.g105.prms_backend.model.entity.Assignment;
import com.g105.prms_backend.model.entity.JobLevel;
import com.g105.prms_backend.model.entity.JobPosition;
import com.g105.prms_backend.model.entity.Role;
import com.g105.prms_backend.model.entity.Skillset;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.JobLevelRepository;
import com.g105.prms_backend.repository.JobPositionRepository;
import com.g105.prms_backend.repository.RoleRepository;
import com.g105.prms_backend.repository.SkillsetRepository;
import com.g105.prms_backend.repository.StaffMemberRepository;
import com.g105.prms_backend.repository.TeamRepository;
import com.g105.prms_backend.repository.UserAccountRepository;
import com.g105.prms_backend.util.HrStatus;

/**
 * Unit test cho {@link StaffManagementService} — HR tạo/sửa hồ sơ nhân sự.
 * Trọng tâm: các helper resolve* (chặn kỹ năng/vị trí/level không active),
 * kiểm tra trùng employeeCode/email/username, và cascade huỷ assignment
 * tương lai khi vô hiệu hoá (cùng pattern AccountAdminService.toggleActive).
 */
@ExtendWith(MockitoExtension.class)
class StaffManagementServiceTest {

    @Mock private StaffMemberRepository staffRepo;
    @Mock private UserAccountRepository userRepo;
    @Mock private TeamRepository teamRepo;
    @Mock private RoleRepository roleRepo;
    @Mock private AssignmentRepository assignmentRepo;
    @Mock private JobPositionRepository jobPositionRepo;
    @Mock private JobLevelRepository jobLevelRepo;
    @Mock private SkillsetRepository skillsetRepo;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private CurrentUserService currentUser;
    @Mock private AuditService audit;

    private StaffManagementService service;

    @BeforeEach
    void setUp() {
        service = new StaffManagementService(staffRepo, userRepo, teamRepo, roleRepo,
            assignmentRepo, jobPositionRepo, jobLevelRepo, skillsetRepo, passwordEncoder, currentUser, audit);
    }

    private JobPosition activePosition() {
        return JobPosition.builder().jobPositionId(1).name("Dev").active(true).build();
    }

    private JobLevel activeLevel() {
        return JobLevel.builder().jobLevelId(1).name("Senior").active(true).build();
    }

    private Skillset activeSkill() {
        return Skillset.builder().skillsetId(1).name("Java").active(true).build();
    }

    private Role staffRole() {
        return Role.builder().roleId(1).code("STAFF").build();
    }

    private CreateStaffRequest validCreateReq() {
        CreateStaffRequest req = new CreateStaffRequest();
        req.setEmployeeCode("EMP001");
        req.setFullName("Nguyen Van A");
        req.setEmail("a@company.com");
        req.setUsername("nguyenvana");
        req.setJobPositionId(1);
        req.setJobLevelId(1);
        req.setSkillIds(List.of(1));
        req.setStartDate(LocalDate.of(2026, 1, 1));
        req.setSystemRole("STAFF");
        return req;
    }

    @Nested
    class Create {

        @Test
        void whenEmployeeCodeAlreadyUsed_throwsConflict() {
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001"))
                .thenReturn(Optional.of(StaffMember.builder().staffId(99).build()));

            assertThatThrownBy(() -> service.create(validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(staffRepo, never()).save(any());
        }

        @Test
        void whenUsernameAlreadyUsed_throwsConflict() {
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001")).thenReturn(Optional.empty());
            when(userRepo.findByUsernameAndDeletedFalse("nguyenvana"))
                .thenReturn(Optional.of(UserAccount.builder().userId(99).build()));

            assertThatThrownBy(() -> service.create(validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);
        }

        @Test
        void whenEndDateBeforeStartDate_throwsBadRequest() {
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001")).thenReturn(Optional.empty());
            when(userRepo.findByUsernameAndDeletedFalse("nguyenvana")).thenReturn(Optional.empty());
            when(userRepo.findByEmailAndDeletedFalse("a@company.com")).thenReturn(Optional.empty());

            CreateStaffRequest req = validCreateReq();
            req.setStartDate(LocalDate.of(2026, 6, 1));
            req.setEndDate(LocalDate.of(2026, 1, 1));

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenSkillIdsEmpty_throwsBadRequest() {
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001")).thenReturn(Optional.empty());
            when(userRepo.findByUsernameAndDeletedFalse("nguyenvana")).thenReturn(Optional.empty());
            when(userRepo.findByEmailAndDeletedFalse("a@company.com")).thenReturn(Optional.empty());
            lenient().when(jobPositionRepo.findById(1)).thenReturn(Optional.of(activePosition()));
            lenient().when(jobLevelRepo.findById(1)).thenReturn(Optional.of(activeLevel()));

            CreateStaffRequest req = validCreateReq();
            req.setSkillIds(Collections.emptyList());
            req.setTeamId(null); // để không phải mock teamRepo lằng nhằng

            assertThatThrownBy(() -> service.create(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenSkillInactive_throwsBadRequest() {
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001")).thenReturn(Optional.empty());
            when(userRepo.findByUsernameAndDeletedFalse("nguyenvana")).thenReturn(Optional.empty());
            when(userRepo.findByEmailAndDeletedFalse("a@company.com")).thenReturn(Optional.empty());
            when(jobPositionRepo.findById(1)).thenReturn(Optional.of(activePosition()));
            when(jobLevelRepo.findById(1)).thenReturn(Optional.of(activeLevel()));
            Skillset inactiveSkill = Skillset.builder().skillsetId(1).name("Java").active(false).build();
            when(skillsetRepo.findAllById(List.of(1))).thenReturn(List.of(inactiveSkill));

            assertThatThrownBy(() -> service.create(validCreateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenValid_createsStaffAndAccountWithTemporaryPassword() {
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001")).thenReturn(Optional.empty());
            when(userRepo.findByUsernameAndDeletedFalse("nguyenvana")).thenReturn(Optional.empty());
            when(userRepo.findByEmailAndDeletedFalse("a@company.com")).thenReturn(Optional.empty());
            when(jobPositionRepo.findById(1)).thenReturn(Optional.of(activePosition()));
            when(jobLevelRepo.findById(1)).thenReturn(Optional.of(activeLevel()));
            when(skillsetRepo.findAllById(List.of(1))).thenReturn(List.of(activeSkill()));
            when(roleRepo.findByCode("STAFF")).thenReturn(Optional.of(staffRole()));
            when(passwordEncoder.encode(any())).thenReturn("hashed-temp");
            when(staffRepo.save(any(StaffMember.class))).thenAnswer(inv -> {
                StaffMember s = inv.getArgument(0);
                s.setStaffId(10);
                return s;
            });
            when(userRepo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));
            // toDto() gọi findAccountByStaffId -> stub trả rỗng cho gọn (không quan trọng ở test này)
            when(userRepo.findByStaff_StaffIdAndDeletedFalse(10)).thenReturn(Optional.empty());

            StaffMemberDto dto = service.create(validCreateReq());

            assertThat(dto.getId()).isEqualTo(10);
            assertThat(dto.getTemporaryPassword()).isNotBlank();
            assertThat(dto.getStatus()).isEqualTo("active");
        }
    }

    @Nested
    class Update {

        private StaffMember existingStaff() {
            return StaffMember.builder()
                .staffId(10).employeeCode("EMP001").fullName("Cũ")
                .skills(new java.util.HashSet<>()).build();
        }

        private UpdateStaffRequest validUpdateReq() {
            UpdateStaffRequest req = new UpdateStaffRequest();
            req.setEmployeeCode("EMP001");
            req.setFullName("Nguyen Van A Updated");
            req.setEmail("a@company.com");
            req.setJobPositionId(1);
            req.setJobLevelId(1);
            req.setSkillIds(List.of(1));
            req.setStartDate(LocalDate.of(2026, 1, 1));
            req.setSystemRole("STAFF");
            return req;
        }

        @Test
        void whenNoLinkedAccount_throwsNotFound() {
            when(staffRepo.findById(10)).thenReturn(Optional.of(existingStaff()));
            when(userRepo.findByStaff_StaffIdAndDeletedFalse(10)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.update(10, validUpdateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void whenEmailUnchanged_skipsDuplicateCheck() {
            UserAccount acc = UserAccount.builder().userId(1).email("a@company.com").build();
            when(staffRepo.findById(10)).thenReturn(Optional.of(existingStaff()));
            when(userRepo.findByStaff_StaffIdAndDeletedFalse(10)).thenReturn(Optional.of(acc));
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001")).thenReturn(Optional.empty());
            when(jobPositionRepo.findById(1)).thenReturn(Optional.of(activePosition()));
            when(jobLevelRepo.findById(1)).thenReturn(Optional.of(activeLevel()));
            when(skillsetRepo.findAllById(List.of(1))).thenReturn(List.of(activeSkill()));
            when(roleRepo.findByCode("STAFF")).thenReturn(Optional.of(staffRole()));
            when(staffRepo.save(any(StaffMember.class))).thenAnswer(inv -> inv.getArgument(0));
            when(userRepo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            service.update(10, validUpdateReq());

            verify(userRepo, never()).findByEmailAndDeletedFalse(any());
        }

        @Test
        void whenNewEmailAlreadyUsed_throwsConflict() {
            UserAccount acc = UserAccount.builder().userId(1).email("old@company.com").build();
            when(staffRepo.findById(10)).thenReturn(Optional.of(existingStaff()));
            when(userRepo.findByStaff_StaffIdAndDeletedFalse(10)).thenReturn(Optional.of(acc));
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001")).thenReturn(Optional.empty());
            when(userRepo.findByEmailAndDeletedFalse("a@company.com"))
                .thenReturn(Optional.of(UserAccount.builder().userId(999).build()));

            assertThatThrownBy(() -> service.update(10, validUpdateReq()))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(staffRepo, never()).save(any());
        }

        @Test
        void whenValid_replacesSkillsSetEntirely() {
            StaffMember existing = existingStaff();
            existing.getSkills().add(Skillset.builder().skillsetId(99).name("Old Skill").active(true).build());
            UserAccount acc = UserAccount.builder().userId(1).email("a@company.com").build();
            when(staffRepo.findById(10)).thenReturn(Optional.of(existing));
            when(userRepo.findByStaff_StaffIdAndDeletedFalse(10)).thenReturn(Optional.of(acc));
            when(staffRepo.findByEmployeeCodeIgnoreCaseAndDeletedFalse("EMP001")).thenReturn(Optional.empty());
            when(jobPositionRepo.findById(1)).thenReturn(Optional.of(activePosition()));
            when(jobLevelRepo.findById(1)).thenReturn(Optional.of(activeLevel()));
            Skillset newSkill = activeSkill();
            when(skillsetRepo.findAllById(List.of(1))).thenReturn(List.of(newSkill));
            when(roleRepo.findByCode("STAFF")).thenReturn(Optional.of(staffRole()));
            when(staffRepo.save(any(StaffMember.class))).thenAnswer(inv -> inv.getArgument(0));
            when(userRepo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            StaffMemberDto dto = service.update(10, validUpdateReq());

            assertThat(dto.getSkillIds()).containsExactly(1);
        }
    }

    @Nested
    class ToggleStatus {

        @Test
        void whenNotFound_throwsNotFound() {
            when(staffRepo.findById(10)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.toggleStatus(10))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void whenActive_deactivatesAndCascadesCancelAssignments() {
            StaffMember staff = StaffMember.builder().staffId(10).status(HrStatus.STAFF_ACTIVE).build();
            when(staffRepo.findById(10)).thenReturn(Optional.of(staff));
            when(staffRepo.save(any(StaffMember.class))).thenAnswer(inv -> inv.getArgument(0));
            UserAccount acc = UserAccount.builder().userId(1).status("ACTIVE").role(staffRole()).build();
            when(userRepo.findByStaff_StaffIdAndDeletedFalse(10)).thenReturn(Optional.of(acc));
            when(userRepo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            Assignment future = Assignment.builder().assignmentId(1L).status("Confirmed").build();
            when(assignmentRepo.findFutureActiveByStaff(10)).thenReturn(List.of(future));

            StaffMemberDto dto = service.toggleStatus(10);

            assertThat(dto.getStatus()).isEqualTo("inactive");
            assertThat(acc.getStatus()).isEqualTo("DISABLED");
            assertThat(future.getStatus()).isEqualTo("Cancelled");
            verify(assignmentRepo).saveAll(List.of(future));
        }

        @Test
        void whenTerminated_reactivatesWithoutTouchingAssignments() {
            StaffMember staff = StaffMember.builder().staffId(10).status(HrStatus.STAFF_TERMINATED).build();
            when(staffRepo.findById(10)).thenReturn(Optional.of(staff));
            when(staffRepo.save(any(StaffMember.class))).thenAnswer(inv -> inv.getArgument(0));
            when(userRepo.findByStaff_StaffIdAndDeletedFalse(10)).thenReturn(Optional.empty());

            StaffMemberDto dto = service.toggleStatus(10);

            assertThat(dto.getStatus()).isEqualTo("active");
            verify(assignmentRepo, never()).findFutureActiveByStaff(any());
        }

        @Test
        void whenNoLinkedAccount_stillDeactivatesStaffOnly() {
            StaffMember staff = StaffMember.builder().staffId(10).status(HrStatus.STAFF_ACTIVE).build();
            when(staffRepo.findById(10)).thenReturn(Optional.of(staff));
            when(staffRepo.save(any(StaffMember.class))).thenAnswer(inv -> inv.getArgument(0));
            when(userRepo.findByStaff_StaffIdAndDeletedFalse(10)).thenReturn(Optional.empty());
            when(assignmentRepo.findFutureActiveByStaff(10)).thenReturn(Collections.emptyList());

            service.toggleStatus(10);

            verify(userRepo, never()).save(any());
        }
    }

    @Nested
    class ListingAndDetail {

        @Test
        void options_onlyIncludesActiveStaff() {
            StaffMember active = StaffMember.builder().staffId(1).fullName("A")
                .status(HrStatus.STAFF_ACTIVE).build();
            StaffMember terminated = StaffMember.builder().staffId(2).fullName("B")
                .status(HrStatus.STAFF_TERMINATED).build();
            when(staffRepo.findByDeletedFalse()).thenReturn(List.of(active, terminated));

            var result = service.options();

            assertThat(result).hasSize(1);
            assertThat(result.get(0).getId()).isEqualTo(1);
        }

        @Test
        void detail_whenNotFound_throwsNotFound() {
            when(staffRepo.findById(10)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.detail(10))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void detail_whenDeleted_throwsNotFound() {
            when(staffRepo.findById(10)).thenReturn(Optional.of(
                StaffMember.builder().staffId(10).deleted(true).build()));

            assertThatThrownBy(() -> service.detail(10))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }
    }
}
