package com.g105.prms_backend.repository;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.UserAccount;
public interface UserAccountRepository extends JpaRepository<UserAccount, UUID> {
    Optional<UserAccount> findByUsernameAndDeletedFalse(String username);
    Optional<UserAccount> findByEmailAndDeletedFalse(String email);
}
