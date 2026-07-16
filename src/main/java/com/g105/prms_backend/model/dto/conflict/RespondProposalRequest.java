package com.g105.prms_backend.model.dto.conflict;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class RespondProposalRequest {
    @NotBlank
    String action; // Accept | Reject
    String counterComment;
}
