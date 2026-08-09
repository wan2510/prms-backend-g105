package com.g105.prms_backend.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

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
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.UserAccountRepository;

/**
 * Unit test cho {@link CurrentUserService} — helper lấy user đang đăng nhập,
 * được dùng ở gần như mọi service khác trong hệ thống (thường bị mock đi khi
 * test các service đó), nên bản thân service này cần được test kỹ trực tiếp
 * để đảm bảo logic đọc SecurityContextHolder đúng.
 */
@ExtendWith(MockitoExtension.class)
class CurrentUserServiceTest {

    @Mock private UserAccountRepository userRepo;

    private CurrentUserService service;

    private static final String USERNAME = "user1";

    @BeforeEach
    void setUp() {
        service = new CurrentUserService(userRepo);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private void setAuth(Authentication auth) {
        SecurityContext context = mock(SecurityContext.class);
        when(context.getAuthentication()).thenReturn(auth);
        SecurityContextHolder.setContext(context);
    }

    @Nested
    class GetAccount {

        @Test
        void whenNoAuthenticationInContext_throwsUnauthorized() {
            setAuth(null);

            assertThatThrownBy(() -> service.getAccount())
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        void whenAuthenticationNameNull_throwsUnauthorized() {
            Authentication auth = mock(Authentication.class);
            when(auth.getName()).thenReturn(null);
            setAuth(auth);

            assertThatThrownBy(() -> service.getAccount())
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        void whenUsernameNotFoundInDb_throwsUnauthorized() {
            setAuth(new UsernamePasswordAuthenticationToken(USERNAME, "N/A", List.of()));
            when(userRepo.findByUsernameAndDeletedFalse(USERNAME)).thenReturn(Optional.empty());

            assertThatThrownBy(() -> service.getAccount())
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        }

        @Test
        void whenValid_returnsAccount() {
            setAuth(new UsernamePasswordAuthenticationToken(USERNAME, "N/A", List.of()));
            UserAccount account = UserAccount.builder().userId(1).username(USERNAME).build();
            when(userRepo.findByUsernameAndDeletedFalse(USERNAME)).thenReturn(Optional.of(account));

            UserAccount result = service.getAccount();

            assertThat(result.getUserId()).isEqualTo(1);
        }
    }

    @Nested
    class HasRole {

        @Test
        void whenNoAuthentication_returnsFalse() {
            setAuth(null);

            assertThat(service.hasRole("ADMIN")).isFalse();
        }

        @Test
        void whenHasMatchingRole_returnsTrue() {
            setAuth(new UsernamePasswordAuthenticationToken(
                USERNAME, "N/A", List.of(new SimpleGrantedAuthority("ROLE_ADMIN"))));

            assertThat(service.hasRole("ADMIN")).isTrue();
        }

        @Test
        void whenDoesNotHaveMatchingRole_returnsFalse() {
            setAuth(new UsernamePasswordAuthenticationToken(
                USERNAME, "N/A", List.of(new SimpleGrantedAuthority("ROLE_STAFF"))));

            assertThat(service.hasRole("ADMIN")).isFalse();
        }

        @Test
        void doesNotMatchWithoutRolePrefix() {
            // Truyền "ADMIN" nhưng authority thật sự lưu dạng "ADMIN" (thiếu tiền tố
            // ROLE_) -> không khớp, vì hasRole() luôn tự thêm "ROLE_" khi so sánh.
            setAuth(new UsernamePasswordAuthenticationToken(
                USERNAME, "N/A", List.of(new SimpleGrantedAuthority("ADMIN"))));

            assertThat(service.hasRole("ADMIN")).isFalse();
        }
    }

    @Nested
    class GetStaff {

        @Test
        void whenAccountHasNoStaff_throwsForbidden() {
            setAuth(new UsernamePasswordAuthenticationToken(USERNAME, "N/A", List.of()));
            UserAccount account = UserAccount.builder().userId(1).staff(null).build();
            when(userRepo.findByUsernameAndDeletedFalse(USERNAME)).thenReturn(Optional.of(account));

            assertThatThrownBy(() -> service.getStaff())
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.FORBIDDEN);
        }

        @Test
        void whenValid_returnsStaff() {
            setAuth(new UsernamePasswordAuthenticationToken(USERNAME, "N/A", List.of()));
            StaffMember staff = StaffMember.builder().staffId(10).fullName("Nguyen A").build();
            UserAccount account = UserAccount.builder().userId(1).staff(staff).build();
            when(userRepo.findByUsernameAndDeletedFalse(USERNAME)).thenReturn(Optional.of(account));

            StaffMember result = service.getStaff();

            assertThat(result.getStaffId()).isEqualTo(10);
        }

        @Test
        void whenNotLoggedIn_propagatesUnauthorizedFromGetAccount() {
            // getStaff() gọi getAccount() bên trong -> lỗi UNAUTHORIZED phải lộ ra
            // đúng như vậy, không bị nuốt/đổi thành FORBIDDEN.
            setAuth(null);

            assertThatThrownBy(() -> service.getStaff())
                .isInstanceOf(AppException.class)
                .extracting(e -> ((AppException) e).getStatus())
                .isEqualTo(HttpStatus.UNAUTHORIZED);
        }
    }
}
