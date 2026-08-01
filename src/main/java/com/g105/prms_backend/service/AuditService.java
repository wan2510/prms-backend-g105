package com.g105.prms_backend.service;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.g105.prms_backend.model.entity.AuditLog;
import com.g105.prms_backend.model.entity.UserAccount;
import com.g105.prms_backend.repository.AuditLogRepository;

import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;


/**
 * Ghi audit_log. Bảng audit_log có 3 CHECK constraint bắt buộc phải tôn trọng
 * (KHÔNG sửa schema):
 *   - chk_audit_action   : action IN (CREATE, UPDATE, DELETE, SOFT_DELETE, RESTORE,
 *                          LOGIN, LOGOUT, IMPORT, EXPORT, APPROVE, REJECT, ESCALATE)
 *   - chk_audit_old_json : old_value IS NULL OR ISJSON(old_value) = 1
 *   - chk_audit_new_json : new_value IS NULL OR ISJSON(new_value) = 1
 *
 * Trước đây service ghi thẳng chuỗi thô (ví dụ "SUBMITTED") vào new_value nên vi phạm
 * chk_audit_new_json (SQL Error 547), và vì lỗi xảy ra lúc flush nên còn làm hỏng luôn
 * persistence context của nghiệp vụ đang chạy (AssertionFailure "... has a null
 * identifier"). Nay mọi giá trị đều được chuẩn hoá thành JSON hợp lệ, mọi action đều
 * được ánh xạ về đúng bộ từ vựng constraint cho phép, và việc ghi log chạy trong một
 * transaction riêng.
 */
@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository auditLogRepo;

    /** ObjectMapper riêng để không phụ thuộc cấu hình serialize của tầng web. */
    private static final ObjectMapper JSON = new ObjectMapper();

    /** Đúng bằng danh sách trong chk_audit_action. */
    private static final Set<String> ALLOWED_ACTIONS = Set.of(
            "CREATE", "UPDATE", "DELETE", "SOFT_DELETE", "RESTORE",
            "LOGIN", "LOGOUT", "IMPORT", "EXPORT", "APPROVE", "REJECT", "ESCALATE");

    /**
     * Các action nghiệp vụ đang dùng trong code nhưng KHÔNG nằm trong constraint.
     * Ánh xạ về giá trị hợp lệ gần nghĩa nhất; tên gốc vẫn được giữ lại trong new_value
     * (khoá "action") nên không mất thông tin audit.
     */
    private static final Map<String, String> ACTION_ALIASES = Map.ofEntries(
            Map.entry("CANCEL", "UPDATE"),
            Map.entry("SEND_CANDIDATE", "UPDATE"),
            Map.entry("RAISE_CONFLICT", "ESCALATE"),
            Map.entry("ACTIVATE", "UPDATE"),
            Map.entry("DEACTIVATE", "UPDATE"),
            Map.entry("DECISION", "UPDATE"),
            Map.entry("HR_DECISION", "UPDATE"),
            Map.entry("HR_STATUS_UPDATE", "UPDATE"),
            Map.entry("DIRECTOR_DECISION", "UPDATE"),
            Map.entry("RESPOND", "UPDATE"),
            Map.entry("WITHDRAW", "UPDATE"),
            Map.entry("TL_EVALUATION", "UPDATE"));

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

    /** Đưa action về đúng bộ từ vựng của chk_audit_action. */
    private String normalizeAction(String action) {
        if (action == null || action.isBlank()) {
            return "UPDATE";
        }
        String a = action.trim().toUpperCase();
        if (ALLOWED_ACTIONS.contains(a)) {
            return a;
        }
        return ACTION_ALIASES.getOrDefault(a, "UPDATE");
    }

    /**
     * Chuẩn hoá một giá trị thành JSON object/array hợp lệ cho ISJSON().
     * Lưu ý: ISJSON của SQL Server chỉ chấp nhận object/array (không chấp nhận scalar),
     * nên chuỗi thường luôn được bọc thành {"value":"..."}.
     */
    private String toJson(String raw) {
        if (raw == null || raw.isBlank()) {
            return null; // NULL luôn hợp lệ với constraint
        }
        String s = raw.trim();
        char c = s.charAt(0);
        if (c == '{' || c == '[') {
            try {
                JsonNode node = JSON.readTree(s);
                if (node.isObject() || node.isArray()) {
                    return s; // đã là JSON hợp lệ → giữ nguyên
                }
            } catch (Exception ignored) {
                // không phải JSON hợp lệ → rơi xuống nhánh bọc bên dưới
            }
        }
        try {
            return JSON.writeValueAsString(Map.of("value", s));
        } catch (Exception e) {
            return null;
        }
    }

    /**
     * Ghi 1 dòng audit trong transaction RIÊNG (REQUIRES_NEW): nếu ghi log thất bại thì
     * chỉ transaction của chính nó rollback, không làm hỏng persistence context của
     * nghiệp vụ đang gọi. Nhờ vậy khối try/catch ở phía caller mới thực sự có tác dụng.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void log(UserAccount actor, String entityType, Object entityId,
                    String action, String oldValue, String newValue) {
        String normalized = normalizeAction(action);
        String newJson = toJson(newValue);

        // Nếu action gốc bị ánh xạ, giữ lại tên gốc trong new_value để không mất ngữ nghĩa.
        if (action != null && !action.isBlank() && !normalized.equalsIgnoreCase(action.trim())) {
            try {
                Map<String, Object> payload = new LinkedHashMap<>();
                payload.put("action", action.trim().toUpperCase());
                if (newJson != null) {
                    payload.put("data", JSON.readTree(newJson));
                }
                newJson = JSON.writeValueAsString(payload);
            } catch (Exception ignored) {
                // giữ nguyên newJson
            }
        }

        auditLogRepo.save(AuditLog.builder()
                .actorAccount(actor)
                .entityType(entityType)
                .entityId(entityId != null ? String.valueOf(entityId) : "0")
                .action(normalized)
                .oldValue(toJson(oldValue))
                .newValue(newJson)
                .ipAddress(currentIp())
                .build());
    }
}
