package com.g105.prms_backend.model.dto.resource;

import java.util.List;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PaginatedResourceResponse {
    private List<ResourceInventoryDto> content;
    private long totalElements;
}