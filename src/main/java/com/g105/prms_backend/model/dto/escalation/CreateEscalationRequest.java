package com.g105.prms_backend.model.dto.escalation;
import jakarta.validation.constraints.NotBlank; import jakarta.validation.constraints.NotNull; import lombok.Data; import java.util.UUID;
@Data public class CreateEscalationRequest { @NotNull UUID conflictCaseId; @NotBlank String recommendedOption; @NotBlank String finalAnalysis; }
