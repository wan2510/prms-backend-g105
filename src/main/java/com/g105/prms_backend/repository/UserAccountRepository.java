package com.g105.prms_backend.repository;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.UserAccount;

public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {

    Optional<UserAccount> findByUsernameAndDeletedFalse(String username);

    Optional<UserAccount> findByEmailAndDeletedFalse(String email);

    Optional<UserAccount> findByStaff_StaffIdAndDeletedFalse(UUID staffId);

    // BUG-003 / FDS JOB-01: scheduled auto-unlock — accounts still LOCKED after the grace period.
    List<UserAccount> findByStatusAndUpdatedAtBefore(String status, OffsetDateTime cutoff);
}
