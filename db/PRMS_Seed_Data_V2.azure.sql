-- ============================================================
-- PRMS_Seed_Data_V2.sql  — SEED DỮ LIỆU TEST ĐẦY ĐỦ (kèm XÓA SẠCH data cũ)
-- ------------------------------------------------------------
-- Chạy SAU khi đã có schema (PRMS_Database.sql + PRMS_Additional_Tables.sql)
-- và sau khi app đã khởi động ít nhất 1 lần (ddl-auto=update thêm cột phụ).
-- Script này TỰ BỔ SUNG các cột phụ nếu app chưa chạy -> chạy độc lập được.
--
-- KHÔNG đổi schema, KHÔNG đổi CHECK constraint. Chỉ INSERT/DELETE dữ liệu
-- + ALTER ADD COLUMN đúng những cột mà Hibernate ddl-auto sẽ tự thêm.
--
-- 18 tài khoản — MẬT KHẨU CHUNG: 123456   (đăng nhập bằng USERNAME)
--   admin / director / hr / rm / pm1 / pm2 / tl1 / tl2 / tl3 / staff1..staff9
-- ============================================================
SET QUOTED_IDENTIFIER ON;
SET ANSI_NULLS ON;
GO
-- [Bản Azure] Đã bỏ lệnh `USE [PRMS_DB];` ở đây — Azure SQL Database không
-- hỗ trợ USE. Hãy chọn đúng database PRMS_DB trong SSMS trước khi chạy.
SET NOCOUNT ON;
SET QUOTED_IDENTIFIER ON;   -- BẮT BUỘC: có bảng dùng filtered index -> DELETE cần ON
SET ANSI_NULLS ON;
GO

-- ============================================================
-- 1) XÓA SẠCH DỮ LIỆU CŨ
--    Chạy động trong batch chính -> giữ QUOTED_IDENTIFIER ON.
--    KHÔNG dùng sp_MSforeachtable (proc đó ép OFF -> lỗi 1934 với filtered index).
-- ============================================================
DECLARE @sql NVARCHAR(MAX);

SET @sql = N'';
SELECT @sql = @sql + N'ALTER TABLE ' + QUOTENAME(SCHEMA_NAME(schema_id)) + N'.' + QUOTENAME(name)
       + N' NOCHECK CONSTRAINT ALL;' + CHAR(10) FROM sys.tables;
EXEC sp_executesql @sql;

SET @sql = N'';
SELECT @sql = @sql + N'DELETE FROM ' + QUOTENAME(SCHEMA_NAME(schema_id)) + N'.' + QUOTENAME(name)
       + N';' + CHAR(10) FROM sys.tables;
EXEC sp_executesql @sql;

SET @sql = N'';
SELECT @sql = @sql + N'ALTER TABLE ' + QUOTENAME(SCHEMA_NAME(schema_id)) + N'.' + QUOTENAME(name)
       + N' WITH CHECK CHECK CONSTRAINT ALL;' + CHAR(10) FROM sys.tables;
EXEC sp_executesql @sql;
GO
PRINT N'-- [1] Đã xóa sạch dữ liệu cũ.';
GO

-- ============================================================
-- 1b) BỔ SUNG CÁC CỘT ddl-auto (nếu app chưa chạy lần nào)
-- ============================================================
IF COL_LENGTH('project_milestone','start_date') IS NULL ALTER TABLE [project_milestone] ADD [start_date] DATE NULL;
IF COL_LENGTH('project_milestone','end_date')   IS NULL ALTER TABLE [project_milestone] ADD [end_date]   DATE NULL;
IF COL_LENGTH('project_milestone','deleted')    IS NULL ALTER TABLE [project_milestone] ADD [deleted]    BIT NOT NULL CONSTRAINT DF_ms_deleted DEFAULT 0;
IF COL_LENGTH('project_scope','scope_name')     IS NULL ALTER TABLE [project_scope]     ADD [scope_name] NVARCHAR(200) NULL;
IF COL_LENGTH('project_scope','status')         IS NULL ALTER TABLE [project_scope]     ADD [status]     NVARCHAR(30) NULL;
IF COL_LENGTH('project_scope','in_scope')       IS NULL ALTER TABLE [project_scope]     ADD [in_scope]   BIT NOT NULL CONSTRAINT DF_sc_inscope DEFAULT 0;
IF COL_LENGTH('project_scope','notes')          IS NULL ALTER TABLE [project_scope]     ADD [notes]      NVARCHAR(500) NULL;
IF COL_LENGTH('project_scope','deleted')        IS NULL ALTER TABLE [project_scope]     ADD [deleted]    BIT NOT NULL CONSTRAINT DF_sc_deleted DEFAULT 0;
IF COL_LENGTH('leave_request','deleted')        IS NULL ALTER TABLE [leave_request]     ADD [deleted]    BIT NOT NULL CONSTRAINT DF_lr_deleted DEFAULT 0;
IF COL_LENGTH('department','is_deleted')        IS NULL ALTER TABLE [department]        ADD [is_deleted] BIT NOT NULL CONSTRAINT DF_dept_deleted DEFAULT 0;
IF COL_LENGTH('staff','department')             IS NULL ALTER TABLE [staff]             ADD [department] NVARCHAR(150) NULL;
-- Task: 4 cột do entity Task giữ (milestone / Azure / review_note)
IF COL_LENGTH('task','milestone_id')            IS NULL ALTER TABLE [task] ADD [milestone_id]       BIGINT NULL;
IF COL_LENGTH('task','azure_work_item_id')      IS NULL ALTER TABLE [task] ADD [azure_work_item_id] NVARCHAR(100) NULL;
IF COL_LENGTH('task','azure_sync_status')       IS NULL ALTER TABLE [task] ADD [azure_sync_status]  NVARCHAR(30) NULL;
IF COL_LENGTH('task','review_note')             IS NULL ALTER TABLE [task] ADD [review_note]        NVARCHAR(500) NULL;
-- skill_update_request: entity SkillUpdateRequest dùng BỘ CỘT KHÁC với DDL gốc
-- (justification/evidence/assessed_*/tl_comment/recommendation/hr_comment/decided_by_id/deleted).
-- ddl-auto đã thêm chúng, trong đó 'justification' và 'deleted' là NOT NULL KHÔNG có DEFAULT.
IF COL_LENGTH('skill_update_request','justification')     IS NULL ALTER TABLE [skill_update_request] ADD [justification]     NVARCHAR(500) NOT NULL CONSTRAINT DF_sur_justification DEFAULT N'';
IF COL_LENGTH('skill_update_request','evidence')          IS NULL ALTER TABLE [skill_update_request] ADD [evidence]          NVARCHAR(255) NULL;
IF COL_LENGTH('skill_update_request','assessed_level_id') IS NULL ALTER TABLE [skill_update_request] ADD [assessed_level_id] INT NULL;
IF COL_LENGTH('skill_update_request','tl_comment')        IS NULL ALTER TABLE [skill_update_request] ADD [tl_comment]        NVARCHAR(500) NULL;
IF COL_LENGTH('skill_update_request','recommendation')    IS NULL ALTER TABLE [skill_update_request] ADD [recommendation]    NVARCHAR(30) NULL;
IF COL_LENGTH('skill_update_request','assessed_by_tl_id') IS NULL ALTER TABLE [skill_update_request] ADD [assessed_by_tl_id] INT NULL;
IF COL_LENGTH('skill_update_request','assessed_at')       IS NULL ALTER TABLE [skill_update_request] ADD [assessed_at]       DATETIMEOFFSET NULL;
IF COL_LENGTH('skill_update_request','hr_comment')        IS NULL ALTER TABLE [skill_update_request] ADD [hr_comment]        NVARCHAR(300) NULL;
IF COL_LENGTH('skill_update_request','decided_by_id')     IS NULL ALTER TABLE [skill_update_request] ADD [decided_by_id]     INT NULL;
IF COL_LENGTH('skill_update_request','decided_at')        IS NULL ALTER TABLE [skill_update_request] ADD [decided_at]        DATETIMEOFFSET NULL;
IF COL_LENGTH('skill_update_request','deleted')           IS NULL ALTER TABLE [skill_update_request] ADD [deleted]           BIT NOT NULL CONSTRAINT DF_sur_deleted DEFAULT 0;
IF COLUMNPROPERTY(OBJECT_ID('leave_request'),'leave_type','AllowsNull') = 0 ALTER TABLE [leave_request] ALTER COLUMN [leave_type] NVARCHAR(30) NULL;
GO

-- Bảng nối ManyToMany của StaffMember.skills (ddl-auto tạo)
IF OBJECT_ID('staff_member_skillset','U') IS NULL
BEGIN
    CREATE TABLE [staff_member_skillset] (
        staff_id INT NOT NULL,
        skill_id INT NOT NULL,
        CONSTRAINT pk_staff_member_skillset PRIMARY KEY (staff_id, skill_id),
        CONSTRAINT fk_sms_staff FOREIGN KEY (staff_id) REFERENCES [staff](staff_id),
        CONSTRAINT fk_sms_skill FOREIGN KEY (skill_id) REFERENCES [skill_set](skill_id)
    );
END
GO

-- Nếu project_milestone còn due_date NOT NULL (schema gốc) -> nới thành NULL
IF COL_LENGTH('project_milestone','due_date') IS NOT NULL
   AND COLUMNPROPERTY(OBJECT_ID('project_milestone'),'due_date','AllowsNull') = 0
BEGIN
    DECLARE @idx SYSNAME, @dropSql NVARCHAR(400);
    SELECT TOP 1 @idx = i.name FROM sys.indexes i
        JOIN sys.index_columns ic ON i.object_id = ic.object_id AND i.index_id = ic.index_id
        JOIN sys.columns c ON ic.object_id = c.object_id AND ic.column_id = c.column_id
        WHERE i.object_id = OBJECT_ID('project_milestone') AND c.name = 'due_date';
    IF @idx IS NOT NULL
    BEGIN
        SET @dropSql = N'DROP INDEX ' + QUOTENAME(@idx) + N' ON [project_milestone];';
        EXEC sp_executesql @dropSql;
    END
    ALTER TABLE [project_milestone] ALTER COLUMN [due_date] DATE NULL;
END
GO
PRINT N'-- [1b] Cột phụ đã sẵn sàng.';
GO

-- ============================================================
-- 2) DANH MỤC (dictionary)
-- ============================================================
SET IDENTITY_INSERT [role] ON;
INSERT INTO [role] (role_id, code, name, description, is_active) VALUES
(1,N'ADMIN',N'Quản trị hệ thống',NULL,1),
(2,N'DIRECTOR',N'Giám đốc',NULL,1),
(3,N'HR',N'Nhân sự',NULL,1),
(4,N'RESOURCE_MANAGER',N'Quản lý nguồn lực',NULL,1),
(5,N'PROJECT_MANAGER',N'Quản lý dự án',NULL,1),
(6,N'TEAM_LEAD',N'Trưởng nhóm',NULL,1),
(7,N'STAFF',N'Nhân viên',NULL,1);
SET IDENTITY_INSERT [role] OFF;
GO

-- 4 phòng ban = 4 "team". leader_staff_id gán sau khi có staff.
--   1 DEV   -> Team Lead 1  (Staff 1,2,3)
--   2 QA    -> Team Lead 2  (Staff 4,5,6)
--   3 PMO   -> Director 1   (Admin/Director/HR/RM/PM1/PM2)
--   4 DEV2  -> Team Lead 3  (Staff 7,8,9)
SET IDENTITY_INSERT [department] ON;
INSERT INTO [department] (department_id, code, name, leader_staff_id, description, is_active) VALUES
(1,N'DEV',  N'Phòng Phát triển',   NULL, N'Team của Team Lead 1', 1),
(2,N'QA',   N'Phòng Kiểm thử',     NULL, N'Team của Team Lead 2', 1),
(3,N'PMO',  N'Văn phòng Dự án',    NULL, N'Ban điều hành / PM',   1),
(4,N'DEV2', N'Phòng Phát triển 2', NULL, N'Team của Team Lead 3', 1);
SET IDENTITY_INSERT [department] OFF;
GO

SET IDENTITY_INSERT [job_level] ON;
INSERT INTO [job_level] (job_level_id, code, name, description, sort_order, is_active) VALUES
(1,N'JUNIOR',N'Junior',NULL,1,1),
(2,N'MIDDLE',N'Middle',NULL,2,1),
(3,N'SENIOR',N'Senior',NULL,3,1),
(4,N'LEAD',  N'Lead',  NULL,4,1);
SET IDENTITY_INSERT [job_level] OFF;
GO

SET IDENTITY_INSERT [job_position] ON;
INSERT INTO [job_position] (job_position_id, code, name, description, is_active) VALUES
(1,N'DEV',N'Lập trình viên',NULL,1),
(2,N'QA', N'Kiểm thử viên',NULL,1),
(3,N'BA', N'Phân tích nghiệp vụ',NULL,1),
(4,N'PM', N'Quản lý dự án',NULL,1),
(5,N'TL', N'Trưởng nhóm',NULL,1);
SET IDENTITY_INSERT [job_position] OFF;
GO

SET IDENTITY_INSERT [skill_set] ON;
INSERT INTO [skill_set] (skill_id, code, name, category, description, is_active) VALUES
(1,N'JAVA',  N'Java',          N'Backend', NULL,1),
(2,N'SPRING',N'Spring Boot',   N'Backend', NULL,1),
(3,N'REACT', N'React',         N'Frontend',NULL,1),
(4,N'SQL',   N'SQL Server',    N'Database',NULL,1),
(5,N'TEST',  N'Manual Testing',N'QA',      NULL,1);
SET IDENTITY_INSERT [skill_set] OFF;
GO

SET IDENTITY_INSERT [project_type] ON;
INSERT INTO [project_type] (project_type_id, code, name, description, is_active) VALUES
(1,N'WEB',N'Web Application',NULL,1),
(2,N'MOBILE',N'Mobile Application',NULL,1),
(3,N'INTERNAL',N'Internal Tool',NULL,1);
SET IDENTITY_INSERT [project_type] OFF;
GO

SET IDENTITY_INSERT [report_type] ON;
INSERT INTO [report_type] (report_type_id, code, name, description, is_active) VALUES
(1,N'WEEKLY',N'Báo cáo tuần',NULL,1),
(2,N'MONTHLY',N'Báo cáo tháng',NULL,1),
(3,N'PROJECT',N'Báo cáo dự án',NULL,1);
SET IDENTITY_INSERT [report_type] OFF;
GO

SET IDENTITY_INSERT [resolve_way] ON;
INSERT INTO [resolve_way] (resolve_way_id, code, name, description, is_active) VALUES
(1,N'REALLOCATE',N'Điều chuyển nhân sự',NULL,1),
(2,N'HIRE',N'Tuyển thêm',NULL,1),
(3,N'RESCHEDULE',N'Dời lịch',NULL,1);
SET IDENTITY_INSERT [resolve_way] OFF;
GO
PRINT N'-- [2] Danh mục xong.';
GO

-- ============================================================
-- 3) NHÂN SỰ (staff) — 18 người
--    1 Admin, 1 Director, 1 HR, 1 RM, 2 PM, 3 TL, 9 Staff
-- ============================================================
SET IDENTITY_INSERT [staff] ON;
INSERT INTO [staff]
  (staff_id, employee_code, full_name, email, phone, department_id, job_level_id, job_position_id,
   contract_type, active_from, status, is_deleted) VALUES
-- Ban điều hành / PMO (department 3)
( 1,N'EMP001',N'Admin 1',      N'admin@prms.com',   N'0900000001',3,4,4,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
( 2,N'EMP002',N'Director 1',   N'director@prms.com',N'0900000002',3,4,4,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
( 3,N'EMP003',N'HR 1',         N'hr@prms.com',      N'0900000003',3,3,3,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
( 4,N'EMP004',N'RM 1',         N'rm@prms.com',      N'0900000004',3,4,4,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
( 5,N'EMP005',N'PM 1',         N'pm1@prms.com',     N'0900000005',3,4,4,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
( 6,N'EMP006',N'PM 2',         N'pm2@prms.com',     N'0900000006',3,4,4,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
-- Team Lead
( 7,N'EMP007',N'Team Lead 1',  N'tl1@prms.com',     N'0900000007',1,4,5,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
( 8,N'EMP008',N'Team Lead 2',  N'tl2@prms.com',     N'0900000008',2,4,5,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
( 9,N'EMP009',N'Team Lead 3',  N'tl3@prms.com',     N'0900000009',4,4,5,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
-- Staff team DEV (Team Lead 1)
(10,N'EMP010',N'Staff 1',      N'staff1@prms.com',  N'0900000010',1,2,1,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
(11,N'EMP011',N'Staff 2',      N'staff2@prms.com',  N'0900000011',1,1,1,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
(12,N'EMP012',N'Staff 3',      N'staff3@prms.com',  N'0900000012',1,3,1,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
-- Staff team QA (Team Lead 2)
(13,N'EMP013',N'Staff 4',      N'staff4@prms.com',  N'0900000013',2,2,2,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
(14,N'EMP014',N'Staff 5',      N'staff5@prms.com',  N'0900000014',2,1,2,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
(15,N'EMP015',N'Staff 6',      N'staff6@prms.com',  N'0900000015',2,3,2,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
-- Staff team DEV2 (Team Lead 3)
(16,N'EMP016',N'Staff 7',      N'staff7@prms.com',  N'0900000016',4,2,1,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
(17,N'EMP017',N'Staff 8',      N'staff8@prms.com',  N'0900000017',4,1,3,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
(18,N'EMP018',N'Staff 9',      N'staff9@prms.com',  N'0900000018',4,3,1,N'FULL_TIME','2024-01-01',N'ACTIVE',0);
SET IDENTITY_INSERT [staff] OFF;
GO

-- Gán trưởng phòng (bây giờ staff đã tồn tại)
UPDATE [department] SET leader_staff_id = 7 WHERE department_id = 1;  -- DEV  -> Team Lead 1
UPDATE [department] SET leader_staff_id = 8 WHERE department_id = 2;  -- QA   -> Team Lead 2
UPDATE [department] SET leader_staff_id = 2 WHERE department_id = 3;  -- PMO  -> Director 1
UPDATE [department] SET leader_staff_id = 9 WHERE department_id = 4;  -- DEV2 -> Team Lead 3
GO

-- Kỹ năng nhân sự (staff_skill: có level; staff_member_skillset: bảng nối của entity)
INSERT INTO [staff_skill] (staff_id, skill_id, level_id, is_active) VALUES
( 7,1,4,1),( 7,2,4,1),
( 8,5,4,1),( 8,4,3,1),
( 9,1,4,1),( 9,3,3,1),
(10,1,2,1),(10,2,2,1),
(11,3,1,1),
(12,1,3,1),(12,4,3,1),
(13,5,2,1),
(14,5,1,1),
(15,5,3,1),(15,4,2,1),
(16,1,2,1),(16,3,2,1),
(17,3,1,1),
(18,1,3,1),(18,2,3,1);
GO

INSERT INTO [staff_member_skillset] (staff_id, skill_id) VALUES
( 7,1),( 7,2),( 8,5),( 9,1),
(10,1),(10,2),(11,3),(12,1),(12,4),
(13,5),(14,5),(15,5),
(16,1),(16,3),(17,3),(18,1),(18,2);
GO
PRINT N'-- [3] 18 nhân sự xong.';
GO

-- ============================================================
-- 4) TÀI KHOẢN (account) — 18 tài khoản
--    Mật khẩu CHUNG: 123456  (bcrypt). Đăng nhập bằng USERNAME.
-- ============================================================
SET IDENTITY_INSERT [account] ON;
INSERT INTO [account] (account_id, staff_id, role_id, username, email, password_hash, auth_method, status, failed_login_count, is_deleted) VALUES
( 1, 1,1,N'admin',   N'admin@prms.com',   N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
( 2, 2,2,N'director',N'director@prms.com',N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
( 3, 3,3,N'hr',      N'hr@prms.com',      N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
( 4, 4,4,N'rm',      N'rm@prms.com',      N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
( 5, 5,5,N'pm1',     N'pm1@prms.com',     N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
( 6, 6,5,N'pm2',     N'pm2@prms.com',     N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
( 7, 7,6,N'tl1',     N'tl1@prms.com',     N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
( 8, 8,6,N'tl2',     N'tl2@prms.com',     N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
( 9, 9,6,N'tl3',     N'tl3@prms.com',     N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
(10,10,7,N'staff1',  N'staff1@prms.com',  N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
(11,11,7,N'staff2',  N'staff2@prms.com',  N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
(12,12,7,N'staff3',  N'staff3@prms.com',  N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
(13,13,7,N'staff4',  N'staff4@prms.com',  N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
(14,14,7,N'staff5',  N'staff5@prms.com',  N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
(15,15,7,N'staff6',  N'staff6@prms.com',  N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
(16,16,7,N'staff7',  N'staff7@prms.com',  N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
(17,17,7,N'staff8',  N'staff8@prms.com',  N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
(18,18,7,N'staff9',  N'staff9@prms.com',  N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0);
SET IDENTITY_INSERT [account] OFF;
GO
PRINT N'-- [4] 18 tài khoản xong.';
GO

-- ============================================================
-- 5) DỰ ÁN
--    PRJ-001 (PM 1) — dữ liệu dày, dùng để test toàn bộ luồng task
--    PRJ-002 (PM 2) — để test phân quyền "PM chỉ thấy dự án của mình"
--    PRJ-003 (PM 1) — trạng thái CREATED, để test BF-01 (khởi tạo dự án)
-- ============================================================
SET IDENTITY_INSERT [project] ON;
INSERT INTO [project] (project_id, project_code, project_name, project_type_id, owner_pm_id, description, start_date, end_date, status, azure_project_key, is_deleted) VALUES
(1,N'PRJ-001',N'Hệ thống PRMS',        1,5,N'Dự án quản lý nguồn lực nội bộ','2026-01-01','2026-12-31',N'ACTIVE', NULL,0),
(2,N'PRJ-002',N'App Bán Hàng Mobile',  2,6,N'Ứng dụng bán hàng đa nền tảng', '2026-03-01','2026-11-30',N'ACTIVE', NULL,0),
(3,N'PRJ-003',N'Cổng Báo Cáo Nội Bộ',  3,5,N'Dự án mới, chưa cấu hình',      '2026-08-01','2027-02-28',N'CREATED',NULL,0);
SET IDENTITY_INSERT [project] OFF;
GO

-- Milestone (From-To)
SET IDENTITY_INSERT [project_milestone] ON;
INSERT INTO [project_milestone] (milestone_id, project_id, milestone_name, description, start_date, end_date, status, deleted) VALUES
(1,1,N'GĐ1 - Phân tích',   N'Thu thập & phân tích yêu cầu','2026-01-01','2026-03-31',N'COMPLETED',  0),
(2,1,N'GĐ2 - Phát triển',  N'Lập trình & kiểm thử',        '2026-04-01','2026-09-30',N'IN_PROGRESS',0),
(3,1,N'GĐ3 - Nghiệm thu',  N'UAT & bàn giao',              '2026-10-01','2026-12-31',N'PENDING',    0),
(4,2,N'GĐ1 - Thiết kế UI', N'Wireframe & UI kit',          '2026-03-01','2026-05-31',N'IN_PROGRESS',0),
(5,2,N'GĐ2 - Phát triển',  N'Build app iOS/Android',       '2026-06-01','2026-11-30',N'PENDING',    0);
SET IDENTITY_INSERT [project_milestone] OFF;
GO

-- Scope (in_scope = 1 -> IN_SCOPE, 0 -> OUT_OF_SCOPE)
SET IDENTITY_INSERT [project_scope] ON;
INSERT INTO [project_scope] (scope_id, project_id, scope_name, description, status, in_scope, notes, deleted) VALUES
(1,1,N'Quản lý nhân sự',  N'CRUD nhân sự, phân quyền, import Excel', N'IN_SCOPE',    1,NULL,0),
(2,1,N'Phân bổ nguồn lực',N'Allocation request, duyệt, phát hiện conflict',N'IN_SCOPE',1,NULL,0),
(3,1,N'App di động',      N'Ngoài phạm vi giai đoạn này',            N'OUT_OF_SCOPE',0,N'Cân nhắc cho phase 2',0),
(4,2,N'Giỏ hàng & thanh toán',N'Cart, checkout, payment gateway',    N'IN_SCOPE',    1,NULL,0),
(5,2,N'Tích hợp ERP',     N'Chưa chốt với khách hàng',               N'CHANGED',     0,N'Đang đàm phán',0);
SET IDENTITY_INSERT [project_scope] OFF;
GO
PRINT N'-- [5] Dự án / milestone / scope xong.';
GO

-- ============================================================
-- 6) YÊU CẦU PHÂN BỔ (allocation_request)
--    BR: 1 request = 1 người (quantity = 1) -> tách N request cho N người.
--    ALLOCATED = TL đã chọn nhân sự & PM đã duyệt -> sinh allocation.
--    PENDING   = PM vừa gửi, đang chờ TL chọn người (dùng để test BF-04).
-- ============================================================
SET IDENTITY_INSERT [allocation_request] ON;
INSERT INTO [allocation_request]
 (allocation_request_id, project_id, task_id, requested_by_pm_id, requested_staff_id, reviewed_by_tl_id,
  job_position_id, job_level_id, quantity, effort_percent, start_date, end_date, status, request_note, review_note, conflict_id, is_deleted) VALUES
-- PRJ-001 (PM 1) — 3 request đã hoàn tất -> Staff 1,2,3 vào dự án
(1,1,NULL,5,10,7,1,2,1,50.00,'2026-04-01','2026-09-30',N'ALLOCATED',N'Cần 1 Dev Middle cho GĐ2',N'Đề xuất Staff 1',NULL,0),
(2,1,NULL,5,11,7,1,1,1,50.00,'2026-04-01','2026-09-30',N'ALLOCATED',N'Cần 1 Dev Junior hỗ trợ FE',N'Đề xuất Staff 2',NULL,0),
(3,1,NULL,5,12,7,1,3,1,40.00,'2026-04-01','2026-12-31',N'ALLOCATED',N'Cần 1 Dev Senior review code',N'Đề xuất Staff 3',NULL,0),
-- PRJ-001 — 1 request đang CHỜ TL 2 chọn người (test luồng duyệt của TL)
(4,1,NULL,5,NULL,NULL,2,2,1,30.00,'2026-05-01','2026-09-30',N'PENDING',N'Cần 1 QA Middle cho GĐ2',NULL,NULL,0),
-- PRJ-002 (PM 2) — 2 request đã hoàn tất -> Staff 4,5 vào dự án
(5,2,NULL,6,13,8,2,2,1,60.00,'2026-03-01','2026-11-30',N'ALLOCATED',N'QA chính cho app',N'Đề xuất Staff 4',NULL,0),
(6,2,NULL,6,14,8,2,1,1,50.00,'2026-03-01','2026-11-30',N'ALLOCATED',N'QA phụ',N'Đề xuất Staff 5',NULL,0),
-- PRJ-002 — 1 request đang CHỜ TL 3 chọn người
(7,2,NULL,6,NULL,NULL,1,2,1,50.00,'2026-06-01','2026-11-30',N'PENDING',N'Cần 1 Dev Middle build app',NULL,NULL,0),
-- PRJ-001 — 1 request bị TL trả lại (test luồng REVIEWED / CONFLICTED)
(8,1,NULL,5,NULL,7,1,4,1,80.00,'2026-05-01','2026-08-31',N'CONFLICTED',N'Cần 1 Dev Lead',N'Nhân sự Lead đang full 100% ở dự án khác',NULL,0);
SET IDENTITY_INSERT [allocation_request] OFF;
GO

-- Kỹ năng yêu cầu của request (nếu bảng tồn tại)
IF OBJECT_ID('allocation_request_skill','U') IS NOT NULL
BEGIN
    INSERT INTO [allocation_request_skill] (allocation_request_id, skill_id, required_level_id, is_required) VALUES
    (1,1,2,1),(1,2,2,1),
    (2,3,1,1),
    (3,1,3,1),
    (4,5,2,1),
    (5,5,2,1),
    (6,5,1,1),
    (7,1,2,1);
END
GO

-- ============================================================
-- 7) PHÂN BỔ (allocation)
--    ⚠ QUAN TRỌNG:
--    - allocation_request_id PHẢI khác NULL thì nhân sự mới hiện trong
--      dropdown "Gán nhân sự" của PM (AssignmentRepository.findTaskAssignableByProject).
--    - status dùng ĐÚNG dạng 'Confirmed' / 'Active' (chữ hoa đầu):
--      findActiveByStaff / sumAllocationByStaff so sánh IN ('Confirmed','Active')
--      KHÔNG bọc UPPER, còn findTaskAssignableByProject thì bọc UPPER.
--      Dạng này thỏa cả hai. (Collation Vietnamese_CI_AS nên CHECK vẫn pass.)
-- ============================================================
SET IDENTITY_INSERT [allocation] ON;
INSERT INTO [allocation]
 (allocation_id, allocation_request_id, staff_id, project_id, task_id, effort_percent, start_date, end_date, status, azure_sync_status, is_deleted) VALUES
(1,1,10,1,NULL,50.00,'2026-04-01','2026-09-30',N'Active',   N'NOT_REQUIRED',0),
(2,2,11,1,NULL,50.00,'2026-04-01','2026-09-30',N'Active',   N'NOT_REQUIRED',0),
(3,3,12,1,NULL,40.00,'2026-04-01','2026-12-31',N'Confirmed',N'NOT_REQUIRED',0),
(4,5,13,2,NULL,60.00,'2026-03-01','2026-11-30',N'Active',   N'NOT_REQUIRED',0),
(5,6,14,2,NULL,50.00,'2026-03-01','2026-11-30',N'Confirmed',N'NOT_REQUIRED',0);
SET IDENTITY_INSERT [allocation] OFF;
GO
PRINT N'-- [6-7] Allocation request / allocation xong.';
GO

-- ============================================================
-- 8) TASK — phủ đủ 5 trạng thái của luồng PM <-> Staff
--    PENDING (chờ nhận) -> RECEIVED (đã nhận) -> SUBMITTED (đã nộp)
--      -> FULFILLED (PM duyệt) | REQUESTING (PM trả lại + review_note)
-- ============================================================
SET IDENTITY_INSERT [task] ON;
INSERT INTO [task]
 (task_id, project_id, milestone_id, assigned_staff_id, title, description, priority, start_date, due_date,
  status, review_note, created_by_pm_id, azure_sync_status, is_deleted) VALUES
-- PRJ-001 (PM 1 duyệt)
(1,1,2,10,N'Thiết kế màn hình đăng nhập',N'FE + validate + nhớ đăng nhập',      N'HIGH',    '2026-04-01','2026-04-15',N'PENDING',   NULL,5,N'NOT_SYNCED',0),
(2,1,2,10,N'API quản lý nhân sự',        N'CRUD staff + phân trang',            N'MEDIUM',  '2026-04-01','2026-04-30',N'RECEIVED',  NULL,5,N'NOT_SYNCED',0),
(3,1,2,11,N'Màn hình danh sách dự án',   N'Table + filter + export',            N'MEDIUM',  '2026-04-05','2026-04-25',N'SUBMITTED', NULL,5,N'NOT_SYNCED',0),
(4,1,2,11,N'Form tạo allocation request',N'Validate effort <= 100%',            N'HIGH',    '2026-04-10','2026-05-10',N'REQUESTING',N'Chưa validate trường hợp effort vượt 100%, bổ sung rồi nộp lại.',5,N'NOT_SYNCED',0),
(5,1,1,12,N'Chuẩn hóa tài liệu phân tích',N'SRS + use case',                    N'LOW',     '2026-01-10','2026-03-20',N'FULFILLED', NULL,5,N'NOT_SYNCED',0),
(6,1,2,12,N'Review kiến trúc backend',   N'Đánh giá layer & bảo mật',           N'CRITICAL','2026-05-01','2026-06-30',N'RECEIVED',  NULL,5,N'NOT_SYNCED',0),
(7,1,3,NULL,N'Viết tài liệu hướng dẫn sử dụng',N'User guide cho 7 role',        N'LOW',     '2026-10-01','2026-11-30',N'PENDING',   NULL,5,N'NOT_SYNCED',0),
-- PRJ-002 (PM 2 duyệt)
(8,2,4,13,N'Test case màn hình giỏ hàng',N'Viết & chạy test case',              N'HIGH',    '2026-03-10','2026-04-10',N'SUBMITTED', NULL,6,N'NOT_SYNCED',0),
(9,2,4,14,N'Test hồi quy đăng nhập',     N'Regression suite',                   N'MEDIUM',  '2026-03-15','2026-04-15',N'PENDING',   NULL,6,N'NOT_SYNCED',0),
(10,2,5,NULL,N'Tích hợp cổng thanh toán',N'Chưa gán nhân sự',                   N'HIGH',    '2026-06-01','2026-08-31',N'PENDING',   NULL,6,N'NOT_SYNCED',0);
SET IDENTITY_INSERT [task] OFF;
GO
PRINT N'-- [8] 10 task xong.';
GO

-- ============================================================
-- 9) NGHỈ PHÉP (leave_request)
-- ============================================================
SET IDENTITY_INSERT [leave_request] ON;
INSERT INTO [leave_request] (leave_request_id, staff_id, reviewer_id, leave_type, start_date, end_date, reason, status, reviewed_at, reject_reason, deleted) VALUES
(1,10,NULL,N'OTHER', '2026-08-10','2026-08-12',N'Về quê có việc gia đình',      N'PENDING', NULL,NULL,0),
(2,13,8,   N'ANNUAL','2026-07-01','2026-07-03',N'Nghỉ phép năm',                N'ACCEPTED',SYSDATETIME(),NULL,0),
(3,16,9,   N'SICK',  '2026-06-20','2026-06-21',N'Ốm',                           N'REJECTED',SYSDATETIME(),N'Trùng deadline sprint, đề nghị dời lịch',0),
(4,11,NULL,N'UNPAID','2026-09-01','2026-09-05',N'Việc cá nhân',                 N'PENDING', NULL,NULL,0);
SET IDENTITY_INSERT [leave_request] OFF;
GO

-- ============================================================
-- 10) YÊU CẦU CẬP NHẬT KỸ NĂNG (skill_update_request)
--     PENDING -> TESTING -> PASSED / NOT_PASSED
-- ============================================================
-- LƯU Ý: bảng này là HỢP của 2 bộ cột (DDL gốc + cột do entity SkillUpdateRequest sinh ra
-- qua ddl-auto). Vì vậy INSERT dưới đây điền TƯỜNG MINH cả 2 bộ, đặc biệt là các cột
-- NOT NULL không có DEFAULT: target_level_id (DDL), justification & deleted (entity).
SET IDENTITY_INSERT [skill_update_request] ON;
INSERT INTO [skill_update_request]
 (skill_update_request_id, staff_id, skill_id,
  -- bộ cột DDL gốc
  current_level_id, target_level_id, evidence_note,
  tested_by_tl_id, test_schedule_at, test_result_note, decided_by_pm_id, decision_note,
  -- bộ cột do entity sinh ra
  justification, evidence, assessed_level_id, tl_comment, recommendation,
  assessed_by_tl_id, assessed_at, hr_comment, decided_by_id, decided_at, [deleted],
  status, created_at, updated_at) VALUES
(1,10,1,
 2,3,N'Đã hoàn thành 3 module backend chính',
 NULL,NULL,NULL,NULL,NULL,
 N'Đã hoàn thành 3 module backend chính, mong được nâng lên SENIOR',NULL,NULL,NULL,NULL,
 NULL,NULL,NULL,NULL,NULL,0,
 N'PENDING', SYSDATETIME(), SYSDATETIME()),
(2,11,3,
 1,2,N'Tự học React nâng cao, làm 2 màn hình phức tạp',
 7,'2026-08-05 09:00:00',NULL,NULL,NULL,
 N'Tự học React nâng cao, đã làm 2 màn hình phức tạp của PRJ-001',NULL,NULL,NULL,NULL,
 NULL,NULL,NULL,NULL,NULL,0,
 N'TESTING', SYSDATETIME(), SYSDATETIME()),
(3,13,5,
 2,3,N'Chủ trì test suite cho 2 release',
 8,'2026-06-10 14:00:00',N'Đạt yêu cầu',NULL,NULL,
 N'Chủ trì test suite cho 2 release của PRJ-002',NULL,3,N'Kết quả kiểm tra đạt yêu cầu',N'UPGRADE',
 8,'2026-06-10 16:00:00 +07:00',NULL,NULL,NULL,0,
 N'PASSED', SYSDATETIME(), SYSDATETIME());
SET IDENTITY_INSERT [skill_update_request] OFF;
GO

-- ============================================================
-- 11) CONFLICT (RM phân tích, Director quyết định)
-- ============================================================
SET IDENTITY_INSERT [conflict] ON;
INSERT INTO [conflict]
 (conflict_id, affected_staff_id, detected_by_id, resolve_way_id, director_id, conflict_type, status,
  description, rm_analysis, meeting_note, director_decision, detected_at, decided_at) VALUES
(1,12,4,NULL,NULL,N'OVER_ALLOCATION',N'DETECTED',
 N'Staff 3 được đề xuất thêm 80% trong khi đang chiếm 40% -> tổng 120%',NULL,NULL,NULL,SYSDATETIME(),NULL),
(2,10,4,1,NULL,N'SCHEDULE_OVERLAP',N'ANALYSING',
 N'Staff 1 trùng lịch giữa PRJ-001 và đề xuất mới',N'Đề xuất điều chuyển sang Staff 2',NULL,NULL,SYSDATETIME(),NULL);
SET IDENTITY_INSERT [conflict] OFF;
GO

-- ============================================================
-- 12) YÊU CẦU TUYỂN DỤNG (hiring_request) — RM gửi, Director duyệt
-- ============================================================
SET IDENTITY_INSERT [hiring_request] ON;
INSERT INTO [hiring_request]
 (hiring_request_id, requested_by_rm_id, approved_by_director_id, job_position_id, job_level_id,
  quantity, reason, status, decision_reason, decided_at) VALUES
(1,4,NULL,1,4,1,N'Thiếu Dev Lead cho PRJ-001 (request #8 bị conflict)',N'PENDING',NULL,NULL),
(2,4,2,   2,2,2,N'Mở rộng đội QA cho PRJ-002',                          N'APPROVED',N'Đồng ý, tuyển trong Q3',SYSDATETIME());
SET IDENTITY_INSERT [hiring_request] OFF;
GO

IF OBJECT_ID('hiring_request_skill','U') IS NOT NULL
BEGIN
    INSERT INTO [hiring_request_skill] (hiring_request_id, skill_id, required_level_id, is_required) VALUES
    (1,1,4,1),(1,2,4,1),(2,5,2,1);
END
GO
PRINT N'-- [9-12] Nghỉ phép / skill / conflict / tuyển dụng xong.';
GO

-- ============================================================
-- 13) ĐỒNG BỘ LẠI IDENTITY (để app tạo bản ghi mới không trùng id)
-- ============================================================
DBCC CHECKIDENT('[role]',                  RESEED, 7);
DBCC CHECKIDENT('[department]',            RESEED, 4);
DBCC CHECKIDENT('[job_level]',             RESEED, 4);
DBCC CHECKIDENT('[job_position]',          RESEED, 5);
DBCC CHECKIDENT('[skill_set]',             RESEED, 5);
DBCC CHECKIDENT('[project_type]',          RESEED, 3);
DBCC CHECKIDENT('[report_type]',           RESEED, 3);
DBCC CHECKIDENT('[resolve_way]',           RESEED, 3);
DBCC CHECKIDENT('[staff]',                 RESEED, 18);
DBCC CHECKIDENT('[account]',               RESEED, 18);
DBCC CHECKIDENT('[project]',               RESEED, 3);
DBCC CHECKIDENT('[project_milestone]',     RESEED, 5);
DBCC CHECKIDENT('[project_scope]',         RESEED, 5);
DBCC CHECKIDENT('[allocation_request]',    RESEED, 8);
DBCC CHECKIDENT('[allocation]',            RESEED, 5);
DBCC CHECKIDENT('[task]',                  RESEED, 10);
DBCC CHECKIDENT('[leave_request]',         RESEED, 4);
DBCC CHECKIDENT('[skill_update_request]',  RESEED, 3);
DBCC CHECKIDENT('[conflict]',              RESEED, 2);
DBCC CHECKIDENT('[hiring_request]',        RESEED, 2);
GO

-- ============================================================
-- 14) KIỂM TRA NHANH SAU KHI SEED
-- ============================================================
PRINT N'==================== TÓM TẮT ====================';
SELECT N'account' AS bang, COUNT(*) AS so_dong FROM [account]
UNION ALL SELECT N'staff',              COUNT(*) FROM [staff]
UNION ALL SELECT N'department',         COUNT(*) FROM [department]
UNION ALL SELECT N'project',            COUNT(*) FROM [project]
UNION ALL SELECT N'project_milestone',  COUNT(*) FROM [project_milestone]
UNION ALL SELECT N'project_scope',      COUNT(*) FROM [project_scope]
UNION ALL SELECT N'allocation_request', COUNT(*) FROM [allocation_request]
UNION ALL SELECT N'allocation',         COUNT(*) FROM [allocation]
UNION ALL SELECT N'task',               COUNT(*) FROM [task]
UNION ALL SELECT N'leave_request',      COUNT(*) FROM [leave_request]
UNION ALL SELECT N'conflict',           COUNT(*) FROM [conflict]
UNION ALL SELECT N'hiring_request',     COUNT(*) FROM [hiring_request];
GO

-- Kiểm tra: mỗi TL phải thấy đúng 3 STAFF trong danh sách đề cử
SELECT d.name AS team, ld.full_name AS team_lead, COUNT(s.staff_id) AS so_staff_role_STAFF
FROM [department] d
JOIN [staff] ld ON ld.staff_id = d.leader_staff_id
LEFT JOIN [staff] s ON s.department_id = d.department_id AND s.is_deleted = 0
LEFT JOIN [account] a ON a.staff_id = s.staff_id AND a.is_deleted = 0 AND a.role_id = 7
WHERE a.account_id IS NOT NULL
GROUP BY d.name, ld.full_name;
GO

-- Kiểm tra: nhân sự khả dụng cho dropdown "Gán nhân sự" của PM theo dự án
SELECT p.project_code, s.full_name, al.status, al.effort_percent
FROM [allocation] al
JOIN [project] p ON p.project_id = al.project_id
JOIN [staff]  s  ON s.staff_id  = al.staff_id
WHERE al.is_deleted = 0 AND al.allocation_request_id IS NOT NULL
  AND UPPER(al.status) IN (N'CONFIRMED',N'ACTIVE')
ORDER BY p.project_code, s.full_name;
GO

PRINT N'================================================';
PRINT N'✅ SEED XONG — 18 tài khoản, mật khẩu chung: 123456';
PRINT N'   admin | director | hr | rm | pm1 | pm2 | tl1 | tl2 | tl3 | staff1..staff9';
GO
