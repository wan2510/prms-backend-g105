package com.g105.prms_backend.dto.conflict;
import jakarta.validation.constraints.NotBlank; import lombok.Data;
@Data public class ProposeResolutionRequest { @NotBlank String resolutionType; @NotBlank String description; }
