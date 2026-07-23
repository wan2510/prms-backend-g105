package com.g105.prms_backend.model.dto.conflict;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/** SCR-36 Vote mode — bầu Approve/Reject trên một phương án. */
@Data
public class CastVoteRequest {
    @NotBlank
    @Pattern(regexp = "APPROVE|REJECT", message = "decision phải là APPROVE hoặc REJECT")
    String decision;

    @Size(max = 300)
    String comment;
}
