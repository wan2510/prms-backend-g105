package com.g105.prms_backend.repository;

import java.util.Optional;

import org.springframework.data.jpa.repository.JpaRepository;

import com.g105.prms_backend.model.entity.SystemConfig;

/** SCR-53 — bảng cấu hình singleton row (luôn đọc/ghi dòng đầu tiên). */
public interface SystemConfigRepository extends JpaRepository<SystemConfig, Integer> {

    Optional<SystemConfig> findTopByOrderByConfigIdAsc();
}
