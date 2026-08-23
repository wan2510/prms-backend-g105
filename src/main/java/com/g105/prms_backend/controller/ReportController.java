package com.g105.prms_backend.controller;

import java.util.List;
import java.util.Map;

import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.g105.prms_backend.exception.AppException;
import com.g105.prms_backend.model.dto.report.CreateReportRequest;
import com.g105.prms_backend.model.dto.report.ReportDto;
import com.g105.prms_backend.model.dto.report.ReviewReportRequest;
import com.g105.prms_backend.service.ReportService;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;

/**
 * BF-07/BF-09 — Periodic Resource Reporting.
 *
 * <p>Luồng DOCX mới: người gửi (PM/RM/TL/HR) chọn role nhận → tải template .docx
 * đã điền số liệu → điền nốt nhận định → nộp file → xem preview (PDF nếu server
 * convert được, không thì FE tự render) → Director duyệt/từ chối.
 */
@RestController
@RequestMapping("/api/reports")
@RequiredArgsConstructor
public class ReportController {

    private final ReportService svc;

    private static final String DOCX =
            "application/vnd.openxmlformats-officedocument.wordprocessingml.document";
    private static final String SENDERS =
            "hasAnyRole('TEAM_LEAD','PROJECT_MANAGER','RESOURCE_MANAGER','HR')";
    private static final String VIEWERS =
            "hasAnyRole('TEAM_LEAD','PROJECT_MANAGER','RESOURCE_MANAGER','HR','DIRECTOR')";

    // ── Danh sách / chi tiết (mọi role liên quan) ──────────────────────────
    @GetMapping
    @PreAuthorize(VIEWERS)
    public List<ReportDto> list(@RequestParam(required = false) String status,
                                 @RequestParam(required = false) String type,
                                 @RequestParam(required = false) Long projectId) {
        return svc.list(status, type, projectId);
    }

    @GetMapping("/{id}")
    @PreAuthorize(VIEWERS)
    public ReportDto detail(@PathVariable Long id) {
        return svc.detail(id);
    }

    // ── Luồng DOCX: routing → template → submit → preview → decision ───────

    /** "Gửi báo cáo cho…": các role nhận hợp lệ + loại báo cáo tương ứng. */
    @GetMapping("/routing")
    @PreAuthorize(SENDERS)
    public List<Map<String, String>> routing() {
        return svc.routing();
    }

    /** Danh mục loại báo cáo đang hoạt động (Admin cấu hình) để người gửi chọn khi nộp. */
    @GetMapping("/types")
    @PreAuthorize(SENDERS)
    public List<Map<String, Object>> reportTypes() {
        return svc.activeReportTypes();
    }

    /** Tải template .docx đã điền sẵn số liệu cho role nhận đã chọn. */
    @GetMapping("/template")
    @PreAuthorize(SENDERS)
    public ResponseEntity<byte[]> template(@RequestParam String recipientRole,
                                           @RequestParam(required = false) String period) {
        byte[] docx = svc.generateTemplate(recipientRole, period);
        String name = svc.templateFileName(recipientRole);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + name + "\"")
                .contentType(MediaType.parseMediaType(DOCX))
                .body(docx);
    }

    /** Nộp báo cáo (multipart): validate .docx, lưu file, tạo bản ghi SENT. */
    @PostMapping(path = "/submit", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @PreAuthorize(SENDERS)
    public ResponseEntity<ReportDto> submit(@RequestParam String recipientRole,
                                            @RequestParam(required = false) String period,
                                            @RequestParam(required = false) String title,
                                            @RequestParam(required = false) String note,
                                            @RequestParam(required = false) Integer reportTypeId,
                                            @RequestParam("file") MultipartFile file) {
        byte[] bytes;
        try {
            bytes = file.getBytes();
        } catch (Exception e) {
            throw new AppException("Không đọc được file tải lên", HttpStatus.BAD_REQUEST);
        }
        return ResponseEntity.ok(svc.submit(recipientRole, period, title, note, reportTypeId, bytes));
    }

    /** Tải file .docx đã nộp. */
    @GetMapping("/{id}/file")
    @PreAuthorize(VIEWERS)
    public ResponseEntity<byte[]> file(@PathVariable Long id) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"report_" + id + ".docx\"")
                .contentType(MediaType.parseMediaType(DOCX))
                .body(svc.file(id));
    }

    /** Bản PDF preview (404 nếu server không convert được → FE fallback render docx). */
    @GetMapping("/{id}/preview")
    @PreAuthorize(VIEWERS)
    public ResponseEntity<byte[]> preview(@PathVariable Long id) {
        return ResponseEntity.ok()
                .contentType(MediaType.APPLICATION_PDF)
                .body(svc.preview(id));
    }

    /** Director duyệt/từ chối báo cáo. */
    @PatchMapping("/{id}/decision")
    @PreAuthorize("hasRole('DIRECTOR')")
    public ResponseEntity<ReportDto> decide(@PathVariable Long id,
                                            @RequestParam String action,
                                            @RequestParam(required = false) String reason) {
        return ResponseEntity.ok(svc.decide(id, action, reason));
    }

    // ── Endpoint text cũ (giữ tương thích ngược, không dùng cho luồng DOCX) ─
    @PostMapping
    @PreAuthorize(SENDERS)
    public ResponseEntity<ReportDto> create(@Valid @RequestBody CreateReportRequest req) {
        return ResponseEntity.ok(svc.create(req));
    }

    @PutMapping("/{id}")
    @PreAuthorize(SENDERS)
    public ReportDto update(@PathVariable Long id, @Valid @RequestBody CreateReportRequest req) {
        return svc.update(id, req);
    }

    @PatchMapping("/{id}/review")
    @PreAuthorize("hasRole('RESOURCE_MANAGER')")
    public ResponseEntity<ReportDto> review(@PathVariable Long id, @Valid @RequestBody ReviewReportRequest req) {
        return ResponseEntity.ok(svc.review(id, req));
    }
}
