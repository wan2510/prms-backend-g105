package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.util.ReflectionTestUtils;

import com.g105.prms_backend.config.JwtUtil;
import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.auth.LoginRequest;
import com.g105.prms_backend.model.dto.auth.LoginResponse;
import com.g105.prms_backend.model.entity.Role;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AuditLogRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

/**
 * Unit test cho {@link AuthService} — service bảo mật quan trọng nhất hệ
 * thống (đăng nhập, khoá/mở khoá tài khoản). Test tập trung đúng ngưỡng
 * đếm sai mật khẩu (maxFailedAttempts) và các nhánh trạng thái tài khoản.
 *
 * <p>{@code currentIp()} dùng {@code RequestContextHolder} — ngoài context
 * HTTP thật (như trong unit test) nó trả về null một cách an toàn (không throw),
 * nên không cần mock gì thêm cho việc này.
 */
@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock private UserAccountRepository repo;
    @Mock private PasswordEncoder encoder;
    @Mock private JwtUtil jwt;
    @Mock private AuditLogRepository auditLogRepo;

    private AuthService service;

    private static final int MAX_FAILED_ATTEMPTS = 5;

    @BeforeEach
    void setUp() {
        service = new AuthService(repo, encoder, jwt, auditLogRepo);
        ReflectionTestUtils.setField(service, "maxFailedAttempts", MAX_FAILED_ATTEMPTS);
        ReflectionTestUtils.setField(service, "autoUnlockMinutes", 15L);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private UserAccount activeUser(int failedCount) {
        Role role = Role.builder().roleId(1).code("STAFF").build();
        StaffMember staff = StaffMember.builder().staffId(10).fullName("Nguyen Van A").build();
        return UserAccount.builder()
            .userId(1).username("staff01").passwordHash("hashed")
            .status("ACTIVE").failedLoginCount(failedCount)
            .role(role).staff(staff).deleted(false)
            .build();
    }

    private LoginRequest loginReq(String username, String password) {
        LoginRequest req = new LoginRequest();
        req.setUsername(username);
        req.setPassword(password);
        return req;
    }

    @Nested
    class Login {

        @Test
        void whenUsernameNotFound_throwsUnauthorized() {
            when(repo.findByUsernameAndDeletedFalse("ghost")).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.login(loginReq("ghost", "any")))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

            verify(repo, never()).save(any());
        }

        @Test
        void whenAccountLocked_throwsForbiddenWithoutCheckingPassword() {
            UserAccount user = activeUser(MAX_FAILED_ATTEMPTS);
            user.setStatus("LOCKED");
            when(repo.findByUsernameAndDeletedFalse("staff01")).thenReturn(Optional.of(user));

            assertThatThrownBy(() -> service.login(loginReq("staff01", "wrong-or-right")))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);

            verify(encoder, never()).matches(any(), any());
        }

        @Test
        void whenPasswordWrong_incrementsFailedCountAndThrowsUnauthorized() {
            UserAccount user = activeUser(0);
            when(repo.findByUsernameAndDeletedFalse("staff01")).thenReturn(Optional.of(user));
            when(encoder.matches("wrong", "hashed")).thenReturn(false);
            when(repo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            assertThatThrownBy(() -> service.login(loginReq("staff01", "wrong")))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.UNAUTHORIZED);

            assertThat(user.getFailedLoginCount()).isEqualTo(1);
            assertThat(user.getStatus()).isEqualTo("ACTIVE"); // chưa đạt ngưỡng khoá
        }

        @Test
        void whenPasswordWrongAndReachesMaxAttempts_locksAccount() {
            // Đang ở count = 4 (còn 1 lần cuối), sai thêm 1 lần nữa -> chạm ngưỡng 5 -> khoá.
            UserAccount user = activeUser(MAX_FAILED_ATTEMPTS - 1);
            when(repo.findByUsernameAndDeletedFalse("staff01")).thenReturn(Optional.of(user));
            when(encoder.matches("wrong", "hashed")).thenReturn(false);
            when(repo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            assertThatThrownBy(() -> service.login(loginReq("staff01", "wrong")))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.UNAUTHORIZED); // login() luôn ném UNAUTHORIZED cho sai mật khẩu,
                                                       // bất kể có khoá tài khoản hay không ở lần này.

            assertThat(user.getFailedLoginCount()).isEqualTo(MAX_FAILED_ATTEMPTS);
            assertThat(user.getStatus()).isEqualTo("LOCKED");
        }

        @Test
        void whenAccountNotActive_throwsForbidden() {
            UserAccount user = activeUser(0);
            user.setStatus("PENDING"); // ví dụ: chưa kích hoạt
            when(repo.findByUsernameAndDeletedFalse("staff01")).thenReturn(Optional.of(user));
            when(encoder.matches("correct", "hashed")).thenReturn(true);

            assertThatThrownBy(() -> service.login(loginReq("staff01", "correct")))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);

            verify(repo, never()).save(any());
        }

        @Test
        void whenValid_resetsFailedCountAndReturnsToken() {
            UserAccount user = activeUser(2); // từng sai vài lần trước đó
            when(repo.findByUsernameAndDeletedFalse("staff01")).thenReturn(Optional.of(user));
            when(encoder.matches("correct", "hashed")).thenReturn(true);
            when(repo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));
            when(jwt.generateToken("staff01", "STAFF", "10", "Nguyen Van A")).thenReturn("fake-jwt-token");

            LoginResponse resp = service.login(loginReq("staff01", "correct"));

            assertThat(resp.getToken()).isEqualTo("fake-jwt-token");
            assertThat(resp.getRole()).isEqualTo("STAFF");
            assertThat(resp.getFullName()).isEqualTo("Nguyen Van A");
            assertThat(resp.getStaffId()).isEqualTo("10");
            assertThat(resp.getAvatar()).isEqualTo("N"); // chữ cái đầu viết hoa
            assertThat(user.getFailedLoginCount()).isZero(); // reset về 0 sau khi thành công
        }

        @Test
        void whenStaffIsNull_usesUsernameAsFullNameAndBlankStaffId() {
            UserAccount user = activeUser(0);
            user.setStaff(null); // tài khoản chưa gắn hồ sơ nhân sự
            when(repo.findByUsernameAndDeletedFalse("staff01")).thenReturn(Optional.of(user));
            when(encoder.matches("correct", "hashed")).thenReturn(true);
            when(repo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));
            when(jwt.generateToken("staff01", "STAFF", "", "staff01")).thenReturn("fake-jwt-token");

            LoginResponse resp = service.login(loginReq("staff01", "correct"));

            assertThat(resp.getFullName()).isEqualTo("staff01");
            assertThat(resp.getStaffId()).isEqualTo("");
        }
    }

    @Nested
    class UnlockAccount {

        private void loginAsAdmin() {
            UserAccount admin = UserAccount.builder().userId(99).username("admin").build();
            when(repo.findByUsernameAndDeletedFalse("admin")).thenReturn(Optional.of(admin));

            Authentication auth = new UsernamePasswordAuthenticationToken("admin", "N/A", List.of());
            SecurityContext context = mock(SecurityContext.class);
            when(context.getAuthentication()).thenReturn(auth);
            SecurityContextHolder.setContext(context);
        }

        @Test
        void whenAccountNotFound_throwsNotFound() {
            when(repo.findById(1)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.unlockAccount(1))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.NOT_FOUND);
        }

        @Test
        void whenAccountNotLocked_throwsBadRequest() {
            UserAccount user = activeUser(0); // status ACTIVE
            when(repo.findById(1)).thenReturn(Optional.of(user));

            assertThatThrownBy(() -> service.unlockAccount(1))
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.BAD_REQUEST);

            verify(repo, never()).save(any());
        }

        @Test
        void whenValid_reactivatesAndResetsFailedCount() {
            loginAsAdmin();
            UserAccount user = activeUser(MAX_FAILED_ATTEMPTS);
            user.setStatus("LOCKED");
            when(repo.findById(1)).thenReturn(Optional.of(user));
            when(repo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            service.unlockAccount(1);

            assertThat(user.getStatus()).isEqualTo("ACTIVE");
            assertThat(user.getFailedLoginCount()).isZero();
        }

        @Test
        void whenActorNotFound_stillUnlocksWithNullActor() {
            // SecurityContext có nhưng username không map ra account thật (VD tài
            // khoản admin bị xoá giữa chừng) -> actor null, audit log vẫn ghi được.
            Authentication auth = new UsernamePasswordAuthenticationToken("ghost-admin", "N/A", List.of());
            SecurityContext context = mock(SecurityContext.class);
            when(context.getAuthentication()).thenReturn(auth);
            SecurityContextHolder.setContext(context);
            when(repo.findByUsernameAndDeletedFalse("ghost-admin")).thenReturn(Optional.empty());

            UserAccount user = activeUser(MAX_FAILED_ATTEMPTS);
            user.setStatus("LOCKED");
            when(repo.findById(1)).thenReturn(Optional.of(user));
            when(repo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            service.unlockAccount(1);

            assertThat(user.getStatus()).isEqualTo("ACTIVE");
        }
    }

    @Nested
    class AutoUnlockExpiredLockouts {

        @Test
        void unlocksAllExpiredLockedAccounts() {
            UserAccount u1 = activeUser(MAX_FAILED_ATTEMPTS);
            u1.setStatus("LOCKED");
            UserAccount u2 = activeUser(MAX_FAILED_ATTEMPTS);
            u2.setStatus("LOCKED");
            when(repo.findByStatusAndUpdatedAtBefore(eq("LOCKED"), any(OffsetDateTime.class)))
                .thenReturn(List.of(u1, u2));
            when(repo.save(any(UserAccount.class))).thenAnswer(inv -> inv.getArgument(0));

            service.autoUnlockExpiredLockouts();

            assertThat(u1.getStatus()).isEqualTo("ACTIVE");
            assertThat(u2.getStatus()).isEqualTo("ACTIVE");
            verify(repo, times(2)).save(any(UserAccount.class));
        }

        @Test
        void whenRepositoryThrows_doesNotPropagateException() {
            // @Scheduled job: lỗi không được làm crash cả scheduler, chỉ log lại.
            when(repo.findByStatusAndUpdatedAtBefore(eq("LOCKED"), any(OffsetDateTime.class)))
                .thenThrow(new RuntimeException("DB tạm thời lỗi"));

            service.autoUnlockExpiredLockouts(); // không được ném exception ra ngoài

            verify(repo, never()).save(any());
        }
    }
}
