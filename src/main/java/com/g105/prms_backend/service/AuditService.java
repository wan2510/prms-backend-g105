package com.g105.prms_backend.service;

import org.springframework.stereotype.Service;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.g105.prms_backend.model.entity.AuditLog;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AuditLogRepository;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;


@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository auditLogRepo;

    private String currentIp() {
        var attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes sra) {
            HttpServletRequest r = sra.getRequest();
            String forwarded = r.getHeader("X-Forwarded-For");
            return (forwarded != null && !forwarded.isBlank())
                    ? forwarded.split(",")[0].trim()
                    : r.getRemoteAddr();
        }
        return null;
    }

    public void log(UserAccount actor, String entityType, Object entityId,
                    String action, String oldValue, String newValue) {
        auditLogRepo.save(AuditLog.builder()
                .actorAccount(actor)
                .entityType(entityType)
                .entityId(entityId != null ? String.valueOf(entityId) : "0")
                .action(action)
                .oldValue(oldValue)
                .newValue(newValue)
                .ipAddress(currentIp())
                .build());
    }
}
