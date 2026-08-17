USE PRMS_DB;
GO

DECLARE @pwd NVARCHAR(512) = N'$2a$10$H0JqEjpZfzAeLQ9Ke7VK/erK.WgsuqG8IizoDzkPyavZ3eTwnrK4S';
DECLARE @now DATETIME2(0) = SYSDATETIME();

DECLARE @staff TABLE (employee_code NVARCHAR(50), full_name NVARCHAR(200), email NVARCHAR(254), username NVARCHAR(100), role_code NVARCHAR(50));

INSERT INTO @staff (employee_code, full_name, email, username, role_code) VALUES
(N'EMP-ADMIN', N'System Admin', N'admin@prms.local', N'admin', N'ADMIN'),
(N'EMP-DIR', N'Nguyen Van Director', N'director@prms.local', N'director', N'DIRECTOR'),
(N'EMP-HR', N'Tran Thi HR', N'hr@prms.local', N'hr', N'HR'),
(N'EMP-RM', N'Le Van RM', N'rm@prms.local', N'rm', N'RM'),
(N'EMP-PM1', N'Pham Van PM1', N'pm1@prms.local', N'pm1', N'PM'),
(N'EMP-PM2', N'Hoang Thi PM2', N'pm2@prms.local', N'pm2', N'PM'),
(N'EMP-TL1', N'Vu Van TL1', N'tl1@prms.local', N'tl1', N'TL'),
(N'EMP-TL2', N'Do Thi TL2', N'tl2@prms.local', N'tl2', N'TL'),
(N'EMP-TL3', N'Bui Van TL3', N'tl3@prms.local', N'tl3', N'TL'),
(N'EMP-TL4', N'Dang Thi TL4', N'tl4@prms.local', N'tl4', N'TL'),
(N'EMP-STAFF1', N'Staff One', N'staff1@prms.local', N'staff1', N'STAFF'),
(N'EMP-STAFF2', N'Staff Two', N'staff2@prms.local', N'staff2', N'STAFF'),
(N'EMP-STAFF3', N'Staff Three', N'staff3@prms.local', N'staff3', N'STAFF'),
(N'EMP-STAFF4', N'Staff Four', N'staff4@prms.local', N'staff4', N'STAFF'),
(N'EMP-STAFF5', N'Staff Five', N'staff5@prms.local', N'staff5', N'STAFF'),
(N'EMP-STAFF6', N'Staff Six', N'staff6@prms.local', N'staff6', N'STAFF'),
(N'EMP-STAFF7', N'Staff Seven', N'staff7@prms.local', N'staff7', N'STAFF'),
(N'EMP-STAFF8', N'Staff Eight', N'staff8@prms.local', N'staff8', N'STAFF'),
(N'EMP-STAFF9', N'Staff Nine', N'staff9@prms.local', N'staff9', N'STAFF'),
(N'EMP-STAFF10', N'Staff Ten', N'staff10@prms.local', N'staff10', N'STAFF'),
(N'EMP-STAFF11', N'Staff Eleven', N'staff11@prms.local', N'staff11', N'STAFF'),
(N'EMP-STAFF12', N'Staff Twelve', N'staff12@prms.local', N'staff12', N'STAFF');

INSERT INTO [dbo].[staff]
(employee_code, full_name, email, phone, department_id, job_level_id, job_position_id, contract_type, active_from, active_to, status, is_deleted, created_at, updated_at, department)
SELECT employee_code, full_name, email, NULL, NULL, NULL, NULL, N'FULL_TIME', CAST(@now AS DATE), NULL, N'ACTIVE', 0, @now, NULL, NULL
FROM @staff;

INSERT INTO [dbo].[account]
(staff_id, role_id, username, email, password_hash, auth_method, status, failed_login_count, last_login_at, is_deleted, created_at, updated_at)
SELECT s.staff_id, r.role_id, x.username, x.email, @pwd, N'LOCAL', N'ACTIVE', 0, NULL, 0, @now, NULL
FROM @staff x
JOIN [dbo].[staff] s ON s.employee_code = x.employee_code
JOIN [dbo].[role] r ON r.code = x.role_code;
GO