package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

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
import com.g105.prms_backend.model.dto.admin.AccountDto;
import com.g105.prms_backend.model.dto.admin.UpdateAccountRequest;
import com.g105.prms_backend.model.entity.Assignment;
import com.g105.prms_backend.model.entity.Role;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.RoleRepository;
import com.g105.prms_backend.repository.UserAccountRepository;
import com.g105.prms_backend.util.HrStatus;

/**
 * Unit test cho {@link AccountAdminService} — tập trung vào 2 business rule
 * quan trọng nhất: KHÔNG được tự khoá/vô hiệu hoá chính mình, và KHÔNG được
 * gỡ Admin ACTIVE cuối cùng của hệ thống (dù qua đường đổi role, khoá, hay
 * vô hiệu hoá — cả 3 đường đều phải bị chặn như nhau).
 */
@ExtendWith(MockitoExtension.class)
class AccountAdminServiceTest {

    @Mock private UserAccountRepository userRepo;
    @Mock private RoleRepository roleRepo;
    @Mock private AssignmentRepository assignmentRepo;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private CurrentUserService currentUser;
    @Mock private AuditService audit;

    private AccountAdminService service;

    private static final Integer ADMIN_ACTOR_ID = 1;
    private static final Integer TARGET_ID = 2;

    @BeforeEach
    void setUp() {
        service = new AccountAdminService(userRepo, roleRepo, assignmentRepo, passwordEncoder, currentUser, audit);
    }

    private UserAccount actorAdmin() {
        return UserAccount.builder().userId(ADMIN_ACTOR_ID).username("admin1").build();
    }

    private UserAccount target(String roleCode, String status) {
        Role role = Role.builder().roleId(1).code(roleCode).name(roleCode).build();
        return UserAccount.builder()
            .userId(TARGET_ID).username("target1").role(role).status(status).deleted(false)
            .build();
    }

    @Nested
    class UpdateRole {

        @Test
        void whenAccountNotFound_throwsNotFound() {
            when(userRepo.findById(TARGET_ID)).thenReturn(Optional.empty());

            UpdateAccountRequest req = new UpdateAccountRequest();
            req.setRoleCode("STAFF");

            assertThatThrownBy(() -> service.updateRole(TARGET_ID, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void whenRoleCodeInvalid_throwsBadRequest() {
            when(userRepo.findById(TARGET_ID)).thenReturn(Optional.of(target("STAFF", "ACTIVE")));
            when(roleRepo.findByCode("BOGUS")).thenReturn(Optional.empty());

            UpdateAccountRequest req = new UpdateAccountRequest();
            req.setRoleCode("BOGUS");

            assertThatThrownBy(() -> service.updateRole(TARGET_ID, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenDemotingLastActiveAdmin_throwsBadRequest() {
            when(userRepo.findById(TARGET_ID)).thenReturn(Optional.of(target("ADMIN", "ACTIVE")));
            when(roleRepo.findByCode("STAFF")).thenReturn(Optional.of(
                Role.builder().roleId(2).code("STAFF").build()));
            when(userRepo.countByRole_CodeAndStatusAndDeletedFalse("ADMIN", "ACTIVE")).thenReturn(1L);

            UpdateAccountRequest req = new UpdateAccountRequest();
            req.setRoleCode("STAFF");

            assertThatThrownBy(() -> service.updateRole(TARGET_ID, req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(userRepo, never()).save(any());
        }

        @Test
        void whenDemotingAdminButOthersRemain_succeeds() {
            when(userRepo.findById(TARGET_ID)).thenReturn(Optional.of(target("ADMIN", "ACTIVE")));
            when(roleRepo.findByCode("STAFF")).thenReturn(Optional.of(
                Role.builder().roleId(2).code("STAFF").name("Staff").build()));
            when(userRepo.countByRole_CodeAndStatusAndDeletedFalse("ADMIN", "ACTIVE")).thenReturn(2L);
            when(currentUser.getAccount()).thenReturn(actorAdmin());
            when(userRepo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            AccountDto dto = service.updateRole(TARGET_ID, updateRoleReq("STAFF"));

            assertThat(dto.getRoleCode()).isEqualTo("STAFF");
        }

        @Test
        void whenChangingNonAdminRole_doesNotCheckLastAdminRule() {
            when(userRepo.findById(TARGET_ID)).thenReturn(Optional.of(target("STAFF", "ACTIVE")));
            when(roleRepo.findByCode("TEAM_LEAD")).thenReturn(Optional.of(
                Role.builder().roleId(3).code("TEAM_LEAD").build()));
            when(currentUser.getAccount()).thenReturn(actorAdmin());
            when(userRepo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            service.updateRole(TARGET_ID, updateRoleReq("TEAM_LEAD"));

            verify(userRepo, never()).countByRole_CodeAndStatusAndDeletedFalse(any(), any());
        }

        private UpdateAccountRequest updateRoleReq(String roleCode) {
            UpdateAccountRequest req = new UpdateAccountRequest();
            req.setRoleCode(roleCode);
            return req;
        }
    }

    @Nested
    class Lock {

        @Test
        void whenTargetIsSelf_throwsBadRequest() {
            UserAccount self = target("STAFF", "ACTIVE");
            self.setUserId(ADMIN_ACTOR_ID); // chính actor
            when(userRepo.findById(ADMIN_ACTOR_ID)).thenReturn(Optional.of(self));
            when(currentUser.getAccount()).thenReturn(actorAdmin()); // userId cũng = ADMIN_ACTOR_ID

            assertThatThrownBy(() -> service.lock(ADMIN_ACTOR_ID))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(userRepo, never()).save(any());
        }

        @Test
        void whenAlreadyLocked_throwsBadRequest() {
            when(userRepo.findById(TARGET_ID)).thenReturn(Optional.of(target("STAFF", "LOCKED")));
            when(currentUser.getAccount()).thenReturn(actorAdmin());

            assertThatThrownBy(() -> service.lock(TARGET_ID))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenTargetIsLastActiveAdmin_throwsBadRequest() {
            when(userRepo.findById(TARGET_ID)).thenReturn(Optional.of(target("ADMIN", "ACTIVE")));
            when(currentUser.getAccount()).thenReturn(actorAdmin());
            when(userRepo.countByRole_CodeAndStatusAndDeletedFalse("ADMIN", "ACTIVE")).thenReturn(1L);

            assertThatThrownBy(() -> service.lock(TARGET_ID))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(userRepo, never()).save(any());
        }

        @Test
        void whenValid_setsLockedStatus() {
            when(userRepo.findById(TARGET_ID)).thenReturn(Optional.of(target("STAFF", "ACTIVE")));
            when(currentUser.getAccount()).thenReturn(actorAdmin());
            when(userRepo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            AccountDto dto = service.lock(TARGET_ID);

            assertThat(dto.getStatus()).isEqualTo("LOCKED");
            assertThat(dto.isLocked()).isTrue();
        }
    }

    @Nested
    class ResetPassword {

        @Test
        void whenAccountNotFound_throwsNotFound() {
            when(userRepo.findById(TARGET_ID)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.resetPassword(TARGET_ID))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void whenValid_returnsPlaintextAndResetsFailedCount() {
            UserAccount acc = target("STAFF", "ACTIVE");
            acc.setFailedLoginCount(3);
            when(userRepo.findById(TARGET_ID)).thenReturn(Optional.of(acc));
            when(passwordEncoder.encode(any())).thenReturn("hashed-temp-password");
            when(currentUser.getAccount()).thenReturn(actorAdmin());
            when(userRepo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            String plaintext = service.resetPassword(TARGET_ID);

            assertThat(plaintext).isNotBlank();
            assertThat(acc.getPasswordHash()).isEqualTo("hashed-temp-password");
            assertThat(acc.getFailedLoginCount()).isZero();
        }
    }

    @Nested
    class ToggleActive {

        @Test
        void whenTargetIsSelf_throwsBadRequest() {
            UserAccount self = target("STAFF", "ACTIVE");
            self.setUserId(ADMIN_ACTOR_ID);
            when(userRepo.findById(ADMIN_ACTOR_ID)).thenReturn(Optional.of(self));
            when(currentUser.getAccount()).thenReturn(actorAdmin());

            assertThatThrownBy(() -> service.toggleActive(ADMIN_ACTOR_ID))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);
        }

        @Test
        void whenDeactivatingLastActiveAdmin_throwsBadRequest() {
            when(userRepo.findById(TARGET_ID)).thenReturn(Optional.of(target("ADMIN", "ACTIVE")));
            when(currentUser.getAccount()).thenReturn(actorAdmin());
            when(userRepo.countByRole_CodeAndStatusAndDeletedFalse("ADMIN", "ACTIVE")).thenReturn(1L);

            assertThatThrownBy(() -> service.toggleActive(TARGET_ID))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(userRepo, never()).save(any());
        }

        @Test
        void whenDeactivating_cascadesCancelFutureAssignments() {
            StaffMember staff = StaffMember.builder().staffId(50).build();
            UserAccount acc = target("STAFF", "ACTIVE");
            acc.setStaff(staff);
            when(userRepo.findById(TARGET_ID)).thenReturn(Optional.of(acc));
            when(currentUser.getAccount()).thenReturn(actorAdmin());
            when(userRepo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            Assignment future = Assignment.builder().assignmentId(1L).status("Confirmed").build();
            when(assignmentRepo.findFutureActiveByStaff(50)).thenReturn(List.of(future));

            AccountDto dto = service.toggleActive(TARGET_ID);

            assertThat(dto.getStatus()).isEqualTo("DISABLED");
            assertThat(future.getStatus()).isEqualTo("Cancelled");
            verify(assignmentRepo).saveAll(List.of(future));
        }

        @Test
        void whenActivating_doesNotTouchAssignments() {
            when(userRepo.findById(TARGET_ID)).thenReturn(Optional.of(target("STAFF", "DISABLED")));
            when(currentUser.getAccount()).thenReturn(actorAdmin());
            when(userRepo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            AccountDto dto = service.toggleActive(TARGET_ID);

            assertThat(dto.getStatus()).isEqualTo("ACTIVE");
            verify(assignmentRepo, never()).findFutureActiveByStaff(any());
            verify(assignmentRepo, never()).saveAll(any());
        }

        @Test
        void whenDeactivatingButStaffIsNull_doesNotTouchAssignments() {
            // Tài khoản không gắn hồ sơ nhân sự (VD tài khoản Admin thuần) -> không có gì để cascade.
            when(userRepo.findById(TARGET_ID)).thenReturn(Optional.of(target("STAFF", "ACTIVE")));
            when(currentUser.getAccount()).thenReturn(actorAdmin());
            when(userRepo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            service.toggleActive(TARGET_ID);

            verify(assignmentRepo, never()).findFutureActiveByStaff(any());
        }
    }
}
