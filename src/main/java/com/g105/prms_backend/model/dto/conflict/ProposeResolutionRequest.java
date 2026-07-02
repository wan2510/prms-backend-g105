package com.g105.prms_backend.model.dto.conflict;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ProposeResolutionRequest {

    @NotBlank
    String resolutionType;
    @NotBlank
    String description;
}
