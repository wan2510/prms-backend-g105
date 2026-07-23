package com.g105.prms_backend.model.dto.planning;

import java.time.OffsetDateTime;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

/** SCR-29 / UC-22 — Scope item row. */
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
    /** true = In-Scope, false = Out-of-Scope. */
    private boolean inScope;
    private String notes;
    private OffsetDateTime createdAt;
}
