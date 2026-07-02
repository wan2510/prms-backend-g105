package com.g105.prms_backend.model.dto.escalation;
import jakarta.validation.constraints.NotBlank; import lombok.Data;
@Data public class ImplementRequest { @NotBlank String implementationNotes; }
