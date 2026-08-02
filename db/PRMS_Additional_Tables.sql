-- ============================================================
-- PRMS_Additional_Tables.sql  (BỔ SUNG cho PRMS_Database.sql — rule 9)
-- 5 bảng code cần nhưng schema mới thiếu -> THÊM (không xoá chức năng).
-- Tên CỘT đặt trùng đúng với Entity hiện tại để KHÔNG phải sửa 5 entity này.
-- FK trỏ sang bảng đã đổi tên: conflict / staff / account / skill_update_request.
-- CHẠY SAU PRMS_Database.sql.
-- ============================================================
USE [PRMS_DB];
GO

-- 1) resolution_proposal (Propose/Respond — Vote.proposal_id trỏ vào đây)
CREATE TABLE [resolution_proposal] (
    proposal_id      BIGINT IDENTITY(1,1) NOT NULL,
    conflict_case_id BIGINT               NOT NULL,   -- FK -> conflict
    proposed_by_id   INT                  NOT NULL,   -- FK -> staff
    option_type      NVARCHAR(100)        NOT NULL,
    description      NVARCHAR(MAX)         NULL,
    response_status  NVARCHAR(30)         NOT NULL DEFAULT N'PENDING',
    responded_by_id  INT                  NULL,        -- FK -> staff
    responded_at     DATETIME2(0)         NULL,
    created_at       DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    updated_at       DATETIME2(0)         NULL,
    CONSTRAINT pk_resolution_proposal PRIMARY KEY (proposal_id),
    CONSTRAINT fk_rp_conflict     FOREIGN KEY (conflict_case_id) REFERENCES [conflict](conflict_id),
    CONSTRAINT fk_rp_proposed_by  FOREIGN KEY (proposed_by_id)   REFERENCES [staff](staff_id),
    CONSTRAINT fk_rp_responded_by FOREIGN KEY (responded_by_id)  REFERENCES [staff](staff_id)
);
GO

-- 2) evaluation_schedule (TL xếp lịch đánh giá skill)
CREATE TABLE [evaluation_schedule] (
    schedule_id      BIGINT IDENTITY(1,1) NOT NULL,
    skill_request_id BIGINT               NULL,        -- FK -> skill_update_request
    staff_id         INT                  NOT NULL,    -- FK -> staff
    team_lead_id     INT                  NOT NULL,    -- FK -> staff
    proposed_time    DATETIME2(0)         NOT NULL,
    scope            NVARCHAR(500)        NOT NULL,
    status           NVARCHAR(30)         NOT NULL DEFAULT N'PENDING',
    decline_reason   NVARCHAR(300)        NULL,
    responded_at     DATETIME2(0)         NULL,
    deleted          BIT                  NOT NULL DEFAULT 0,
    created_at       DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    updated_at       DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    CONSTRAINT pk_evaluation_schedule PRIMARY KEY (schedule_id),
    CONSTRAINT fk_es_skill_request FOREIGN KEY (skill_request_id) REFERENCES [skill_update_request](skill_update_request_id),
    CONSTRAINT fk_es_staff         FOREIGN KEY (staff_id)         REFERENCES [staff](staff_id),
    CONSTRAINT fk_es_team_lead     FOREIGN KEY (team_lead_id)     REFERENCES [staff](staff_id)
);
GO

-- 3) timesheet (log giờ làm theo project)
CREATE TABLE [timesheet] (
    timesheet_id   BIGINT IDENTITY(1,1) NOT NULL,
    staff_id       INT                  NOT NULL,      -- FK -> staff
    project_id     BIGINT               NOT NULL,      -- FK -> project
    work_date      DATE                 NOT NULL,
    logged_hours   DECIMAL(5,2)         NOT NULL,
    note           NVARCHAR(500)        NULL,
    status         NVARCHAR(30)         NOT NULL DEFAULT N'SUBMITTED',
    reject_reason  NVARCHAR(500)        NULL,
    reviewed_by_id INT                  NULL,          -- FK -> staff
    reviewed_at    DATETIME2(0)         NULL,
    deleted        BIT                  NOT NULL DEFAULT 0,
    created_at     DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    updated_at     DATETIME2(0)         NULL,
    CONSTRAINT pk_timesheet PRIMARY KEY (timesheet_id),
    CONSTRAINT fk_ts_staff       FOREIGN KEY (staff_id)       REFERENCES [staff](staff_id),
    CONSTRAINT fk_ts_project     FOREIGN KEY (project_id)     REFERENCES [project](project_id),
    CONSTRAINT fk_ts_reviewed_by FOREIGN KEY (reviewed_by_id) REFERENCES [staff](staff_id),
    CONSTRAINT chk_ts_hours CHECK (logged_hours >= 0)
);
GO

-- 4) import_batch (import nhân sự Excel — imported_by_id -> account)
CREATE TABLE [import_batch] (
    batch_id        BIGINT IDENTITY(1,1) NOT NULL,
    imported_by_id  INT                  NOT NULL,      -- FK -> account
    source_filename NVARCHAR(500)        NULL,
    total_rows      INT                  NOT NULL DEFAULT 0,
    created_count   INT                  NOT NULL DEFAULT 0,
    updated_count   INT                  NOT NULL DEFAULT 0,
    failed_count    INT                  NOT NULL DEFAULT 0,
    error_log       NVARCHAR(MAX)        NULL,
    imported_at     DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    CONSTRAINT pk_import_batch PRIMARY KEY (batch_id),
    CONSTRAINT fk_ib_account FOREIGN KEY (imported_by_id) REFERENCES [account](account_id)
);
GO

-- 5) escalation_case (RM đẩy conflict lên Director)
CREATE TABLE [escalation_case] (
    escalation_case_id BIGINT IDENTITY(1,1) NOT NULL,
    conflict_case_id   BIGINT               NOT NULL,   -- FK -> conflict
    created_by_rm_id   INT                  NULL,        -- FK -> staff
    recommended_option NVARCHAR(100)        NULL,
    final_analysis     NVARCHAR(MAX)        NULL,
    director_decision  NVARCHAR(MAX)        NULL,
    decision_rationale NVARCHAR(MAX)        NULL,
    decision_at        DATETIME2(0)         NULL,
    status             NVARCHAR(30)         NOT NULL DEFAULT N'PENDING',
    created_at         DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    updated_at         DATETIME2(0)         NULL,
    CONSTRAINT pk_escalation_case PRIMARY KEY (escalation_case_id),
    CONSTRAINT fk_ec_conflict      FOREIGN KEY (conflict_case_id) REFERENCES [conflict](conflict_id),
    CONSTRAINT fk_ec_created_by_rm FOREIGN KEY (created_by_rm_id) REFERENCES [staff](staff_id)
);
GO

CREATE INDEX idx_rp_conflict ON [resolution_proposal](conflict_case_id);
CREATE INDEX idx_es_staff    ON [evaluation_schedule](staff_id);
CREATE INDEX idx_ts_staff    ON [timesheet](staff_id, work_date) WHERE deleted = 0;
CREATE INDEX idx_ec_conflict ON [escalation_case](conflict_case_id);
GO
PRINT N'✅ 5 bảng bổ sung (khớp entity, giữ chức năng) đã tạo.';
GO
