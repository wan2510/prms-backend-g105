-- ============================================================================
-- Seed cho integration test (L2 / L3 HTTPFlows).
--
-- Tên tài khoản BẮT BUỘC khớp cột "Role / Session" trong workbook test case:
--   staff_01 · tl_01 · pm_01 · rm_01 · hr_01 · director_01 · admin
-- Vì @WithMockUser(username=...) chỉ tạo danh tính giả trong Spring Security,
-- còn service lại tra DB qua CurrentUserService — sai tên là test NỔ chứ không
-- phải fail.
--
-- Mật khẩu chung: 123456 (bcrypt, lấy từ db/PRMS_Seed_Data_V2.sql).
--
-- ID đặt cứng bằng IDENTITY_INSERT để test đoán trước được (staff_id=1 luôn là
-- staff_01). Nếu để identity tự tăng thì mỗi lần seed lại ra ID khác nhau.
--
-- Tên người dùng CHỦ Ý viết không dấu: cột staff.full_name là varchar(200), lưu
-- tiếng Việt sẽ thành "?" và làm test khó đoán. Việc kiểm tra tiếng Việt được
-- tách riêng sang test NVARCHAR, không trộn vào đây.
-- ============================================================================

-- ===== 0a. VÁ SCHEMA: cột allocation.task_id =====
-- Entity Allocation CỐ Ý không map cột task_id (xem javadoc của nó), nên
-- ddl-auto KHÔNG sinh ra cột này. Nhưng AssignmentRepository có 2 native query
-- đọc/ghi thẳng vào `allocation.task_id`:
--   releaseAllocationsByTask()  — trả công suất khi PM duyệt task
--   (và câu COUNT tương ứng)
-- Hệ quả trên CSDL sinh từ entity: PM bấm duyệt task -> "Invalid column name
-- 'task_id'" -> 500. Xem mục lỗi kèm báo cáo.
-- Ở đây thêm cột để test kiểm được LOGIC NGHIỆP VỤ của luồng duyệt; việc vá
-- schema thật thuộc về người sửa code chính, không phải file seed này.
IF COL_LENGTH('allocation', 'task_id') IS NULL
    ALTER TABLE allocation ADD task_id BIGINT NULL;

-- ===== 0b. VÁ SCHEMA: giá trị mặc định cho allocation.is_deleted =====
-- Cùng gốc rễ với 0a. AllocationRequestService.approve() sinh allocation bằng
-- native INSERT (vì entity không map task_id/allocation_request_id) và KHÔNG
-- liệt kê cột is_deleted. Entity khai `nullable = false` mà không kèm DEFAULT,
-- nên schema sinh từ entity có cột NOT NULL không mặc định -> INSERT ném
-- "Cannot insert the value NULL into column 'is_deleted'".
-- Hệ quả: PM bấm duyệt yêu cầu nguồn lực -> 500. Xem B-10 trong BUGS_FROM_IT.md.
-- Thiếu cả created_at (NOT NULL, cũng không mặc định) — cùng một câu INSERT.
IF NOT EXISTS (SELECT 1 FROM sys.default_constraints
               WHERE name = 'df_allocation_is_deleted')
    ALTER TABLE allocation ADD CONSTRAINT df_allocation_is_deleted
        DEFAULT 0 FOR is_deleted;

IF NOT EXISTS (SELECT 1 FROM sys.default_constraints
               WHERE name = 'df_allocation_created_at')
    ALTER TABLE allocation ADD CONSTRAINT df_allocation_created_at
        DEFAULT SYSDATETIMEOFFSET() FOR created_at;

-- ===== 0. Dọn sạch =====
-- CỐ Ý không dùng sp_MSforeachtable: thủ tục đó chạy SQL động nên vấp lỗi
-- "DELETE failed because the following SET options have incorrect settings:
-- QUOTED_IDENTIFIER" trên kết nối JDBC. Viết tường minh theo đúng thứ tự khoá
-- ngoại: bảng con trước, bảng cha sau.
DELETE FROM vote;
DELETE FROM resolution_proposal;
DELETE FROM escalation_case;
DELETE FROM conflict;
DELETE FROM allocation_request_skill;
DELETE FROM hiring_request_skill;
DELETE FROM staff_member_skillset;
DELETE FROM timesheet;
DELETE FROM task;
DELETE FROM allocation;
DELETE FROM allocation_request;
DELETE FROM hiring_request;
DELETE FROM leave_request;
DELETE FROM evaluation_schedule;
DELETE FROM skill_update_request;
DELETE FROM notification_log;
DELETE FROM report;
DELETE FROM project_milestone;
DELETE FROM project_scope;
DELETE FROM audit_log;
DELETE FROM import_batch;
DELETE FROM project;
DELETE FROM account;
-- Gỡ vòng phụ thuộc staff <-> department trước khi xoá hai bảng này.
UPDATE staff SET department_id = NULL;
DELETE FROM department;
DELETE FROM staff;
DELETE FROM project_type;
DELETE FROM report_type;
DELETE FROM resolve_way;
DELETE FROM skill_set;
DELETE FROM job_position;
DELETE FROM job_level;
DELETE FROM role;

-- ===== 1. Vai trò =====
SET IDENTITY_INSERT role ON;
INSERT INTO role (role_id, code, name, is_active, created_at) VALUES
 (1,'ADMIN','Administrator',1,SYSDATETIME()),
 (2,'DIRECTOR','Director',1,SYSDATETIME()),
 (3,'HR','Human Resource',1,SYSDATETIME()),
 (4,'RESOURCE_MANAGER','Resource Manager',1,SYSDATETIME()),
 (5,'PROJECT_MANAGER','Project Manager',1,SYSDATETIME()),
 (6,'TEAM_LEAD','Team Lead',1,SYSDATETIME()),
 (7,'STAFF','Staff',1,SYSDATETIME());
SET IDENTITY_INSERT role OFF;

-- ===== 2. Danh mục tối thiểu =====
SET IDENTITY_INSERT job_level ON;
INSERT INTO job_level (job_level_id, code, name, sort_order, is_active, created_at) VALUES
 (1,'JUNIOR','Junior',1,1,SYSDATETIME()),
 (2,'SENIOR','Senior',2,1,SYSDATETIME());
SET IDENTITY_INSERT job_level OFF;

SET IDENTITY_INSERT job_position ON;
INSERT INTO job_position (job_position_id, code, name, is_active, created_at) VALUES
 (1,'DEV','Developer',1,SYSDATETIME());
SET IDENTITY_INSERT job_position OFF;

SET IDENTITY_INSERT skill_set ON;
INSERT INTO skill_set (skill_id, code, name, is_active, created_at) VALUES
 (1,'JAVA','Java',1,SYSDATETIME()),
 (2,'REACT','React',1,SYSDATETIME());
SET IDENTITY_INSERT skill_set OFF;

SET IDENTITY_INSERT project_type ON;
INSERT INTO project_type (project_type_id, code, name, is_active, created_at) VALUES
 (1,'OUTSOURCE','Outsource',1,SYSDATETIME());
SET IDENTITY_INSERT project_type OFF;

-- ===== 3. Nhân sự =====
-- department_id để NULL trước vì department cần leader_staff_id -> phụ thuộc vòng.
SET IDENTITY_INSERT staff ON;
INSERT INTO staff (staff_id, full_name, status, contract_type, job_position_id, job_level_id, is_deleted, created_at) VALUES
 (1,'Test Staff 01','ACTIVE','FULL_TIME',1,1,0,SYSDATETIME()),
 (2,'Test Team Lead','ACTIVE','FULL_TIME',1,2,0,SYSDATETIME()),
 (3,'Test Project Manager','ACTIVE','FULL_TIME',1,2,0,SYSDATETIME()),
 (4,'Test Resource Manager','ACTIVE','FULL_TIME',1,2,0,SYSDATETIME()),
 (5,'Test HR','ACTIVE','FULL_TIME',1,2,0,SYSDATETIME()),
 (6,'Test Director','ACTIVE','FULL_TIME',1,2,0,SYSDATETIME()),
 (7,'Test Admin','ACTIVE','FULL_TIME',1,2,0,SYSDATETIME()),
 (8,'Test Staff 02','ACTIVE','FULL_TIME',1,1,0,SYSDATETIME());
SET IDENTITY_INSERT staff OFF;

-- ===== 4. Phòng ban — tl_01 làm trưởng nhóm =====
SET IDENTITY_INSERT department ON;
INSERT INTO department (department_id, code, name, leader_staff_id, is_active, is_deleted, created_at) VALUES
 (1,'BE_TEAM','Backend Team',2,1,0,SYSDATETIME());
SET IDENTITY_INSERT department OFF;

-- staff_01 và staff_02 thuộc team của tl_01 (cần cho các test TL duyệt/gán)
UPDATE staff SET department_id = 1 WHERE staff_id IN (1,2,8);

-- ===== 5. Tài khoản =====
-- password_hash tương ứng mật khẩu "123456"
SET IDENTITY_INSERT account ON;
INSERT INTO account (account_id, staff_id, role_id, username, email, password_hash, auth_method, status, failed_login_count, is_deleted, created_at) VALUES
 (1,1,7,'staff_01',   'staff01@prms.test',  '$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y','LOCAL','ACTIVE',0,0,SYSDATETIME()),
 (2,2,6,'tl_01',      'tl01@prms.test',     '$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y','LOCAL','ACTIVE',0,0,SYSDATETIME()),
 (3,3,5,'pm_01',      'pm01@prms.test',     '$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y','LOCAL','ACTIVE',0,0,SYSDATETIME()),
 (4,4,4,'rm_01',      'rm01@prms.test',     '$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y','LOCAL','ACTIVE',0,0,SYSDATETIME()),
 (5,5,3,'hr_01',      'hr01@prms.test',     '$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y','LOCAL','ACTIVE',0,0,SYSDATETIME()),
 (6,6,2,'director_01','director01@prms.test','$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y','LOCAL','ACTIVE',0,0,SYSDATETIME()),
 (7,7,1,'admin',      'admin@prms.test',    '$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y','LOCAL','ACTIVE',0,0,SYSDATETIME()),
 (8,8,7,'staff_02',   'staff02@prms.test',  '$2a$10$M5iomy58HWp/6lk0UbEk0.6eNqsWOb6KI6wHOo/GmqOGKoTHy117y','LOCAL','ACTIVE',0,0,SYSDATETIME());
SET IDENTITY_INSERT account OFF;

-- ===== 6. Dự án do pm_01 sở hữu =====
SET IDENTITY_INSERT project ON;
INSERT INTO project (project_id, project_code, project_name, status, owner_pm_id, project_type_id, is_deleted, created_at) VALUES
 (1,'PRJ-TEST-01','Test Project Alpha','ACTIVE',3,1,0,SYSDATETIME());
SET IDENTITY_INSERT project OFF;
