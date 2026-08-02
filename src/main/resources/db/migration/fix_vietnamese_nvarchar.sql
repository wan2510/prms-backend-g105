-- =============================================================================
-- FIX LỖI TIẾNG VIỆT HIỂN THỊ "?" (SQL Server / PRMS_DB)
-- -----------------------------------------------------------------------------
-- Nguyên nhân: nhiều cột text được tạo là VARCHAR (single-byte, theo code page).
-- Khi lưu chữ Việt có dấu phức (ễ, ị, ộ, ấ, ỉ, ố... — Unicode U+1Exx) mà code page
-- không biểu diễn được -> SQL Server chuyển thành "?". (â/ô/ê/đ/ơ/ư còn vì nằm
-- trong code page 1258.)
--
-- Cách xử lý: đổi các cột text chứa tiếng Việt sang NVARCHAR (Unicode).
-- Kết hợp với `spring.jpa.properties.hibernate.use_nationalized_character_data=true`
-- trong application.properties (từ nay String -> NVARCHAR cho bảng tạo mới).
--
-- CÁCH CHẠY: mở SSMS/Azure Data Studio, chọn database PRMS_DB, chạy nguyên file này
-- MỘT LẦN. An toàn chạy lại nhiều lần (NVARCHAR chứa được mọi ký tự VARCHAR).
--
-- ⚠️ LƯU Ý: dữ liệu ĐÃ bị lưu thành "?" thì KHÔNG khôi phục được (đã mất lúc ghi).
-- Sau khi chạy script + restart backend, hãy NHẬP LẠI các bản ghi đang hiển thị "?"
-- (VD: tên nhân sự, lý do nghỉ phép...). Bản ghi mới sẽ lưu tiếng Việt đúng.
--
-- Chỉ đổi cột chứa tiếng Việt; BỎ QUA các cột mã/enum/ascii (code, status, type,
-- username, email, password_hash, phone, azure_*) vì không cần và tránh đụng
-- unique index.
-- =============================================================================

USE [PRMS_DB];
GO

-- staff_member
ALTER TABLE [dbo].[staff_member] ALTER COLUMN [full_name]  NVARCHAR(200) NOT NULL;
ALTER TABLE [dbo].[staff_member] ALTER COLUMN [department] NVARCHAR(150) NULL;
GO

-- team
ALTER TABLE [dbo].[team] ALTER COLUMN [team_name]   NVARCHAR(150) NOT NULL;
ALTER TABLE [dbo].[team] ALTER COLUMN [description] NVARCHAR(500) NULL;
GO

-- project
ALTER TABLE [dbo].[project] ALTER COLUMN [project_name] NVARCHAR(250) NOT NULL;
GO

-- role (tên/mô tả vai trò hiển thị)
ALTER TABLE [dbo].[role] ALTER COLUMN [name]        NVARCHAR(100) NOT NULL;
ALTER TABLE [dbo].[role] ALTER COLUMN [description] NVARCHAR(500) NULL;
GO

-- job_level
ALTER TABLE [dbo].[job_level] ALTER COLUMN [name]        NVARCHAR(100) NOT NULL;
ALTER TABLE [dbo].[job_level] ALTER COLUMN [description] NVARCHAR(500) NULL;
GO

-- job_position
ALTER TABLE [dbo].[job_position] ALTER COLUMN [name]        NVARCHAR(150) NOT NULL;
ALTER TABLE [dbo].[job_position] ALTER COLUMN [description] NVARCHAR(500) NULL;
GO

-- skill_set
ALTER TABLE [dbo].[skill_set] ALTER COLUMN [name]        NVARCHAR(150) NOT NULL;
ALTER TABLE [dbo].[skill_set] ALTER COLUMN [description] NVARCHAR(500) NULL;
ALTER TABLE [dbo].[skill_set] ALTER COLUMN [category]    NVARCHAR(100) NULL;
GO

-- project_type
ALTER TABLE [dbo].[project_type] ALTER COLUMN [name]        NVARCHAR(100) NOT NULL;
ALTER TABLE [dbo].[project_type] ALTER COLUMN [description] NVARCHAR(500) NULL;
GO

-- report_type
ALTER TABLE [dbo].[report_type] ALTER COLUMN [name]        NVARCHAR(150) NOT NULL;
ALTER TABLE [dbo].[report_type] ALTER COLUMN [description] NVARCHAR(500) NULL;
GO

-- resolve_way
ALTER TABLE [dbo].[resolve_way] ALTER COLUMN [name]        NVARCHAR(150) NOT NULL;
ALTER TABLE [dbo].[resolve_way] ALTER COLUMN [description] NVARCHAR(500) NULL;
GO

-- leave_request
ALTER TABLE [dbo].[leave_request] ALTER COLUMN [reason]          NVARCHAR(500) NULL;
ALTER TABLE [dbo].[leave_request] ALTER COLUMN [decision_reason] NVARCHAR(300) NULL;
GO

-- evaluation_schedule
ALTER TABLE [dbo].[evaluation_schedule] ALTER COLUMN [scope]          NVARCHAR(500) NOT NULL;
ALTER TABLE [dbo].[evaluation_schedule] ALTER COLUMN [decline_reason] NVARCHAR(300) NULL;
GO

-- skill_update_request
ALTER TABLE [dbo].[skill_update_request] ALTER COLUMN [justification] NVARCHAR(500) NOT NULL;
ALTER TABLE [dbo].[skill_update_request] ALTER COLUMN [tl_comment]    NVARCHAR(500) NULL;
ALTER TABLE [dbo].[skill_update_request] ALTER COLUMN [hr_comment]    NVARCHAR(300) NULL;
ALTER TABLE [dbo].[skill_update_request] ALTER COLUMN [evidence]      NVARCHAR(255) NULL;
GO

-- escalation_case (recommended_option hiện lưu nhãn tiếng Việt của phương án)
ALTER TABLE [dbo].[escalation_case] ALTER COLUMN [recommended_option] NVARCHAR(100) NULL;
GO

-- =============================================================================
-- Bảng tạo mới trong các phiên gần đây (milestone, project_scope) — chạy nếu đã tồn tại.
-- Sau khi bật use_nationalized_character_data, nếu bạn DROP các bảng này cho
-- Hibernate tạo lại thì chúng đã là NVARCHAR; script dưới xử lý trường hợp
-- bảng đã tạo trước khi bật cấu hình.
-- =============================================================================
IF OBJECT_ID('dbo.milestone', 'U') IS NOT NULL
BEGIN
    ALTER TABLE [dbo].[milestone] ALTER COLUMN [name]        NVARCHAR(150) NOT NULL;
    ALTER TABLE [dbo].[milestone] ALTER COLUMN [description] NVARCHAR(500) NULL;
END
GO

IF OBJECT_ID('dbo.project_scope', 'U') IS NOT NULL
BEGIN
    ALTER TABLE [dbo].[project_scope] ALTER COLUMN [description] NVARCHAR(500) NOT NULL;
    ALTER TABLE [dbo].[project_scope] ALTER COLUMN [notes]       NVARCHAR(500) NULL;
END
GO

-- =============================================================================
-- GHI CHÚ: các cột dạng lớn đã là NVARCHAR(MAX) sẵn (không cần đổi):
--   conflict_case.description / rm_analysis, report.summary,
--   resolution_proposal.description, vote.comment, import_batch.error_log(*).
-- (*) import_batch.error_log là varchar(max) nhưng chỉ chứa log kỹ thuật (ascii),
--     không bắt buộc đổi.
-- =============================================================================
