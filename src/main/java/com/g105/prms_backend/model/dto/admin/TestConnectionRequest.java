package com.g105.prms_backend.model.dto.admin;

import lombok.Data;

/**
 * SCR-53 — Test Connection: cho phép test credential đang nhập trên form
 * TRƯỚC khi lưu; cả 2 field null → test config đang hiệu lực.
 */
@Data
public class TestConnectionRequest {
    private String organization;
    private String pat;
}
