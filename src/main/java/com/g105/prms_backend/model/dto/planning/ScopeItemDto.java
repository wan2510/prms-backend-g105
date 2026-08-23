package com.g105.prms_backend.model.dto.planning;

import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/**
 * SCR-29 / UC-22 — Scope item row.
 *
 * <p>DTO đầu ra mô tả một mục phạm vi công việc của dự án. Backend gửi cho
 * client ở bước xem danh sách scope ({@code GET /api/pm/planning/scope-items},
 * PM xem dự án mình sở hữu còn DIRECTOR xem read-only) và trả về sau khi tạo
 * hoặc cập nhật một mục ({@code POST}, {@code PUT /api/pm/planning/scope-items}).
 */
@Getter
@Setter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ScopeItemDto {
    private Long scopeId;
    private Long projectId;
    private String projectName;
    private String description;
    /**
     * true = In-Scope, false = Out-of-Scope.
     *
     * <p>Cờ này quyết định hạng mục nằm trong hay ngoài cam kết của dự án, nên
     * là căn cứ để PM từ chối các yêu cầu phát sinh ngoài phạm vi. Ở chiều ra
     * dùng kiểu nguyên thuỷ vì giá trị luôn đã được xác định trong DB.
     */
    private boolean inScope;
    private String notes;
    private OffsetDateTime createdAt;
}
