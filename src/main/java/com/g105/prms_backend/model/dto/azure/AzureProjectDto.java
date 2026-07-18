package com.g105.prms_backend.model.dto.azure;

import lombok.Builder;
import lombok.Data;

/** EXT-03 — một project trên Azure DevOps. */
@Data
@Builder
public class AzureProjectDto {
    private String id;
    private String name;
    private String state;
}
