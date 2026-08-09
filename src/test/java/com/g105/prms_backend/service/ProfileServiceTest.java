package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Collections;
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
import com.g105.prms_backend.model.dto.profile.ChangePasswordRequest;
import com.g105.prms_backend.model.dto.profile.ProfileDto;
import com.g105.prms_backend.model.dto.profile.UpdateProfileRequest;
import com.g105.prms_backend.model.entity.Role;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AssignmentRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

/**
 * Unit test cho {@link ProfileService}. Điểm quan trọng nhất: {@code toDto()}
 * có 2 nhánh hoàn toàn khác nhau tuỳ tài khoản có gắn {@link StaffMember} hay
 * không (tài khoản Admin/hệ thống thuần không có hồ sơ nhân sự).
 */
@ExtendWith(MockitoExtension.class)
class ProfileServiceTest {

    @Mock private UserAccountRepository userRepo;
    @Mock private AssignmentRepository assignmentRepo;
    @Mock private PasswordEncoder passwordEncoder;
    @Mock private CurrentUserService currentUser;

    private ProfileService service;

    @BeforeEach
    void setUp() {
        service = new ProfileService(userRepo, assignmentRepo, passwordEncoder, currentUser);
    }

    private UserAccount accountWithStaff() {
        Role role = Role.builder().roleId(1).code("STAFF").build();
        StaffMember staff = StaffMember.builder()
            .staffId(10).fullName("Nguyen Van A").status("ACTIVE").build();
        return UserAccount.builder()
            .userId(1).username("staff01").email("a@company.com")
            .role(role).staff(staff).status("ACTIVE").passwordHash("hashed")
            .build();
    }

    private UserAccount adminAccountNoStaff() {
        Role role = Role.builder().roleId(2).code("ADMIN").build();
        return UserAccount.builder()
            .userId(2).username("admin1").email("admin@company.com")
            .role(role).staff(null).status("ACTIVE").passwordHash("hashed")
            .build();
    }

    @Nested
    class GetMyProfile {

        @Test
        void whenAccountHasStaff_returnsFullProfile() {
            UserAccount acc = accountWithStaff();
            when(currentUser.getAccount()).thenReturn(acc);
            when(assignmentRepo.findActiveByStaff(10)).thenReturn(Collections.emptyList());

            ProfileDto dto = service.getMyProfile();

            assertThat(dto.getStaffId()).isEqualTo(10);
            assertThat(dto.getFullName()).isEqualTo("Nguyen Van A");
            assertThat(dto.getStatus()).isEqualTo("active");
        }

        @Test
        void whenAccountHasNoStaff_returnsMinimalAdminProfile() {
            UserAccount acc = adminAccountNoStaff();
            when(currentUser.getAccount()).thenReturn(acc);

            ProfileDto dto = service.getMyProfile();

            assertThat(dto.getStaffId()).isNull();
            assertThat(dto.getUsername()).isEqualTo("admin1");
            assertThat(dto.getSystemRole()).isEqualTo("ADMIN");
            assertThat(dto.getStatus()).isEqualTo("active");
            verify(assignmentRepo, never()).findActiveByStaff(any());
        }

        @Test
        void whenStaffStatusInactive_reportsInactive() {
            UserAccount acc = accountWithStaff();
            acc.getStaff().setStatus("INACTIVE");
            when(currentUser.getAccount()).thenReturn(acc);
            when(assignmentRepo.findActiveByStaff(10)).thenReturn(Collections.emptyList());

            ProfileDto dto = service.getMyProfile();

            assertThat(dto.getStatus()).isEqualTo("inactive");
        }
    }

    @Nested
    class UpdateMyProfile {

        @Test
        void whenEmailUnchanged_skipsDuplicateCheck() {
            UserAccount acc = accountWithStaff();
            when(currentUser.getAccount()).thenReturn(acc);
            when(assignmentRepo.findActiveByStaff(10)).thenReturn(Collections.emptyList());
            when(userRepo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateProfileRequest req = new UpdateProfileRequest();
            req.setEmail("A@COMPANY.COM"); // khác hoa/thường nhưng cùng email -> không coi là đổi

            service.updateMyProfile(req);

            verify(userRepo, never()).findByEmailAndDeletedFalse(any());
        }

        @Test
        void whenNewEmailAlreadyUsedByAnotherAccount_throwsConflict() {
            UserAccount acc = accountWithStaff();
            when(currentUser.getAccount()).thenReturn(acc);
            when(userRepo.findByEmailAndDeletedFalse("b@company.com"))
                .thenReturn(Optional.of(UserAccount.builder().userId(999).build()));

            UpdateProfileRequest req = new UpdateProfileRequest();
            req.setEmail("b@company.com");

            assertThatThrownBy(() -> service.updateMyProfile(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.CONFLICT);

            verify(userRepo, never()).save(any());
        }

        @Test
        void whenValid_trimsAndSavesNewEmail() {
            UserAccount acc = accountWithStaff();
            when(currentUser.getAccount()).thenReturn(acc);
            // Service gọi findByEmailAndDeletedFalse(req.getEmail()) TRƯỚC KHI trim
            // (trim chỉ xảy ra ở dòng account.setEmail(req.getEmail().trim()) sau đó)
            // -> phải stub đúng giá trị còn khoảng trắng thừa.
            when(userRepo.findByEmailAndDeletedFalse("  new@company.com  ")).thenReturn(Optional.empty());
            when(assignmentRepo.findActiveByStaff(10)).thenReturn(Collections.emptyList());
            when(userRepo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            UpdateProfileRequest req = new UpdateProfileRequest();
            req.setEmail("  new@company.com  ");

            ProfileDto dto = service.updateMyProfile(req);

            assertThat(dto.getEmail()).isEqualTo("new@company.com");
        }
    }

    @Nested
    class ChangePassword {

        @Test
        void whenCurrentPasswordWrong_throwsBadRequest() {
            UserAccount acc = accountWithStaff();
            when(currentUser.getAccount()).thenReturn(acc);
            when(passwordEncoder.matches("wrong-current", "hashed")).thenReturn(false);

            ChangePasswordRequest req = new ChangePasswordRequest();
            req.setCurrentPassword("wrong-current");
            req.setNewPassword("NewPass123");

            assertThatThrownBy(() -> service.changePassword(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(userRepo, never()).save(any());
        }

        @Test
        void whenNewPasswordSameAsCurrent_throwsBadRequest() {
            UserAccount acc = accountWithStaff();
            when(currentUser.getAccount()).thenReturn(acc);
            when(passwordEncoder.matches("correct-current", "hashed")).thenReturn(true);

            ChangePasswordRequest req = new ChangePasswordRequest();
            req.setCurrentPassword("correct-current");
            req.setNewPassword("correct-current"); // giống hệt mật khẩu cũ

            assertThatThrownBy(() -> service.changePassword(req))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(userRepo, never()).save(any());
        }

        @Test
        void whenValid_encodesAndSavesNewPassword() {
            UserAccount acc = accountWithStaff();
            when(currentUser.getAccount()).thenReturn(acc);
            when(passwordEncoder.matches("correct-current", "hashed")).thenReturn(true);
            when(passwordEncoder.matches("NewPass123", "hashed")).thenReturn(false);
            when(passwordEncoder.encode("NewPass123")).thenReturn("new-hashed");
            when(userRepo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            ChangePasswordRequest req = new ChangePasswordRequest();
            req.setCurrentPassword("correct-current");
            req.setNewPassword("NewPass123");

            service.changePassword(req);

            assertThat(acc.getPasswordHash()).isEqualTo("new-hashed");
        }
    }
}
