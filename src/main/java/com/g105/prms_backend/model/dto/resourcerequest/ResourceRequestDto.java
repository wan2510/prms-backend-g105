package com.g105.prms_backend.model.dto.resourcerequest;

import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Response DTO cho danh sách/chi tiết Resource Request — KHÔNG trả entity
 * HiringRequest trực tiếp ra ngoài (field quan hệ LAZY như jobPosition/
 * requestedByRm gây lỗi/ vòng lặp khi Jackson serialize).
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ResourceRequestDto {
    private Long id;
    private String requestedByName;
    private String jobPositionName;
    private String jobLevelName;
    private int quantity;
    private String reason; // gồm title/priority/neededBy/justification đã gộp (xem CreateResourceRequestRequest)
    private String status; // PENDING | APPROVED | REJECTED | CANCELLED | FULFILLED
    private String decisionReason;
    private OffsetDateTime decidedAt;
    private OffsetDateTime createdAt;
}
