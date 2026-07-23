-- ============================================================
-- PRMS_Seed_Data.sql  — DỮ LIỆU MẪU (kèm XÓA SẠCH data cũ)
-- Chạy SAU khi đã có schema (PRMS_Database.sql + PRMS_Additional_Tables.sql)
-- và sau khi app đã khởi động 1 lần (để ddl-auto thêm các cột phụ).
-- Mật khẩu MỌI tài khoản: 123456   (đăng nhập bằng USERNAME)
-- ============================================================
SET QUOTED_IDENTIFIER ON;
SET ANSI_NULLS ON;
GO
USE [PRMS_DB];
GO
SET NOCOUNT ON;
SET QUOTED_IDENTIFIER ON;   -- BẮT BUỘC: bảng có filtered index -> DELETE cần ON
SET ANSI_NULLS ON;
GO

-- ============================================================
-- 1) XÓA SẠCH DỮ LIỆU CŨ  (chạy động trong batch chính -> QUOTED_IDENTIFIER ON,
--    KHÔNG dùng sp_MSforeachtable vì proc đó ép OFF gây lỗi 1934).
-- ============================================================
DECLARE @sql NVARCHAR(MAX);
-- tắt mọi khóa ngoại
SET @sql = N'';
SELECT @sql = @sql + N'ALTER TABLE ' + QUOTENAME(SCHEMA_NAME(schema_id)) + N'.' + QUOTENAME(name)
       + N' NOCHECK CONSTRAINT ALL;' + CHAR(10) FROM sys.tables;
EXEC sp_executesql @sql;
-- xóa dữ liệu mọi bảng
SET @sql = N'';
SELECT @sql = @sql + N'DELETE FROM ' + QUOTENAME(SCHEMA_NAME(schema_id)) + N'.' + QUOTENAME(name)
       + N';' + CHAR(10) FROM sys.tables;
EXEC sp_executesql @sql;
-- bật lại khóa ngoại
SET @sql = N'';
SELECT @sql = @sql + N'ALTER TABLE ' + QUOTENAME(SCHEMA_NAME(schema_id)) + N'.' + QUOTENAME(name)
       + N' WITH CHECK CHECK CONSTRAINT ALL;' + CHAR(10) FROM sys.tables;
EXEC sp_executesql @sql;
GO

-- ============================================================
-- 1b) TỰ BỔ SUNG CÁC CỘT CÒN THIẾU (nếu DB dùng schema cũ / app chưa chạy)
--     -> seed chạy độc lập, và giúp app khớp entity (milestone From-To).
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
IF COLUMNPROPERTY(OBJECT_ID('leave_request'),'leave_type','AllowsNull') = 0 ALTER TABLE [leave_request] ALTER COLUMN [leave_type] NVARCHAR(30) NULL;
GO
-- Nếu project_milestone còn due_date NOT NULL (schema gốc) -> nới thành NULL
-- (bỏ index trên due_date trước nếu có) để không chặn insert & app tạo milestone.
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

SET IDENTITY_INSERT [department] ON;
INSERT INTO [department] (department_id, code, name, leader_staff_id, description, is_active) VALUES
(1,N'DEV',N'Phòng Phát triển',NULL,NULL,1),
(2,N'QA',N'Phòng Kiểm thử',NULL,NULL,1),
(3,N'PMO',N'Văn phòng Dự án',NULL,NULL,1);
SET IDENTITY_INSERT [department] OFF;
GO

SET IDENTITY_INSERT [job_level] ON;
INSERT INTO [job_level] (job_level_id, code, name, description, sort_order, is_active) VALUES
(1,N'JUNIOR',N'Junior',NULL,1,1),
(2,N'MIDDLE',N'Middle',NULL,2,1),
(3,N'SENIOR',N'Senior',NULL,3,1),
(4,N'LEAD',N'Lead',NULL,4,1);
SET IDENTITY_INSERT [job_level] OFF;
GO

SET IDENTITY_INSERT [job_position] ON;
INSERT INTO [job_position] (job_position_id, code, name, description, is_active) VALUES
(1,N'DEV',N'Lập trình viên',NULL,1),
(2,N'QA',N'Kiểm thử viên',NULL,1),
(3,N'BA',N'Phân tích nghiệp vụ',NULL,1),
(4,N'PM',N'Quản lý dự án',NULL,1),
(5,N'TL',N'Trưởng nhóm',NULL,1);
SET IDENTITY_INSERT [job_position] OFF;
GO

SET IDENTITY_INSERT [skill_set] ON;
INSERT INTO [skill_set] (skill_id, code, name, category, description, is_active) VALUES
(1,N'JAVA',N'Java',N'Backend',NULL,1),
(2,N'SPRING',N'Spring Boot',N'Backend',NULL,1),
(3,N'REACT',N'React',N'Frontend',NULL,1),
(4,N'SQL',N'SQL Server',N'Database',NULL,1),
(5,N'TEST',N'Manual Testing',N'QA',NULL,1);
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

-- ============================================================
-- 3) NHÂN SỰ (staff)  — 8 người
-- ============================================================
SET IDENTITY_INSERT [staff] ON;
INSERT INTO [staff] (staff_id, employee_code, full_name, email, phone, department_id, job_level_id, job_position_id, contract_type, active_from, status, is_deleted) VALUES
(1,N'EMP001',N'Nguyễn Văn Admin',N'admin@prms.com',N'0900000001',3,4,4,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
(2,N'EMP002',N'Trần Thị Director',N'director@prms.com',N'0900000002',3,4,4,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
(3,N'EMP003',N'Lê Văn HR',N'hr@prms.com',N'0900000003',3,3,3,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
(4,N'EMP004',N'Phạm Thị Resource',N'rm@prms.com',N'0900000004',3,4,4,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
(5,N'EMP005',N'Hoàng Văn Project',N'pm@prms.com',N'0900000005',3,4,4,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
(6,N'EMP006',N'Vũ Thị TeamLead',N'tl@prms.com',N'0900000006',1,4,5,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
(7,N'EMP007',N'Đặng Văn Staff',N'staff@prms.com',N'0900000007',1,2,1,N'FULL_TIME','2024-01-01',N'ACTIVE',0),
(8,N'EMP008',N'Bùi Thị Dev',N'dev2@prms.com',N'0900000008',1,1,1,N'FULL_TIME','2024-01-01',N'ACTIVE',0);
SET IDENTITY_INSERT [staff] OFF;
GO
-- Gán trưởng phòng (giờ staff đã tồn tại)
UPDATE [department] SET leader_staff_id = 6 WHERE department_id = 1;  -- DEV -> TeamLead
UPDATE [department] SET leader_staff_id = 2 WHERE department_id = 3;  -- PMO -> Director
GO

-- Kỹ năng của nhân viên (staff_skill) — tùy chọn, để test skill
INSERT INTO [staff_skill] (staff_id, skill_id, level_id, is_active) VALUES
(6,1,4,1),(6,2,4,1),(7,1,2,1),(7,3,2,1),(8,3,1,1),(8,4,1,1);
GO

-- ============================================================
-- 4) TÀI KHOẢN (account) — mật khẩu: 123456 (bcrypt), login bằng username
-- ============================================================
SET IDENTITY_INSERT [account] ON;
INSERT INTO [account] (account_id, staff_id, role_id, username, email, password_hash, auth_method, status, failed_login_count, is_deleted) VALUES
(1,1,1,N'admin',    N'admin@prms.com',    N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
(2,2,2,N'director', N'director@prms.com', N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
(3,3,3,N'hr',       N'hr@prms.com',       N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
(4,4,4,N'rm',       N'rm@prms.com',       N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
(5,5,5,N'pm',       N'pm@prms.com',       N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
(6,6,6,N'tl',       N'tl@prms.com',       N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0),
(7,7,7,N'staff',    N'staff@prms.com',    N'$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y',N'LOCAL',N'ACTIVE',0,0);
SET IDENTITY_INSERT [account] OFF;
GO

-- ============================================================
-- 5) DỮ LIỆU NGHIỆP VỤ MẪU (để test luồng)
-- ============================================================
-- Dự án của PM (staff 5)
SET IDENTITY_INSERT [project] ON;
INSERT INTO [project] (project_id, project_code, project_name, project_type_id, owner_pm_id, description, start_date, end_date, status, is_deleted) VALUES
(1,N'PRJ-001',N'Hệ thống PRMS',1,5,N'Dự án quản lý nguồn lực nội bộ','2025-01-01','2025-12-31',N'ACTIVE',0);
SET IDENTITY_INSERT [project] OFF;
GO

-- Milestone (From-To). Cột 'deleted' do entity Milestone giữ -> ddl-auto đã thêm.
SET IDENTITY_INSERT [project_milestone] ON;
INSERT INTO [project_milestone] (milestone_id, project_id, milestone_name, description, start_date, end_date, status, deleted) VALUES
(1,1,N'Giai đoạn 1 - Phân tích',N'Thu thập & phân tích yêu cầu','2025-01-01','2025-03-31',N'IN_PROGRESS',0),
(2,1,N'Giai đoạn 2 - Phát triển',N'Lập trình & kiểm thử','2025-04-01','2025-09-30',N'PENDING',0);
SET IDENTITY_INSERT [project_milestone] OFF;
GO

-- Scope mẫu. Cột in_scope/notes/deleted do entity giữ -> ddl-auto đã thêm.
SET IDENTITY_INSERT [project_scope] ON;
INSERT INTO [project_scope] (scope_id, project_id, scope_name, description, status, in_scope, deleted) VALUES
(1,1,N'Quản lý nhân sự',N'CRUD nhân sự, phân quyền',N'IN_SCOPE',1,0),
(2,1,N'App di động',N'Ngoài phạm vi giai đoạn này',N'OUT_OF_SCOPE',0,0);
SET IDENTITY_INSERT [project_scope] OFF;
GO

-- Task mẫu (gán cho Staff 7 để test timesheet sau này)
SET IDENTITY_INSERT [task] ON;
INSERT INTO [task] (task_id, project_id, assigned_staff_id, title, description, priority, status, created_by_pm_id, is_deleted) VALUES
(1,1,7,N'Thiết kế màn hình đăng nhập',N'FE + validate',N'HIGH',N'PENDING',5,0),
(2,1,7,N'API quản lý nhân sự',N'CRUD staff',N'MEDIUM',N'PENDING',5,0),
(3,1,NULL,N'Viết tài liệu hướng dẫn',N'User guide',N'LOW',N'PENDING',5,0);
SET IDENTITY_INSERT [task] OFF;
GO

-- Đơn nghỉ mẫu (Staff 7 xin nghỉ). leave_type để trống, chỉ dùng reason.
-- Cột 'deleted' do entity LeaveRequest giữ -> ddl-auto đã thêm.
SET IDENTITY_INSERT [leave_request] ON;
INSERT INTO [leave_request] (leave_request_id, staff_id, reviewer_id, leave_type, start_date, end_date, reason, status, deleted) VALUES
(1,7,NULL,N'OTHER','2025-06-10','2025-06-12',N'Về quê có việc gia đình',N'PENDING',0);
SET IDENTITY_INSERT [leave_request] OFF;
GO

-- ============================================================
-- 6) ĐỒNG BỘ LẠI IDENTITY (để app tạo bản ghi mới không trùng id)
-- ============================================================
DBCC CHECKIDENT('[role]', RESEED, 7);
DBCC CHECKIDENT('[department]', RESEED, 3);
DBCC CHECKIDENT('[job_level]', RESEED, 4);
DBCC CHECKIDENT('[job_position]', RESEED, 5);
DBCC CHECKIDENT('[skill_set]', RESEED, 5);
DBCC CHECKIDENT('[project_type]', RESEED, 3);
DBCC CHECKIDENT('[report_type]', RESEED, 3);
DBCC CHECKIDENT('[resolve_way]', RESEED, 3);
DBCC CHECKIDENT('[staff]', RESEED, 8);
DBCC CHECKIDENT('[account]', RESEED, 7);
DBCC CHECKIDENT('[project]', RESEED, 1);
DBCC CHECKIDENT('[project_milestone]', RESEED, 2);
DBCC CHECKIDENT('[project_scope]', RESEED, 2);
DBCC CHECKIDENT('[task]', RESEED, 3);
DBCC CHECKIDENT('[leave_request]', RESEED, 1);
GO

PRINT N'✅ Seed xong. Đăng nhập: admin/director/hr/rm/pm/tl/staff — mật khẩu: 123456';
GO
