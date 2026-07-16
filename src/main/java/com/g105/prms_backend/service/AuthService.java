package com.g105.prms_backend.service;

import java.time.OffsetDateTime;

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

    @Value("${auth.lockout.max-failed-attempts:5}")
    private int maxFailedAttempts;

    @Value("${auth.lockout.auto-unlock-minutes:15}")
    private long autoUnlockMinutes;

    private String currentIp() {
        var attrs = RequestContextHolder.getRequestAttributes();
        if (attrs instanceof ServletRequestAttributes sra) {
            HttpServletRequest r = sra.getRequest();
            String forwarded = r.getHeader("X-Forwarded-For");
            return (forwarded != null && !forwarded.isBlank()) ? forwarded.split(",")[0].trim() : r.getRemoteAddr();
        }
        return null;
    }

    private void audit(UserAccount actor, UserAccount target, String action, String oldValue, String newValue) {
        auditLogRepo.save(AuditLog.builder()
                .actorAccount(actor)
                .entityType("UserAccount")
                .entityId(target != null ? String.valueOf(target.getUserId()) : "0")
                .action(action)
                .oldValue(oldValue)
                .newValue(newValue)
                .ipAddress(currentIp())
                .build());
    }

    @Transactional
    public LoginResponse login(LoginRequest req) {
        var user = repo.findByUsernameAndDeletedFalse(req.getUsername()).orElse(null);
        if (user == null) {
            throw new AppException("Tên đăng nhập hoặc mật khẩu không đúng", HttpStatus.UNAUTHORIZED);
        }

        if ("LOCKED".equals(user.getStatus())) {
            throw new AppException(
                    "Tài khoản đã bị khoá do đăng nhập sai quá số lần cho phép. Vui lòng liên hệ Admin để mở khoá.",
                    HttpStatus.FORBIDDEN);
        }

        if (!encoder.matches(req.getPassword(), user.getPasswordHash())) {
            handleFailedAttempt(user);
            throw new AppException("Tên đăng nhập hoặc mật khẩu không đúng", HttpStatus.UNAUTHORIZED);
        }

        if (!"ACTIVE".equals(user.getStatus())) {
            throw new AppException("Tài khoản chưa kích hoạt hoặc bị khoá", HttpStatus.FORBIDDEN);
        }

        if (user.getFailedLoginCount() != 0) {
            user.setFailedLoginCount(0);
            user.setUpdatedAt(OffsetDateTime.now());
            user.setLastLoginAt(OffsetDateTime.now());
            repo.save(user);
        }
        audit(user, user, "LOGIN", null, "{\"result\":\"Success\"}");

        var staff = user.getStaff();
        String fullName = staff != null ? staff.getFullName() : user.getUsername();
        String staffId = staff != null ? staff.getStaffId().toString() : "";
        String feRole = user.getRole().getCode();
        String token = jwt.generateToken(user.getUsername(), feRole, staffId, fullName);
        String initials = fullName.isBlank() ? "?" : String.valueOf(fullName.charAt(0)).toUpperCase();
        return LoginResponse.builder()
                .token(token).role(feRole).fullName(fullName)
                .userId(user.getUserId().toString()).staffId(staffId).avatar(initials).build();
    }

    private void handleFailedAttempt(UserAccount user) {
        int newCount = user.getFailedLoginCount() + 1;
        user.setFailedLoginCount(newCount);
        user.setUpdatedAt(OffsetDateTime.now());

        if (newCount >= maxFailedAttempts) {
            user.setStatus("LOCKED");
            repo.save(user);
            audit(null, user, "UPDATE",
                    "{\"status\":\"ACTIVE\",\"failedLoginCount\":" + (newCount - 1) + "}",
                    "{\"status\":\"LOCKED\",\"failedLoginCount\":" + newCount + "}");
        } else {
            repo.save(user);
            audit(null, user, "LOGIN", null,
                    "{\"result\":\"Failed\",\"failedLoginCount\":" + newCount + "}");
        }
    }

    @Transactional
    public void unlockAccount(Integer targetAccountId) {
        var user = repo.findById(targetAccountId)
                .filter(u -> !u.isDeleted())
                .orElseThrow(() -> new AppException("Không tìm thấy tài khoản", HttpStatus.NOT_FOUND));
        if (!"LOCKED".equals(user.getStatus())) {
            throw new AppException("Tài khoản này hiện không bị khoá", HttpStatus.BAD_REQUEST);
        }

        String actorUsername = SecurityContextHolder.getContext().getAuthentication().getName();
        UserAccount actor = repo.findByUsernameAndDeletedFalse(actorUsername).orElse(null);

        user.setStatus("ACTIVE");
        user.setFailedLoginCount(0);
        user.setUpdatedAt(OffsetDateTime.now());
        repo.save(user);

        audit(actor, user, "UPDATE", "{\"status\":\"LOCKED\"}", "{\"status\":\"ACTIVE\"}");
    }

    @Scheduled(fixedRateString = "${auth.lockout.auto-unlock-check-interval-ms:60000}")
    @Transactional
    public void autoUnlockExpiredLockouts() {
        try {
            var cutoff = OffsetDateTime.now().minusMinutes(autoUnlockMinutes);
            var expired = repo.findByStatusAndUpdatedAtBefore("LOCKED", cutoff);
            for (var user : expired) {
                user.setStatus("ACTIVE");
                user.setFailedLoginCount(0);
                user.setUpdatedAt(OffsetDateTime.now());
                repo.save(user);
                audit(null, user, "UPDATE", "{\"status\":\"LOCKED\"}", "{\"status\":\"ACTIVE\"}");
            }
        } catch (Exception e) {
            log.error("Auto-unlock scheduled job failed", e);
        }
    }
}
