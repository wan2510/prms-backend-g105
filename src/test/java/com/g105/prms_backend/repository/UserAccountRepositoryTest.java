package com.g105.prms_backend.repository;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import com.g105.prms_backend.model.entity.Role;
import com.g105.prms_backend.model.entity.StaffMember;
import com.g105.prms_backend.model.entity.UserAccount;

/**
 * Repository test cho {@link UserAccountRepository} — file cuối cùng trong
 * nhóm 10 repository. Setup ở {@link AbstractRepositoryTest}.
 */
class UserAccountRepositoryTest extends AbstractRepositoryTest {

    @Autowired private UserAccountRepository repo;

    private Role role;

    private StaffMember newStaff(String name) {
        return StaffMember.builder()
            .employeeCode("EMP" + System.nanoTime()).fullName(name)
            .contractType("FULL_TIME").status("ACTIVE").activeFrom(LocalDate.now().minusYears(1))
            .build();
    }

    private UserAccount.UserAccountBuilder baseAccount() {
        return UserAccount.builder()
            .username("user" + System.nanoTime()).email("e" + System.nanoTime() + "@x.com")
            .role(role).status("ACTIVE").failedLoginCount(0).deleted(false);
    }

    @BeforeEach
    void setUp() {
        role = em.persistFlushFind(Role.builder().code("STAFF" + System.nanoTime()).name("Staff").active(true).build());
    }

    @Nested
    class FindByUsername {

        @Test
        void whenFound_roleIsLoadedEagerlyWithoutLazyException() {
            em.persistAndFlush(baseAccount().username("nguyenvana").build());
            em.clear();

            Optional<UserAccount> result = repo.findByUsernameAndDeletedFalse("nguyenvana");

            assertThat(result).isPresent();
            // JOIN FETCH đảm bảo đọc được role dù session đã đóng (em.clear()).
            assertThat(result.get().getRole().getCode()).isNotNull();
        }

        @Test
        void whenDeleted_notFound() {
            em.persistAndFlush(baseAccount().username("daxoa").deleted(true).build());
            em.clear();

            Optional<UserAccount> result = repo.findByUsernameAndDeletedFalse("daxoa");

            assertThat(result).isEmpty();
        }
    }

    @Nested
    class FindByEmail {

        @Test
        void findsByExactEmail() {
            em.persistAndFlush(baseAccount().email("a@company.com").build());
            em.clear();

            Optional<UserAccount> result = repo.findByEmailAndDeletedFalse("a@company.com");

            assertThat(result).isPresent();
        }
    }

    @Nested
    class FindByStaffId {

        @Test
        void findsAccountLinkedToStaff() {
            StaffMember staff = em.persistFlushFind(newStaff("Nguyen A"));
            em.persistAndFlush(baseAccount().staff(staff).build());
            em.clear();

            Optional<UserAccount> result = repo.findByStaff_StaffIdAndDeletedFalse(staff.getStaffId());

            assertThat(result).isPresent();
        }

        @Test
        void whenNoLinkedAccount_returnsEmpty() {
            StaffMember staff = em.persistFlushFind(newStaff("Không có account"));

            Optional<UserAccount> result = repo.findByStaff_StaffIdAndDeletedFalse(staff.getStaffId());

            assertThat(result).isEmpty();
        }
    }

    @Nested
    class FindByStatusAndUpdatedAtBefore {

        @Test
        void findsLockedAccountsOlderThanCutoff() {
            UserAccount acc = em.persistFlushFind(baseAccount().status("LOCKED").build());
            // updatedAt tự set = now() lúc persist -> đẩy cutoff về tương lai để chắc chắn "cũ hơn".
            OffsetDateTime cutoff = OffsetDateTime.now().plusMinutes(1);

            List<UserAccount> result = repo.findByStatusAndUpdatedAtBefore("LOCKED", cutoff);

            assertThat(result).hasSize(1);
        }

        @Test
        void excludesAccountsNewerThanCutoff() {
            em.persistFlushFind(baseAccount().status("LOCKED").build());
            OffsetDateTime cutoff = OffsetDateTime.now().minusMinutes(1);

            List<UserAccount> result = repo.findByStatusAndUpdatedAtBefore("LOCKED", cutoff);

            assertThat(result).isEmpty();
        }

        @Test
        void excludesDifferentStatus() {
            em.persistFlushFind(baseAccount().status("ACTIVE").build());
            OffsetDateTime cutoff = OffsetDateTime.now().plusMinutes(1);

            List<UserAccount> result = repo.findByStatusAndUpdatedAtBefore("LOCKED", cutoff);

            assertThat(result).isEmpty();
        }
    }

    @Nested
    class FindAllWithRoleAndStaff {

        @Test
        void includesAccountsWithoutStaffViaLeftJoin() {
            em.persistAndFlush(baseAccount().build()); // không gắn staff
            em.clear();

            List<UserAccount> result = repo.findAllWithRoleAndStaff();

            assertThat(result).hasSize(1);
        }

        @Test
        void excludesDeleted() {
            em.persistAndFlush(baseAccount().deleted(true).build());
            em.clear();

            List<UserAccount> result = repo.findAllWithRoleAndStaff();

            assertThat(result).isEmpty();
        }
    }

    @Nested
    class CountByRoleAndStatus {

        @Test
        void countsMatchingActiveAdmins() {
            // SQL Server coi nhiều giá trị NULL trong cột UNIQUE là TRÙNG NHAU
            // (khác PostgreSQL/MySQL) -> uq_account_staff sẽ báo lỗi nếu 2
            // account cùng để staff_id=NULL. Gắn mỗi account 1 staff riêng.
            Role adminRole = em.persistFlushFind(Role.builder().code("ADMIN").name("Admin").active(true).build());
            StaffMember staff1 = em.persistFlushFind(newStaff("Admin Nguyen"));
            StaffMember staff2 = em.persistFlushFind(newStaff("Admin Tran"));
            em.persistAndFlush(UserAccount.builder()
                .username("admin1").email("admin1@x.com").role(adminRole).staff(staff1)
                .status("ACTIVE").failedLoginCount(0).deleted(false).build());
            em.persistAndFlush(UserAccount.builder()
                .username("admin2").email("admin2@x.com").role(adminRole).staff(staff2)
                .status("LOCKED").failedLoginCount(0).deleted(false).build()); // không tính vì LOCKED
            em.clear();

            long count = repo.countByRole_CodeAndStatusAndDeletedFalse("ADMIN", "ACTIVE");

            assertThat(count).isEqualTo(1);
        }
    }

    @Nested
    class FindCreatedBetween {

        @Test
        void includesAccountsWithoutStaffViaLeftJoin() {
            em.persistAndFlush(baseAccount().build()); // không gắn staff, tự set createdAt=now()
            em.clear();

            List<UserAccount> result = repo.findCreatedBetween(
                OffsetDateTime.now().minusDays(1), OffsetDateTime.now().plusDays(1));

            assertThat(result).hasSize(1);
        }

        @Test
        void excludesOutsideRange() {
            em.persistAndFlush(baseAccount().build());
            em.clear();

            List<UserAccount> result = repo.findCreatedBetween(
                OffsetDateTime.now().plusDays(10), OffsetDateTime.now().plusDays(20));

            assertThat(result).isEmpty();
        }
    }
}
