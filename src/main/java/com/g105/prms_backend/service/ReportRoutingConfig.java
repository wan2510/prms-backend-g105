package com.g105.prms_backend.service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import org.springframework.stereotype.Component;

/**
 * Ma trận định tuyến báo cáo (Sender role → Recipient role → Report type).
 *
 * <p>Đặt ở một nơi DUY NHẤT (không rải if/else trong controller/service) để sau
 * này thêm một loại báo cáo chỉ cần thêm một dòng ở {@link #ROUTES}. Có thể nâng
 * cấp thành bảng CSDL sau; hiện giữ ở config để demo gọn, không cần seed.
 *
 * <p>Ma trận 8 dòng (chốt với PO): Staff KHÔNG phải người gửi. Director là cấp
 * DUYỆT mọi báo cáo (không nằm trong cột recipient của việc gửi thường ngày, mà
 * là người approve/reject ở bước cuối).
 */
@Component
public class ReportRoutingConfig {

    /** Một tuyến báo cáo: ai gửi cho ai và ra loại báo cáo nào. */
    public record Route(String senderRole, String recipientRole,
                        String typeCode, String typeName) {
    }

    /** Nhãn hiển thị của các role (không phụ thuộc i18n phía FE). */
    private static final Map<String, String> ROLE_NAMES = Map.of(
            "DIRECTOR", "Director",
            "RESOURCE_MANAGER", "Resource Manager",
            "PROJECT_MANAGER", "Project Manager",
            "TEAM_LEAD", "Team Lead",
            "HR", "Human Resource");

    /** 8 tuyến đã chốt. */
    private static final List<Route> ROUTES = List.of(
            new Route("PROJECT_MANAGER", "DIRECTOR", "PROJECT_STATUS", "Project Status Report"),
            new Route("PROJECT_MANAGER", "RESOURCE_MANAGER", "RESOURCE_REQUIREMENT", "Resource Requirement Report"),
            new Route("TEAM_LEAD", "RESOURCE_MANAGER", "TEAM_RESOURCE", "Team Resource Report"),
            new Route("RESOURCE_MANAGER", "DIRECTOR", "RESOURCE_ALLOCATION", "Resource Allocation Report"),
            new Route("HR", "DIRECTOR", "WORKFORCE", "Workforce Report"),
            new Route("HR", "RESOURCE_MANAGER", "EMPLOYEE_CAPACITY", "Employee Capacity Report"),
            new Route("RESOURCE_MANAGER", "PROJECT_MANAGER", "ALLOCATION_STATUS", "Allocation Status Report"),
            new Route("TEAM_LEAD", "PROJECT_MANAGER", "TEAM_ALLOCATION", "Team Allocation Report"));

    /** Các tuyến mà một role được phép GỬI (dùng dựng dropdown "Gửi báo cáo cho…"). */
    public List<Route> routesForSender(String senderRole) {
        return ROUTES.stream()
                .filter(r -> r.senderRole().equalsIgnoreCase(senderRole))
                .collect(Collectors.toList());
    }

    /** Xác định tuyến từ (sender, recipient); rỗng nếu tổ hợp không hợp lệ. */
    public Optional<Route> resolve(String senderRole, String recipientRole) {
        return ROUTES.stream()
                .filter(r -> r.senderRole().equalsIgnoreCase(senderRole)
                        && r.recipientRole().equalsIgnoreCase(recipientRole))
                .findFirst();
    }

    public String roleName(String roleCode) {
        return ROLE_NAMES.getOrDefault(roleCode, roleCode);
    }

    /** true nếu role này có ít nhất một tuyến được gửi. */
    public boolean isSender(String roleCode) {
        return ROUTES.stream().anyMatch(r -> r.senderRole().equalsIgnoreCase(roleCode));
    }

    /** Bản đồ recipient→typeName cho một sender (tiện cho FE hiển thị). */
    public Map<String, String> recipientTypeNames(String senderRole) {
        Map<String, String> out = new LinkedHashMap<>();
        for (Route r : routesForSender(senderRole)) {
            out.put(r.recipientRole(), r.typeName());
        }
        return out;
    }
}
