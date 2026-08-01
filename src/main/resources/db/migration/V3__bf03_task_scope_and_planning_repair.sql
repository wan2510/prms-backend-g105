-- BF-03 / SCR-29, SCR-30: align executable schema with canonical PRMS schema.
-- Safe for databases that were created by either the legacy V2 migration or ddl-auto.

IF OBJECT_ID('dbo.project_milestone', 'U') IS NULL
BEGIN
    CREATE TABLE dbo.project_milestone (
        milestone_id BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
        project_id BIGINT NOT NULL,
        milestone_name NVARCHAR(200) NOT NULL,
        start_date DATE NOT NULL,
        end_date DATE NOT NULL,
        description NVARCHAR(500) NULL,
        status NVARCHAR(30) NOT NULL DEFAULT N'PENDING',
        deleted BIT NOT NULL DEFAULT 0,
        created_at DATETIMEOFFSET(7) NOT NULL DEFAULT SYSDATETIMEOFFSET(),
        updated_at DATETIMEOFFSET(7) NULL,
        CONSTRAINT FK_project_milestone_project FOREIGN KEY (project_id) REFERENCES dbo.project(project_id),
        CONSTRAINT CK_project_milestone_dates CHECK (end_date >= start_date)
    );
END;

IF COL_LENGTH('dbo.project_scope', 'in_scope') IS NULL
    ALTER TABLE dbo.project_scope ADD in_scope BIT NULL;
IF COL_LENGTH('dbo.project_scope', 'notes') IS NULL
    ALTER TABLE dbo.project_scope ADD notes NVARCHAR(500) NULL;
IF COL_LENGTH('dbo.project_scope', 'deleted') IS NULL
    ALTER TABLE dbo.project_scope ADD deleted BIT NOT NULL CONSTRAINT DF_project_scope_deleted DEFAULT 0;
IF COL_LENGTH('dbo.project_scope', 'scope_name') IS NULL
    ALTER TABLE dbo.project_scope ADD scope_name NVARCHAR(200) NULL;
IF COL_LENGTH('dbo.project_scope', 'status') IS NULL
    ALTER TABLE dbo.project_scope ADD status NVARCHAR(30) NULL;

UPDATE dbo.project_scope
SET in_scope = CASE WHEN UPPER(ISNULL(status, 'IN_SCOPE')) = 'OUT_OF_SCOPE' THEN 0 ELSE 1 END
WHERE in_scope IS NULL;
UPDATE dbo.project_scope
SET scope_name = LEFT(COALESCE(NULLIF(description, ''), N'Scope'), 200)
WHERE scope_name IS NULL;
UPDATE dbo.project_scope
SET status = CASE WHEN in_scope = 1 THEN N'IN_SCOPE' ELSE N'OUT_OF_SCOPE' END
WHERE status IS NULL;

IF COL_LENGTH('dbo.task', 'milestone_id') IS NULL
    ALTER TABLE dbo.task ADD milestone_id BIGINT NULL;
IF COL_LENGTH('dbo.task', 'scope_id') IS NULL
    ALTER TABLE dbo.task ADD scope_id BIGINT NULL;
IF NOT EXISTS (SELECT 1 FROM sys.foreign_keys WHERE name = 'FK_task_milestone')
    ALTER TABLE dbo.task ADD CONSTRAINT FK_task_milestone FOREIGN KEY (milestone_id)
        REFERENCES dbo.project_milestone(milestone_id);
IF NOT EXISTS (SELECT 1 FROM sys.foreign_keys WHERE name = 'FK_task_scope')
    ALTER TABLE dbo.task ADD CONSTRAINT FK_task_scope FOREIGN KEY (scope_id)
        REFERENCES dbo.project_scope(scope_id);
