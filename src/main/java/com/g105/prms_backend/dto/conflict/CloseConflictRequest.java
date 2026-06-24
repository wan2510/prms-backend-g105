package com.g105.prms_backend.dto.conflict;
import jakarta.validation.constraints.NotBlank; import lombok.Data;
@Data public class CloseConflictRequest { @NotBlank String action; boolean force; }
