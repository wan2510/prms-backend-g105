package com.g105.prms_backend.model.dto.allocationrequest;

import lombok.Data;

/** SCR-48 — TL không đáp ứng được nhân sự → raise conflict. */
@Data
public class RaiseConflictReq {
    private String note;
}
