/* ==========================================================================
   PRMS — Mô hình tính Effort theo ngày
   --------------------------------------------------------------------------
   Chạy script này MỘT LẦN trên CSDL PRMS_DB đang có.

   Script viết theo kiểu chạy lại được (idempotent): chạy nhiều lần không lỗi,
   không nhân đôi dữ liệu.

   Thay đổi so với bản trước: KHÔNG còn bảng holiday. Danh sách ngày nghỉ lễ đã
   chuyển sang application.properties (khoá prms.working-day.holidays) để PRMS_DB
   giữ nguyên schema gốc, không phát sinh bảng mới. Phần 2 dưới đây dọn bảng cũ
   nếu nó đã được tạo ở lần chạy trước.

   Lưu ý: ứng dụng đang bật spring.jpa.hibernate.ddl-auto=update nên Hibernate
   cũng sẽ tự thêm cột planned_hours khi khởi động. Script này dùng khi muốn
   chuẩn bị CSDL trước, và để rà soát dữ liệu cũ ở phần 3.
   ========================================================================== */

/* --------------------------------------------------------------------------
   1. Giờ kế hoạch của task
   Đây là dữ liệu gốc để tính mức chiếm dụng nguồn lực:
       số ngày công b = số ngày T2–T6 trong [start_date, due_date], trừ ngày lễ
       effort mỗi ngày = planned_hours / (b * 8) * 100  (%)
   Cột để NULL được vì các task tạo trước khi có tính năng này chưa có số liệu;
   tầng nghiệp vụ bắt buộc phải khai khi tạo hoặc sửa task.
   -------------------------------------------------------------------------- */
IF NOT EXISTS (SELECT 1 FROM sys.columns
               WHERE object_id = OBJECT_ID('dbo.task') AND name = 'planned_hours')
BEGIN
    ALTER TABLE dbo.task ADD planned_hours DECIMAL(6,2) NULL;
END
GO

/* --------------------------------------------------------------------------
   2. Dọn bảng holiday (nếu có)
   Bảng này thuộc bản thiết kế trước và có thể đã được ddl-auto=update sinh ra
   khi chạy backend. Nay không entity nào ánh xạ tới nó nữa nên nó chỉ là bảng
   mồ côi — xoá đi để schema đúng bằng PRMS_DB gốc cộng đúng một cột planned_hours.

   Nếu đã nhập tay danh sách ngày lễ vào bảng này, hãy chép sang
   application.properties TRƯỚC khi xoá:
       SELECT STRING_AGG(CONVERT(VARCHAR(10), holiday_date, 23), ',')
       FROM dbo.holiday;
   -------------------------------------------------------------------------- */
IF EXISTS (SELECT 1 FROM sys.tables WHERE name = 'holiday' AND schema_id = SCHEMA_ID('dbo'))
BEGIN
    DROP TABLE dbo.holiday;
END
GO

/* --------------------------------------------------------------------------
   3. Rà soát dữ liệu cũ
   Các task đang hoạt động mà thiếu giờ kế hoạch hoặc thiếu khoảng ngày sẽ đóng
   góp 0% vào tải của nhân sự — bảng điều khiển sẽ báo người đó rảnh trong khi
   thực tế đang có việc. Chạy câu lệnh dưới đây để lấy danh sách cần bổ sung.
   -------------------------------------------------------------------------- */
SELECT  t.task_id,
        t.title,
        p.project_name,
        s.full_name          AS assigned_staff,
        t.status,
        t.start_date,
        t.due_date,
        t.planned_hours
FROM    dbo.task t
        LEFT JOIN dbo.project      p ON p.project_id = t.project_id
        LEFT JOIN dbo.staff        s ON s.staff_id   = t.assigned_staff_id
WHERE   t.is_deleted = 0
        AND UPPER(t.status) NOT IN ('FULFILLED', 'CANCELLED')
        AND (t.planned_hours IS NULL OR t.start_date IS NULL OR t.due_date IS NULL)
ORDER BY p.project_name, t.task_id;
GO
