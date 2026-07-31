package com.g105.prms_backend.repository;
import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.Role;

/**
 * Truy vấn danh mục vai trò (role) gắn cho tài khoản: ADMIN, DIRECTOR, HR,
 * RESOURCE_MANAGER, PROJECT_MANAGER, TEAM_LEAD, STAFF.
 * Tra theo code vì phân quyền trong code và trong token đều dựa trên mã vai trò.
 */
public interface RoleRepository extends JpaRepository<Role, Integer> {
    Optional<Role> findByCode(String code);
}
