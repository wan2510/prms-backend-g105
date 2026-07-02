package com.g105.prms_backend.repository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import com.g105.prms_backend.model.entity.AuditLog;

import java.time.OffsetDateTime;
import java.util.UUID;
public interface AuditLogRepository extends JpaRepository<AuditLog, UUID> {
    Page<AuditLog> findAllByOrderByTimestampDesc(Pageable pageable);

    @Query("SELECT COUNT(a) FROM AuditLog a WHERE a.timestamp >= :start AND a.timestamp < :end")
    long countToday(@Param("start") OffsetDateTime start, @Param("end") OffsetDateTime end);
}
