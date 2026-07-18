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
public class AzureDevOpsClient {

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

    // ── Cấu hình ────────────────────────────────────────────────────────

    public boolean isConfigured() {
        return organization != null && !organization.isBlank()
                && pat != null && !pat.isBlank();
    }

    private void requireConfigured() {
        if (!isConfigured()) {
            throw new AppException(
                    "Azure DevOps chưa được cấu hình. Cần đặt azure.devops.organization và azure.devops.pat.",
                    HttpStatus.SERVICE_UNAVAILABLE);
        }
    }

    private String baseUrl() {
        return "https://dev.azure.com/" + organization.trim();
    }

    private String authHeader() {
        // Azure DevOps Basic auth: base64 của ":<PAT>"
        String token = ":" + pat.trim();
        return "Basic " + Base64.getEncoder().encodeToString(token.getBytes(StandardCharsets.UTF_8));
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
                baseUrl() + "/_apis/projects?api-version=" + apiVersion, null, null);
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
                baseUrl() + "/" + enc(project) + "/_apis/wit/wiql?api-version=" + apiVersion,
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
                        + "&api-version=" + apiVersion,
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
                        + "?api-version=" + apiVersion,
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
                baseUrl() + "/_apis/wit/workitems/" + workItemId + "?api-version=" + apiVersion,
                "application/json-patch+json", patch.toString());
        return toDto(res);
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
