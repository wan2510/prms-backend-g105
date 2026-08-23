package com.g105.prms_backend.service;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.azure.AzureProjectDto;
import com.g105.prms_backend.model.dto.azure.AzureWorkItemDto;

/**
 * FE-05 / EXT-01..03 — tầng tích hợp Azure DevOps (REST API v7.1).
 *
 * Cấu hình qua application.properties / biến môi trường:
 *   azure.devops.organization = tên tổ chức (vd: my-org)
 *   azure.devops.pat          = Personal Access Token
 *   azure.devops.api-version  = 7.1 (mặc định)
 *
 * Khi CHƯA cấu hình (org/pat trống) → ném 503 rõ ràng, KHÔNG trả dữ liệu giả.
 * Sync thất bại không làm hỏng nghiệp vụ PRMS (bên gọi tự quyết định nuốt lỗi).
 */
@Service
@lombok.RequiredArgsConstructor
public class AzureDevOpsClient {

    /** SCR-53 — config lưu DB (Admin nhập qua UI) được ƯU TIÊN hơn properties. */
    private final com.g105.prms_backend.repository.SystemConfigRepository configRepo;

    @Value("${azure.devops.organization:}")
    private String organization;

    @Value("${azure.devops.pat:}")
    private String pat;

    @Value("${azure.devops.api-version:7.1}")
    private String apiVersion;

    private final HttpClient http = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(15))
            .build();
    private final ObjectMapper mapper = new ObjectMapper();

    // ── Cấu hình (SCR-53: DB trước, properties fallback) ────────────────

    private java.util.Optional<com.g105.prms_backend.model.entity.SystemConfig> dbConfig() {
        try {
            return configRepo.findTopByOrderByConfigIdAsc();
        } catch (Exception e) {
            // Bảng chưa tồn tại (lần chạy đầu trước khi ddl-auto tạo) -> fallback properties
            return java.util.Optional.empty();
        }
    }

    private static boolean notBlank(String s) {
        return s != null && !s.isBlank();
    }

    /** Org hiệu lực: DB (nếu có giá trị) > properties. */
    public String effectiveOrganization() {
        return dbConfig().map(c -> c.getOrganization()).filter(AzureDevOpsClient::notBlank)
                .orElse(organization);
    }

    private String effectivePat() {
        return dbConfig().map(c -> c.getPatToken()).filter(AzureDevOpsClient::notBlank)
                .orElse(pat);
    }

    private String effectiveApiVersion() {
        return dbConfig().map(c -> c.getApiVersion()).filter(AzureDevOpsClient::notBlank)
                .orElse(apiVersion);
    }

    /** SCR-53 — nguồn config đang hiệu lực (hiển thị cho Admin): DATABASE | PROPERTIES | NONE. */
    public String configSource() {
        boolean db = dbConfig().map(c -> notBlank(c.getOrganization()) && notBlank(c.getPatToken()))
                .orElse(false);
        if (db) return "DATABASE";
        return (notBlank(organization) && notBlank(pat)) ? "PROPERTIES" : "NONE";
    }

    public boolean isConfigured() {
        return notBlank(effectiveOrganization()) && notBlank(effectivePat());
    }

    private void requireConfigured() {
        if (!isConfigured()) {
            throw new AppException(
                    "Azure DevOps chưa được cấu hình. Admin cần nhập Organization + PAT ở màn System Config.",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private String baseUrl() {
        return "https://dev.azure.com/" + effectiveOrganization().trim();
    }

    private String authHeader() {
        // Azure DevOps Basic auth: base64 của ":<PAT>"
        String token = ":" + effectivePat().trim();
        return "Basic " + Base64.getEncoder().encodeToString(token.getBytes(StandardCharsets.UTF_8));
    }

    /**
     * SCR-53 — Test Connection: thử gọi danh sách project với credential được
     * truyền vào (chưa lưu); org/pat null → dùng config đang hiệu lực.
     * Trả về số project thấy được; lỗi -> AppException với thông điệp rõ.
     */
    public int testConnection(String testOrg, String testPat) {
        String org = notBlank(testOrg) ? testOrg.trim() : effectiveOrganization();
        String token = notBlank(testPat) ? testPat.trim() : effectivePat();
        if (!notBlank(org) || !notBlank(token)) {
            throw new AppException("Thiếu Organization hoặc PAT để kiểm tra kết nối.",
                    HttpStatus.BAD_REQUEST);
        }
        String auth = "Basic " + Base64.getEncoder()
                .encodeToString((":" + token).getBytes(StandardCharsets.UTF_8));
        try {
            HttpRequest req = HttpRequest.newBuilder()
                    .uri(URI.create("https://dev.azure.com/" + org
                            + "/_apis/projects?api-version=" + effectiveApiVersion()))
                    .timeout(Duration.ofSeconds(30))
                    .header("Authorization", auth)
                    .header("Accept", "application/json")
                    .GET().build();
            HttpResponse<String> res = http.send(req,
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            if (res.statusCode() >= 200 && res.statusCode() < 300) {
                JsonNode root = mapper.readTree(res.body());
                return root.path("count").asInt(root.path("value").size());
            }
            throw new AppException("Azure DevOps từ chối kết nối (HTTP " + res.statusCode()
                    + ") — kiểm tra lại Organization/PAT.", HttpStatus.BAD_GATEWAY);
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException("Không kết nối được Azure DevOps: " + e.getMessage(),
                    HttpStatus.BAD_GATEWAY);
        }
    }

    private String enc(String s) {
        // URLEncoder mã hoá space thành '+' (dành cho form). Trong path của URL
        // Azure cần '%20' -> đổi lại, nhờ vậy dùng TÊN project có dấu cách
        // (vd "Website Portal Revamp") cũng chạy đúng, không chỉ GUID.
        return java.net.URLEncoder.encode(s, StandardCharsets.UTF_8).replace("+", "%20");
    }

    // ── HTTP helper ─────────────────────────────────────────────────────

    private JsonNode send(String method, String url, String contentType, String body) {
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder()
                    .uri(URI.create(url))
                    .timeout(Duration.ofSeconds(30))
                    .header("Authorization", authHeader())
                    .header("Accept", "application/json");
            if (body != null) {
                b.header("Content-Type", contentType);
                b.method(method, HttpRequest.BodyPublishers.ofString(body, StandardCharsets.UTF_8));
            } else {
                b.method(method, HttpRequest.BodyPublishers.noBody());
            }

            HttpResponse<String> res = http.send(b.build(),
                    HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
            int code = res.statusCode();
            if (code >= 200 && code < 300) {
                String rb = res.body();
                return (rb == null || rb.isBlank()) ? mapper.createObjectNode() : mapper.readTree(rb);
            }
            String snippet = res.body() != null && res.body().length() > 300
                    ? res.body().substring(0, 300) : res.body();
            throw new AppException("Azure DevOps trả lỗi HTTP " + code + ": " + snippet,
                    HttpStatus.BAD_GATEWAY);
        } catch (AppException e) {
            throw e;
        } catch (Exception e) {
            throw new AppException("Không gọi được Azure DevOps: " + e.getMessage(),
                    HttpStatus.BAD_GATEWAY);
        }
    }

    // ── EXT-03: danh sách project ───────────────────────────────────────

    public List<AzureProjectDto> listProjects() {
        requireConfigured();
        JsonNode root = send("GET",
                baseUrl() + "/_apis/projects?api-version=" + effectiveApiVersion(), null, null);
        List<AzureProjectDto> out = new ArrayList<>();
        for (JsonNode p : root.path("value")) {
            out.add(AzureProjectDto.builder()
                    .id(p.path("id").asText(null))
                    .name(p.path("name").asText(null))
                    .state(p.path("state").asText(null))
                    .build());
        }
        return out;
    }

    // ── Work items (tasks) ──────────────────────────────────────────────

    /** Liệt kê work item của một project qua WIQL rồi lấy chi tiết. */
    public List<AzureWorkItemDto> listWorkItems(String project) {
        requireConfigured();
        // Dùng macro @project: Azure lấy project theo ngữ cảnh URL (chấp nhận cả
        // GUID lẫn tên). KHÔNG lọc [System.TeamProject]='<GUID>' vì trường này
        // yêu cầu TÊN project -> gây lỗi 400 "project not found in hierarchy".
        String wiql = "{\"query\":\"SELECT [System.Id] FROM WorkItems "
                + "WHERE [System.TeamProject] = @project "
                + "ORDER BY [System.ChangedDate] DESC\"}";
        JsonNode idsRoot = send("POST",
                baseUrl() + "/" + enc(project) + "/_apis/wit/wiql?api-version=" + effectiveApiVersion(),
                "application/json", wiql);

        List<String> ids = new ArrayList<>();
        for (JsonNode wi : idsRoot.path("workItems")) {
            ids.add(wi.path("id").asText());
            if (ids.size() >= 200) break; // an toàn: chặn trần
        }
        if (ids.isEmpty()) {
            return List.of();
        }

        String csv = ids.stream().collect(Collectors.joining(","));
        JsonNode itemsRoot = send("GET",
                baseUrl() + "/_apis/wit/workitems?ids=" + csv
                        + "&fields=System.Id,System.Title,System.State,System.WorkItemType,System.AssignedTo"
                        + "&api-version=" + effectiveApiVersion(),
                null, null);

        List<AzureWorkItemDto> out = new ArrayList<>();
        for (JsonNode it : itemsRoot.path("value")) {
            out.add(toDto(it));
        }
        return out;
    }

    /** Tạo work item mới; trả về item vừa tạo (kèm id Azure). */
    public AzureWorkItemDto createWorkItem(String project, String type, String title, String description) {
        requireConfigured();
        String wiType = (type == null || type.isBlank()) ? "Task" : type;
        ArrayNode patch = mapper.createArrayNode();
        patch.add(field("add", "/fields/System.Title", title == null ? "" : title));
        if (description != null && !description.isBlank()) {
            patch.add(field("add", "/fields/System.Description", description));
        }
        JsonNode res = send("POST",
                baseUrl() + "/" + enc(project) + "/_apis/wit/workitems/$" + enc(wiType)
                        + "?api-version=" + effectiveApiVersion(),
                "application/json-patch+json", patch.toString());
        return toDto(res);
    }

    /** Cập nhật title/state của work item theo id Azure. */
    public AzureWorkItemDto updateWorkItem(long workItemId, String title, String state) {
        requireConfigured();
        ArrayNode patch = mapper.createArrayNode();
        if (title != null && !title.isBlank()) {
            patch.add(field("add", "/fields/System.Title", title));
        }
        if (state != null && !state.isBlank()) {
            patch.add(field("add", "/fields/System.State", state));
        }
        if (patch.isEmpty()) {
            throw new AppException("Không có trường nào để cập nhật", HttpStatus.BAD_REQUEST);
        }
        JsonNode res = send("PATCH",
                baseUrl() + "/_apis/wit/workitems/" + workItemId + "?api-version=" + effectiveApiVersion(),
                "application/json-patch+json", patch.toString());
        return toDto(res);
    }

    /**
     * Gán người phụ trách work item bên Azure theo EMAIL (System.AssignedTo).
     *
     * <p>Vì sao tách riêng khỏi {@link #updateWorkItem}: đây là hệ quả của một
     * quyết định RIÊNG (RM vừa nhận ứng viên cho một allocation gắn task), không
     * phải một lần sửa title/state thông thường — tách hàm để chỗ gọi (RM nhận
     * ứng viên) đọc rõ ý định, và để không phải sửa chữ ký {@link #updateWorkItem}
     * đang được gọi ở nhiều nơi khác.
     *
     * <p>Azure nhận AssignedTo qua email/UPN dạng chuỗi tự do — Azure tự đối
     * chiếu với thành viên trong organization. Nếu email không khớp thành viên
     * nào bên Azure, Azure trả lỗi patch chứ PRMS không tự dò/suy đoán; lỗi đó
     * được bọc lại thành cảnh báo (xem AllocationRequestService.acceptCandidate)
     * để KHÔNG chặn việc nhận ứng viên chỉ vì đồng bộ Azure thất bại — allocation
     * trong PRMS là nguồn sự thật, Azure chỉ là bản phản chiếu.
     */
    public AzureWorkItemDto assignWorkItem(long workItemId, String assigneeEmail) {
        requireConfigured();
        if (assigneeEmail == null || assigneeEmail.isBlank()) {
            throw new AppException("Cần email của nhân sự để gán trên Azure DevOps", HttpStatus.BAD_REQUEST);
        }
        ArrayNode patch = mapper.createArrayNode();
        patch.add(field("add", "/fields/System.AssignedTo", assigneeEmail.trim()));
        JsonNode res = send("PATCH",
                baseUrl() + "/_apis/wit/workitems/" + workItemId + "?api-version=" + effectiveApiVersion(),
                "application/json-patch+json", patch.toString());
        return toDto(res);
    }

    // ── EXT: tạo PROJECT mới trên Azure (bất đồng bộ) ───────────────────

    /**
     * Tạo project mới trên Azure DevOps và trả về ID project vừa tạo.
     * Azure tạo project bất đồng bộ: POST -> "operation" -> poll đến khi
     * succeeded -> GET project để lấy id. Dùng khi PM tạo dự án trong PRMS.
     */
    public String createProject(String name, String description) {
        requireConfigured();
        String projName = sanitizeProjectName(name);
        if (projName.isBlank()) {
            throw new AppException("Tên dự án không hợp lệ để tạo trên Azure DevOps",
                    HttpStatus.BAD_REQUEST);
        }
        String templateId = pickProcessTemplateId();

        ObjectNode body = mapper.createObjectNode();
        body.put("name", projName);
        body.put("description", description == null ? "" : description);
        ObjectNode caps = mapper.createObjectNode();
        ObjectNode vc = mapper.createObjectNode();
        vc.put("sourceControlType", "Git");
        caps.set("versioncontrol", vc);
        ObjectNode pt = mapper.createObjectNode();
        pt.put("templateTypeId", templateId);
        caps.set("processTemplate", pt);
        body.set("capabilities", caps);
        body.put("visibility", "private");

        JsonNode op = send("POST",
                baseUrl() + "/_apis/projects?api-version=" + effectiveApiVersion(),
                "application/json", body.toString());
        String opId = op.path("id").asText(null);
        if (opId != null && !opId.isBlank()) {
            waitForOperation(opId);
        }
        JsonNode proj = send("GET",
                baseUrl() + "/_apis/projects/" + enc(projName) + "?api-version=" + effectiveApiVersion(),
                null, null);
        String id = proj.path("id").asText(null);
        return (id != null && !id.isBlank()) ? id : projName;
    }

    /** Chọn process template: ưu tiên Basic -> Agile -> cái đầu; fallback GUID Agile. */
    private String pickProcessTemplateId() {
        try {
            JsonNode root = send("GET",
                    baseUrl() + "/_apis/process/processes?api-version=" + effectiveApiVersion(), null, null);
            String first = null, agile = null, basic = null;
            for (JsonNode p : root.path("value")) {
                String id = p.path("id").asText(null);
                String nm = p.path("name").asText("");
                if (first == null) first = id;
                if ("Agile".equalsIgnoreCase(nm)) agile = id;
                if ("Basic".equalsIgnoreCase(nm)) basic = id;
            }
            if (basic != null) return basic;
            if (agile != null) return agile;
            if (first != null) return first;
        } catch (Exception ignore) {
            // dùng fallback
        }
        return "adcc42ab-9882-485e-a3ed-7678f01f66bc"; // Agile (built-in)
    }

    /** Poll operation cho tới khi succeeded (tối đa ~60s). */
    private void waitForOperation(String operationId) {
        String url = baseUrl() + "/_apis/operations/" + enc(operationId)
                + "?api-version=" + effectiveApiVersion();
        for (int i = 0; i < 30; i++) {
            JsonNode op = send("GET", url, null, null);
            String status = op.path("status").asText("");
            if ("succeeded".equalsIgnoreCase(status)) return;
            if ("failed".equalsIgnoreCase(status) || "cancelled".equalsIgnoreCase(status)) {
                throw new AppException("Tạo project Azure thất bại (operation " + status + ")",
                        HttpStatus.BAD_GATEWAY);
            }
            try {
                Thread.sleep(2000);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        throw new AppException("Tạo project Azure quá thời gian chờ", HttpStatus.GATEWAY_TIMEOUT);
    }

    /** Chuẩn hoá tên project cho hợp lệ với Azure (bỏ ký tự cấm, tối đa 64). */
    private String sanitizeProjectName(String name) {
        if (name == null) return "";
        String s = name.trim()
                .replaceAll("[\\\\/:*?\"<>|;#$+={}\\[\\],]", " ")
                .replaceAll("\\s+", " ")
                .trim();
        if (s.length() > 64) s = s.substring(0, 64).trim();
        while (!s.isEmpty() && (s.charAt(0) == '_' || s.charAt(0) == '.')) {
            s = s.substring(1).trim();
        }
        return s;
    }

    // ── helpers ─────────────────────────────────────────────────────────

    private ObjectNode field(String op, String path, String value) {
        ObjectNode n = mapper.createObjectNode();
        n.put("op", op);
        n.put("path", path);
        n.put("value", value);
        return n;
    }

    private AzureWorkItemDto toDto(JsonNode it) {
        JsonNode f = it.path("fields");
        String assignee = f.path("System.AssignedTo").path("displayName").asText(null);
        return AzureWorkItemDto.builder()
                .id(it.path("id").asLong())
                .title(f.path("System.Title").asText(null))
                .state(f.path("System.State").asText(null))
                .workItemType(f.path("System.WorkItemType").asText(null))
                .assignedTo(assignee)
                .build();
    }
}