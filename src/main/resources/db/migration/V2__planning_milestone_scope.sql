-- =============================================
-- V2: SCR-29 Planning List — bảng milestone + project_scope
-- (UC-21 Milestone, UC-22 Scope). Additive; Hibernate ddl-auto=update tự
-- tạo khi chạy, script này để chạy tay khi cần / khi bật Flyway.
-- SQL Server (PRMS_DB).
-- =============================================

-- ── Milestone (UC-21) ────────────────────────────────────────────────
IF NOT EXISTS (SELECT 1 FROM sys.tables WHERE name = 'milestone')
CREATE TABLE [dbo].[milestone] (
    [milestone_id] BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    [project_id]   BIGINT               NOT NULL,
    [name]         VARCHAR(150)         NOT NULL,
    [target_date]  DATE                 NOT NULL,
    [description]  VARCHAR(500)         NULL,
    -- PLANNED | IN_PROGRESS | COMPLETED | CANCELLED (BR-02: CANCELLED thay cho xoá)
    [status]       VARCHAR(30)          NOT NULL,
    [deleted]      BIT                  NOT NULL DEFAULT 0,
    [created_at]   DATETIMEOFFSET(7)    NOT NULL DEFAULT SYSDATETIMEOFFSET(),
    [updated_at]   DATETIMEOFFSET(7)    NULL,
    CONSTRAINT [FK_milestone_project] FOREIGN KEY ([project_id])
        REFERENCES [dbo].[project]([project_id])
);

-- ── Scope item (UC-22) ───────────────────────────────────────────────
IF NOT EXISTS (SELECT 1 FROM sys.tables WHERE name = 'project_scope')
CREATE TABLE [dbo].[project_scope] (
    [scope_id]    BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
    [project_id]  BIGINT               NOT NULL,
    [description] VARCHAR(500)         NOT NULL,
    -- BR-01: true = In-Scope, false = Out-of-Scope (bắt buộc)
    [in_scope]    BIT                  NOT NULL,
    [notes]       VARCHAR(500)         NULL,
    [deleted]     BIT                  NOT NULL DEFAULT 0,
    [created_at]  DATETIMEOFFSET(7)    NOT NULL DEFAULT SYSDATETIMEOFFSET(),
    [updated_at]  DATETIMEOFFSET(7)    NULL,
    CONSTRAINT [FK_project_scope_project] FOREIGN KEY ([project_id])
        REFERENCES [dbo].[project]([project_id])
);
