package com.g105.prms_backend.service;

import java.time.OffsetDateTime;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.g105.prms_backend.config.JwtUtil;
import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.auth.LoginRequest;
import com.g105.prms_backend.model.dto.auth.LoginResponse;
import com.g105.prms_backend.model.entity.AuditLog;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AuditLogRepository;
import com.g105.prms_backend.repository.UserAccountRepository;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class AuthService {

    private static final Logger log = LoggerFactory.getLogger(AuthService.class);

    private final UserAccountRepository repo;
    private final PasswordEncoder encoder;
    private final JwtUtil jwt;
    private final AuditLogRepository auditLogRepo;

    // lock after 5 consecutive failed attempts; auto-unlock after 15 minutes.
    @Value("${auth.lockout.max-failed-attempts:5}")
    private int maxFailedAttempts;

    @Value("${auth.lockout.auto-unlock-minutes:15}")
    private long autoUnlockMinutes;

    // ── Helpers ────────────────────────────────────────────────────
    private String feRole(String dbRole) {
        return switch (dbRole) {
            case "Admin" ->
                "ADMIN";
            case "HR" ->
                "HR";
            case "Director" ->
                "DIRECTOR";
            case "ResourceManager" ->
                "RESOURCE_MANAGER";
            case "ProjectManager" ->
                "PROJECT_MANAGER";
            case "TeamLead" ->
                "TEAM_LEAD";
            case "StaffMember" ->
                "STAFF";
            default ->
                dbRole.toUpperCase();
        };
    }

    private String currentIp() {
        var attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes sra) {
            HttpServletRequest r = sra.getRequest();
            String forwarded = r.getHeader("X-Forwarded-For");
            return (forwarded != null && !forwarded.isBlank()) ? forwarded.split(",")[0].trim() : r.getRemoteAddr();
        }
        return null;
    }

    private void audit(UUID actorUserId, UUID targetUserId, String action, String oldValue, String newValue) {
        // GBR-03 / BUG-005: every auth-related state change is permanently logged.
        auditLogRepo.save(AuditLog.builder()
                .actorUserId(actorUserId)
                .entityType("UserAccount")
                .entityId(targetUserId)
                .action(action)
                .oldValue(oldValue)
                .newValue(newValue)
                .ipAddress(currentIp())
                .build());
    }

    // ── Login ──────────────────────────────────────────────────────
    @Transactional
    public LoginResponse login(LoginRequest req) {
        var user = repo.findByUsernameAndDeletedFalse(req.getUsername()).orElse(null);
        if (user == null) {
            // Unknown username: nothing to audit against (no valid entity id) — generic message only.
            throw new AppException("Tên đăng nhập hoặc mật khẩu không đúng", HttpStatus.UNAUTHORIZED);
        }

        // PRD §6.2: "Locked accounts cannot sign in regardless of password correctness."
        if ("Locked".equals(user.getStatus())) {
            throw new AppException("Tài khoản đã bị khoá do đăng nhập sai quá số lần cho phép. Vui lòng liên hệ Admin để mở khoá.", HttpStatus.FORBIDDEN);
        }

        if (!encoder.matches(req.getPassword(), user.getPasswordHash())) {
            handleFailedAttempt(user);
            throw new AppException("Tên đăng nhập hoặc mật khẩu không đúng", HttpStatus.UNAUTHORIZED);
        }

        if (!"Active".equals(user.getStatus())) {
            throw new AppException("Tài khoản chưa kích hoạt hoặc bị khoá", HttpStatus.FORBIDDEN);
        }

        if (user.getFailedLoginCount() != 0) {
            user.setFailedLoginCount((short) 0);
            user.setUpdatedAt(OffsetDateTime.now());
            repo.save(user);
        }
        audit(user.getUserId(), user.getUserId(), "Login", null, "{\"result\":\"Success\"}");

        var staff = user.getStaff();
        String fullName = staff != null ? staff.getFullName() : user.getUsername();
        String staffId = staff != null ? staff.getStaffId().toString() : "";
        String feRole = feRole(user.getRole());
        String token = jwt.generateToken(user.getUsername(), feRole, staffId, fullName);
        String initials = fullName.isBlank() ? "?" : String.valueOf(fullName.charAt(0)).toUpperCase();
        return LoginResponse.builder()
                .token(token).role(feRole).fullName(fullName)
                .userId(user.getUserId().toString()).staffId(staffId).avatar(initials).build();
    }

    private void handleFailedAttempt(UserAccount user) {
        int newCount = user.getFailedLoginCount() + 1;
        user.setFailedLoginCount((short) newCount);
        user.setUpdatedAt(OffsetDateTime.now());

        if (newCount >= maxFailedAttempts) {
            user.setStatus("Locked");
            repo.save(user);
            // Sửa "AccountLocked" thành "Update" (hoặc "Login" tùy bạn định nghĩa quy chuẩn log)
            audit(null, user.getUserId(), "Update",
                    "{\"status\":\"Active\",\"failedLoginCount\":" + (newCount - 1) + "}",
                    "{\"status\":\"Locked\",\"failedLoginCount\":" + newCount + "}");
        } else {
            repo.save(user);
            // Sửa "LoginFailed" thành "Login"
            audit(null, user.getUserId(), "Login", null,
                    "{\"result\":\"Failed\",\"failedLoginCount\":" + newCount + "}");
        }
    }

    // ── Manual unlock (FDS SCR-04 "Account Manager" — Admin only) ──
    @Transactional
    public void unlockAccount(UUID targetUserId) {
        var user = repo.findById(targetUserId)
                .filter(u -> !u.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy tài khoản", HttpStatus.NOT_FOUND));
        if (!"Locked".equals(user.getStatus())) {
            throw new AppException("Tài khoản này hiện không bị khoá", HttpStatus.BAD_REQUEST);
        }

        String actorUsername = SecurityContextHolder.getContext().getAuthentication().getName();
        UUID actorId = repo.findByUsernameAndDeletedFalse(actorUsername).map(UserAccount::getUserId).orElse(null);

        user.setStatus("Active");
        user.setFailedLoginCount((short) 0);
        user.setUpdatedAt(OffsetDateTime.now());
        repo.save(user);

        audit(actorId, user.getUserId(), "Update", "{\"status\":\"Locked\"}", "{\"status\":\"Active\"}");
    }

    // ── Scheduled auto-unlock (FDS JOB-01: 15 minutes after lock) ──
    @Scheduled(fixedRateString = "${auth.lockout.auto-unlock-check-interval-ms:60000}")
    @Transactional
    public void autoUnlockExpiredLockouts() {
        try {
            var cutoff = OffsetDateTime.now().minusMinutes(autoUnlockMinutes);
            var expired = repo.findByStatusAndUpdatedAtBefore("Locked", cutoff);
            for (var user : expired) {
                user.setStatus("Active");
                user.setFailedLoginCount((short) 0);
                user.setUpdatedAt(OffsetDateTime.now());
                repo.save(user);
                audit(null, user.getUserId(), "Update", "{\"status\":\"Locked\"}", "{\"status\":\"Active\"}");
            }
        } catch (Exception e) {
            // FDS JOB-01 failure behavior: log and let the next scheduled run retry; do not crash the app.
            log.error("Auto-unlock scheduled job failed", e);
        }
    }
}
