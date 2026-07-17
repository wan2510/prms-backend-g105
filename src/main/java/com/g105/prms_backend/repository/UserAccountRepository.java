package com.g105.prms_backend.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.UserAccount;

public interface UserAccountRepository extends JpaRepository<UserAccount, Integer> {

    @Query("SELECT ua FROM UserAccount ua JOIN FETCH ua.role WHERE ua.username = :username AND ua.deleted = false")
    Optional<UserAccount> findByUsernameAndDeletedFalse(@Param("username") String username);

    @Query("SELECT ua FROM UserAccount ua JOIN FETCH ua.role WHERE ua.email = :email AND ua.deleted = false")
    Optional<UserAccount> findByEmailAndDeletedFalse(@Param("email") String email);

    @Query("SELECT ua FROM UserAccount ua JOIN FETCH ua.role WHERE ua.staff.staffId = :staffId AND ua.deleted = false")
    Optional<UserAccount> findByStaff_StaffIdAndDeletedFalse(@Param("staffId") Integer staffId);

    List<UserAccount> findByStatusAndUpdatedAtBefore(String status, OffsetDateTime cutoff);

    /**
     * UC-13 — accounts created within a date range ("Newly Created" filter for
     * the new-staff export), joined with their staff profile.
     */
    @Query("SELECT ua FROM UserAccount ua JOIN FETCH ua.role LEFT JOIN FETCH ua.staff "
            + "WHERE ua.deleted = false AND ua.createdAt >= :from AND ua.createdAt < :to "
            + "ORDER BY ua.createdAt DESC")
    List<UserAccount> findCreatedBetween(@Param("from") OffsetDateTime from,
                                         @Param("to") OffsetDateTime to);
}