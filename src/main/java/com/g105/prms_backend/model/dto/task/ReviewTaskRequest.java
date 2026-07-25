package com.g105.prms_backend.model.dto.task;

import lombok.Data;

/** TL duyệt/từ chối xác nhận hoàn thành task (màn Duyệt Timesheet). */
@Data
public class ReviewTaskRequest {
    /** APPROVE | REJECT */
    private String decision;
    /** Bắt buộc khi REJECT. */
    private String reason;
}
