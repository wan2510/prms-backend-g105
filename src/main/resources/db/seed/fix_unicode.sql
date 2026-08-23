-- Fix tiếng Việt "?" : chuyển cột text varchar -> nvarchar, rồi xoá seed cũ để nạp lại.
-- Chạy với cờ -I (QUOTED_IDENTIFIER ON). Sau script này chạy lại data.sql (cũng -I).
USE PRMS_DB;
GO
SET QUOTED_IDENTIFIER ON;
SET ANSI_NULLS ON;
GO
SET NOCOUNT ON;

/* 1) Đổi mọi cột text varchar/char -> nvarchar/nchar (bỏ qua cột nằm trong index
      như code/username/email = ASCII, và cột có check constraint như status).
      Chạy từng lệnh trong TRY/CATCH: cột nào không đổi được thì bỏ qua, in ra. */
DECLARE @stmt NVARCHAR(MAX);
DECLARE cur CURSOR LOCAL FAST_FORWARD FOR
  SELECT 'ALTER TABLE '+QUOTENAME(SCHEMA_NAME(t.schema_id))+'.'+QUOTENAME(t.name)
       +' ALTER COLUMN '+QUOTENAME(c.name)+' n'+ty.name+'('
       + CASE WHEN c.max_length=-1 THEN 'max' ELSE CAST(c.max_length AS varchar(10)) END +')'
       + CASE WHEN c.is_nullable=1 THEN ' NULL' ELSE ' NOT NULL' END
  FROM sys.columns c
  JOIN sys.tables t  ON t.object_id=c.object_id AND t.is_ms_shipped=0
  JOIN sys.types  ty ON ty.user_type_id=c.user_type_id
  WHERE ty.name IN ('varchar','char') AND c.is_computed=0
    AND NOT EXISTS (SELECT 1 FROM sys.index_columns ic
                    WHERE ic.object_id=c.object_id AND ic.column_id=c.column_id)
    AND NOT EXISTS (SELECT 1 FROM sys.check_constraints cc
                    WHERE cc.parent_object_id=c.object_id
                      AND CHARINDEX('['+c.name+']', cc.definition)>0);
OPEN cur; FETCH NEXT FROM cur INTO @stmt;
WHILE @@FETCH_STATUS=0
BEGIN
  BEGIN TRY EXEC sys.sp_executesql @stmt; END TRY
  BEGIN CATCH PRINT 'SKIP: '+@stmt+'  -> '+ERROR_MESSAGE(); END CATCH
  FETCH NEXT FROM cur INTO @stmt;
END
CLOSE cur; DEALLOCATE cur;
PRINT '>> Da chuyen cot text sang NVARCHAR.';

/* 2) Xoá dữ liệu seed cũ (đang bị "?") theo thứ tự khoá ngoại để nạp lại. */
DELETE FROM [dbo].[staff_member_skillset];
DELETE FROM [dbo].[account];
DELETE FROM [dbo].[staff];
DELETE FROM [dbo].[job_position];
DELETE FROM [dbo].[job_level];
DELETE FROM [dbo].[skill_set];
DELETE FROM [dbo].[project_type];
DELETE FROM [dbo].[report_type];
DELETE FROM [dbo].[role];
PRINT '>> Da xoa seed cu. Bay gio chay lai data.sql (voi -I) de nap lai dung tieng Viet.';
GO
