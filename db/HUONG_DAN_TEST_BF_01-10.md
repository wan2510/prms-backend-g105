# HƯỚNG DẪN TEST LẠI TOÀN BỘ BUSINESS FLOW (BF-01 → BF-10)

> Áp dụng cho seed mới `PRMS_Seed_Data_V2.sql`.
> Mật khẩu **CHUNG cho 18 tài khoản: `123456`** — đăng nhập bằng **USERNAME** (không phải email).

---

## 0. Chuẩn bị trước khi test

### 0.1 Thứ tự chạy

1. Dừng backend đang chạy (**bắt buộc** — Windows khoá file `.class`/`.jar` nên build khi app còn chạy sẽ không có tác dụng).
2. Chạy schema nếu DB chưa có:
   - `PRMS_Database.sql`
   - `PRMS_Additional_Tables.sql`
3. Build lại backend (dự án dùng **Gradle**, không phải Maven):
   ```
   cd D:\Semester_9\PRMS_project\prms-backend
   gradlew.bat clean build -x test
   gradlew.bat bootRun
   ```
   Khởi động 1 lần để `ddl-auto=update` tạo các cột phụ, rồi **dừng lại**.
4. Chạy `PRMS_Seed_Data_V2.sql` (script tự **xoá sạch dữ liệu cũ** trước khi seed).
5. Chạy lại backend + frontend (`npm run dev`).

> Script seed vẫn chạy được kể cả khi bỏ qua bước 3 — khối `1b` tự thêm các cột mà `ddl-auto` sẽ thêm.

### 0.2 Xác nhận seed thành công

Cuối script in ra 3 bảng kiểm tra. Kỳ vọng:

| Bảng | Số dòng |
|---|---|
| account | 18 |
| staff | 18 |
| department | 4 |
| project | 3 |
| project_milestone | 5 |
| project_scope | 5 |
| allocation_request | 8 |
| allocation | 5 |
| task | 10 |
| leave_request | 4 |
| conflict | 2 |
| hiring_request | 2 |

Bảng kiểm tra thứ 2 (mỗi TL thấy bao nhiêu STAFF) phải ra **3 team × 3 staff**:

| team | team_lead | so_staff_role_STAFF |
|---|---|---|
| Phòng Phát triển | Team Lead 1 | 3 |
| Phòng Kiểm thử | Team Lead 2 | 3 |
| Phòng Phát triển 2 | Team Lead 3 | 3 |

Bảng thứ 3 (dropdown "Gán nhân sự" của PM) phải ra: **PRJ-001 → Staff 1, 2, 3** và **PRJ-002 → Staff 4, 5**.
Nếu bảng này rỗng, dropdown gán nhân sự của PM sẽ rỗng theo.

### 0.3 Việc còn phải làm thủ công (ngoài seed)

Xoá các file frontend mồ côi (bridge không xoá được file trên máy bạn) — file đầu tiên **bắt buộc** vì nó import hàm đã bị gỡ và sẽ làm hỏng `npm run build`:

- `src/features/teamLead/pages/TimesheetApprovalPage.jsx` ← **bắt buộc**
- `src/features/teamLead/pages/TLConflictPage.jsx`
- `src/features/resourceManager/pages/ResourceInventoryPage.jsx`
- `src/features/resourceManager/pages/ResourceRequestsPage.jsx`
- `src/features/admin/pages/ProjectTermPage.jsx`
- `src/features/admin/pages/ReportTermPage.jsx`

---

## 1. Danh sách tài khoản

| Username | Mật khẩu | Role | Họ tên | staff_id | Team (department) |
|---|---|---|---|---|---|
| `admin` | 123456 | ADMIN | Admin 1 | 1 | PMO |
| `director` | 123456 | DIRECTOR | Director 1 | 2 | PMO (trưởng phòng) |
| `hr` | 123456 | HR | HR 1 | 3 | PMO |
| `rm` | 123456 | RESOURCE_MANAGER | RM 1 | 4 | PMO |
| `pm1` | 123456 | PROJECT_MANAGER | PM 1 | 5 | PMO |
| `pm2` | 123456 | PROJECT_MANAGER | PM 2 | 6 | PMO |
| `tl1` | 123456 | TEAM_LEAD | Team Lead 1 | 7 | DEV (trưởng nhóm) |
| `tl2` | 123456 | TEAM_LEAD | Team Lead 2 | 8 | QA (trưởng nhóm) |
| `tl3` | 123456 | TEAM_LEAD | Team Lead 3 | 9 | DEV2 (trưởng nhóm) |
| `staff1` | 123456 | STAFF | Staff 1 | 10 | DEV |
| `staff2` | 123456 | STAFF | Staff 2 | 11 | DEV |
| `staff3` | 123456 | STAFF | Staff 3 | 12 | DEV |
| `staff4` | 123456 | STAFF | Staff 4 | 13 | QA |
| `staff5` | 123456 | STAFF | Staff 5 | 14 | QA |
| `staff6` | 123456 | STAFF | Staff 6 | 15 | QA |
| `staff7` | 123456 | STAFF | Staff 7 | 16 | DEV2 |
| `staff8` | 123456 | STAFF | Staff 8 | 17 | DEV2 |
| `staff9` | 123456 | STAFF | Staff 9 | 18 | DEV2 |

**Quan hệ team** (quyết định việc TL nhìn thấy ai): `staff.department_id` → `department.leader_staff_id`.
Team Lead 1 → Staff 1/2/3 · Team Lead 2 → Staff 4/5/6 · Team Lead 3 → Staff 7/8/9.

---

## 2. Bản đồ dữ liệu nghiệp vụ đã seed

### Dự án

| # | Mã | Tên | PM sở hữu | Trạng thái | Ghi chú |
|---|---|---|---|---|---|
| 1 | PRJ-001 | Hệ thống PRMS | PM 1 | ACTIVE | dữ liệu dày, dùng test luồng chính |
| 2 | PRJ-002 | App Bán Hàng Mobile | PM 2 | ACTIVE | dùng test cách ly quyền giữa 2 PM |
| 3 | PRJ-003 | Cổng Báo Cáo Nội Bộ | PM 1 | CREATED | trống scope/milestone/task — để test BF-03 từ đầu |

### Yêu cầu phân bổ (allocation_request)

| # | Dự án | PM gửi | TL duyệt | Nhân sự | Trạng thái | Dùng để test |
|---|---|---|---|---|---|---|
| 1 | PRJ-001 | PM 1 | TL 1 | Staff 1 | ALLOCATED | đã xong |
| 2 | PRJ-001 | PM 1 | TL 1 | Staff 2 | ALLOCATED | đã xong |
| 3 | PRJ-001 | PM 1 | TL 1 | Staff 3 | ALLOCATED | đã xong |
| 4 | PRJ-001 | PM 1 | — | — | **PENDING** | TL 2 chọn người (BF-04) |
| 5 | PRJ-002 | PM 2 | TL 2 | Staff 4 | ALLOCATED | đã xong |
| 6 | PRJ-002 | PM 2 | TL 2 | Staff 5 | ALLOCATED | đã xong |
| 7 | PRJ-002 | PM 2 | — | — | **PENDING** | TL 3 chọn người (BF-04) |
| 8 | PRJ-001 | PM 1 | TL 1 | — | **CONFLICTED** | vào BF-05 |

### Task (đủ 5 trạng thái luồng PM ↔ Staff)

| # | Dự án | Giao cho | Trạng thái | Dùng để test |
|---|---|---|---|---|
| 1 | PRJ-001 | Staff 1 | PENDING | Staff bấm **Nhận task** |
| 2 | PRJ-001 | Staff 1 | RECEIVED | Staff bấm **Nộp** |
| 3 | PRJ-001 | Staff 2 | SUBMITTED | PM 1 **Duyệt** |
| 4 | PRJ-001 | Staff 2 | REQUESTING (+ lý do) | Staff **Nộp lại** |
| 5 | PRJ-001 | Staff 3 | FULFILLED | trạng thái cuối, không sửa được |
| 6 | PRJ-001 | Staff 3 | RECEIVED | dự phòng |
| 7 | PRJ-001 | — | PENDING | PM 1 **gán nhân sự** |
| 8 | PRJ-002 | Staff 4 | SUBMITTED | PM 2 **Từ chối** |
| 9 | PRJ-002 | Staff 5 | PENDING | — |
| 10 | PRJ-002 | — | PENDING | PM 2 gán nhân sự |

---

## 3. Kịch bản test theo từng Business Flow

Ký hiệu: **[R]** = kết quả kỳ vọng · **[N]** = ca âm (phải bị chặn).

---

### BF-01 — Quản lý nhân sự (HR, RM)

Đăng nhập `hr`.

1. Vào **Quản lý nhân sự** → **[R]** hiện đủ 18 người, tên dạng `Admin 1`, `PM 1`, `Team Lead 1`, `Staff 1`…
2. Tạo mới 1 nhân sự (mã `EMP019`, email mới, phòng ban DEV, level Junior, vị trí DEV) → **[R]** lưu thành công, `staff_id` = 19 (identity đã reseed về 18).
3. **[N]** Tạo lại với email `staff1@prms.com` → **[R]** bị chặn bởi `uq_staff_email`, hiện thông báo trùng, **không** tạo bản ghi.
4. **[N]** Tạo lại với mã `EMP001` → bị chặn bởi `uq_staff_employee_code`.
5. **[N]** Bỏ trống Họ tên / Ngày bắt đầu → **[R]** báo lỗi validate ngay trên form.
6. Sửa `Staff 9` → đổi số điện thoại, lưu → **[R]** cập nhật đúng, danh sách refresh.
7. Xoá (mềm) `Staff 9` → **[R]** biến khỏi danh sách; kiểm tra DB `is_deleted = 1`, bản ghi vẫn còn.
8. Import Excel (nếu bật): thử file sai định dạng → **[R]** hệ thống từ chối và báo lỗi, không tạo bản ghi nào.
9. Đăng nhập `rm` → **Resource Pool / Nhân sự** → **[R]** thấy danh sách nhân sự kèm % đã phân bổ: Staff 1 = 50%, Staff 2 = 50%, Staff 3 = 40%, Staff 4 = 60%, Staff 5 = 50%, còn lại 0%.

---

### BF-02 — Cập nhật kỹ năng (Staff → TL → HR)

Dữ liệu sẵn: request #1 PENDING (Staff 1, Java 2→3), #2 TESTING (Staff 2, React 1→2, TL 1 đã hẹn lịch), #3 PASSED (Staff 4).

1. `staff1` → **Kỹ năng của tôi** → **[R]** thấy Java(Middle), Spring(Middle) và 1 yêu cầu đang PENDING.
2. `staff1` gửi yêu cầu mới: kỹ năng `SQL Server`, level đích `Middle`, ghi chú minh chứng → **[R]** tạo thành công, trạng thái PENDING.
3. **[N]** Gửi yêu cầu không chọn level đích → **[R]** bị chặn (cột `target_level_id` NOT NULL — form phải bắt buộc, **không** được sửa DB cho nullable).
4. `tl1` → **Duyệt kỹ năng** → **[R]** chỉ thấy yêu cầu của Staff 1/2/3 (không thấy Staff 4–9).
5. `tl1` xếp lịch đánh giá cho yêu cầu của Staff 1 → **[R]** trạng thái chuyển `TESTING`, có `test_schedule_at`.
6. `tl1` nhập kết quả **Đạt** → **[R]** trạng thái `PASSED`.
7. `hr` → duyệt kết quả → **[R]** kỹ năng trong hồ sơ Staff 1 lên level Senior (`staff_skill.level_id` = 3).
8. Nhập kết quả **Không đạt** cho yêu cầu #2 → **[R]** `NOT_PASSED`, hồ sơ kỹ năng **không** đổi.

---

### BF-03 — Thiết lập dự án, Scope, Milestone & Task (PM)

Dùng **PRJ-003** (đang trống) cho phần tạo mới, **PRJ-001** cho phần kiểm tra hiển thị.

Đăng nhập `pm1`.

1. **Danh sách dự án** → **[R]** chỉ thấy PRJ-001 và PRJ-003. **[N]** Không thấy PRJ-002 (của PM 2).
2. Mở PRJ-003 → tạo **Scope**: `Đăng nhập SSO` / in-scope = có → **[R]** lưu, `status` hiển thị `IN_SCOPE`.
3. Tạo scope thứ 2 với in-scope = không → **[R]** `status` = `OUT_OF_SCOPE` (giá trị này do backend suy ra từ `in_scope`, không nhập tay).
4. **[N]** Tạo scope bỏ trống mô tả → báo lỗi validate.
5. Tạo **Milestone**: `GĐ1` từ 01/09/2026 đến 31/10/2026 → **[R]** lưu, trạng thái mặc định `PENDING`.
6. **[N]** Tạo milestone có ngày kết thúc **trước** ngày bắt đầu → **[R]** bị chặn (CHECK `chk_milestone_dates`), thông báo lỗi rõ ràng.
7. **[N]** Tạo milestone nằm **ngoài** khoảng thời gian dự án (01/08/2026–28/02/2027), ví dụ 01/01/2028 → **[R]** hiện cảnh báo theo PRD.
8. Sửa milestone `GĐ1` → đổi trạng thái sang `IN_PROGRESS` → **[R]** cập nhật.
9. **[R]** Milestone **không có nút Xoá** (BR-02: chỉ tạo/xem/sửa, huỷ bằng trạng thái `CANCELLED`). Xác nhận UI đúng như vậy.
10. Mở PRJ-001 → **[R]** thấy 3 milestone (COMPLETED / IN_PROGRESS / PENDING) và 3 scope.
11. Tạo **Task** trong PRJ-003, gán milestone `GĐ1`, chưa gán nhân sự → **[R]** tạo thành công, trạng thái `PENDING`.
12. **[R] Quan trọng:** ở màn **Task Management**, cột **Trạng thái** phải là **thẻ hiển thị (tag) tĩnh**, KHÔNG còn dropdown cho PM tự sửa. Trạng thái chỉ đổi qua hành động của Staff/PM trong luồng duyệt.
13. Mở dropdown **Gán nhân sự** cho task #7 (PRJ-001) → **[R]** chỉ hiện **Staff 1, Staff 2, Staff 3** (những người có allocation từ request đã duyệt). **[N]** Không hiện Staff 4–9, không hiện TL, không hiện PM.
14. Mở dropdown **Gán nhân sự** cho task trong **PRJ-003** → **[R]** dropdown **rỗng** (chưa có allocation nào) — đây là hành vi đúng, không phải lỗi.

---

### BF-04 — Duyệt yêu cầu nguồn lực & Gán nhân sự (PM → TL → PM)

Đây là luồng quan trọng nhất. Dùng **request #4 (PENDING, PRJ-001)**.

**Phần A — PM gửi yêu cầu**

1. `pm1` → **Yêu cầu nguồn lực** → **[R]** thấy 5 yêu cầu của mình (#1,2,3,4,8). **[N]** Không thấy #5,#6,#7 của PM 2.
2. Tạo yêu cầu mới cho PRJ-001: vị trí `DEV`, level `Junior`, số lượng **2**, effort 50%, 01/06/2026–30/09/2026.
   → **[R]** Hệ thống tách thành **2 yêu cầu riêng, mỗi yêu cầu `quantity = 1`** (BR: 1 request = 1 người). Kiểm tra DB: 2 dòng mới trong `allocation_request`.
3. **[N]** Nhập effort = 0 hoặc 120 → bị chặn (`chk_ar_effort`: >0 và ≤100).
4. **[N]** Nhập ngày kết thúc trước ngày bắt đầu → bị chặn (`chk_ar_dates`).

**Phần B — TL duyệt & đề cử nhân sự**

5. `tl2` (Team Lead 2 – QA) → **Yêu cầu chờ duyệt** → **[R]** thấy request #4 (vị trí QA).
6. Mở dropdown chọn nhân sự → **[R]** chỉ hiện **Staff 4, Staff 5, Staff 6** — tức là **STAFF thuộc team của chính TL 2**.
   **[N]** Không hiện Staff 1/2/3 (team TL 1), không hiện Staff 7/8/9 (team TL 3), không hiện chính Team Lead 2 (role TEAM_LEAD, không phải STAFF).
7. Chọn `Staff 6`, ghi review note, gửi lên PM → **[R]** request #4 chuyển trạng thái (`REVIEWED`/`ALLOCATED` tuỳ luồng), `reviewed_by_tl_id` = 8, `requested_staff_id` = 15.
8. `tl3` đăng nhập → **[R]** thấy request #7, dropdown chỉ hiện **Staff 7, 8, 9**.
9. **[N]** `tl1` mở request #4 → **[R]** không được phép chọn người của team khác; nếu UI cho mở thì dropdown phải rỗng.

**Phần C — PM chốt & task nhận nhân sự**

10. `pm1` → mở request #4 đã được TL đề cử → **Duyệt** → **[R]** sinh 1 dòng `allocation` với `allocation_request_id` khác NULL, status `Confirmed`/`Active`, request chuyển `ALLOCATED`.
11. `pm1` → **Task Management** PRJ-001 → mở dropdown gán nhân sự → **[R]** giờ **Staff 6 đã xuất hiện** trong danh sách (bên cạnh Staff 1/2/3).
12. Gán task #7 cho `Staff 6` → **[R]** cột "Người được giao" hiển thị **Staff 6**, trạng thái vẫn `PENDING` (**không** tự nhảy sang "đã nhận" — đó là lỗi cũ đã sửa).
13. **[N]** `pm2` thử mở/duyệt request #4 → **[R]** bị từ chối 403.

---

### BF-05 — Xử lý & giải quyết Conflict (TL → RM)

Dữ liệu sẵn: conflict #1 `DETECTED` (Staff 3 vượt 120%), #2 `ANALYSING` (Staff 1 trùng lịch); request #8 đang `CONFLICTED`.

1. `tl1` → mở request #8 → chọn **Báo conflict** với lý do quá tải → **[R]** tạo 1 conflict mới trạng thái `DETECTED`, gắn với request #8.
2. **Test tự phát hiện quá tải:** `pm1` tạo request mới cho Staff 3 với effort **70%** (Staff 3 đang 40%) → `tl1` đề cử Staff 3 → **[R]** hệ thống cảnh báo vượt 100% và/hoặc tạo conflict `OVER_ALLOCATION`.
3. `rm` → **Quản lý Conflict** → **[R]** thấy cả 2 conflict seed + conflict mới tạo.
4. Mở conflict #1 → nhập phân tích, chuyển `ANALYSING` → **[R]** cập nhật `rm_analysis`.
5. Đề xuất phương án (`REALLOCATE` / `HIRE` / `RESCHEDULE`) → thu thập vote từ TL/PM → **[R]** trạng thái đi qua `RESOLVING`.
6. Chốt phương án → **[R]** trạng thái `UPDATED` rồi `CLOSED`; nếu chọn `REALLOCATE` thì allocation liên quan phải được cập nhật/huỷ tương ứng.
7. **[N]** `tl1` thử đóng conflict → **[R]** 403 (chỉ RM/Director có quyền chốt).

---

### BF-06 — Leo thang Conflict & Quyết định của Director (RM → Director)

1. `rm` mở conflict #2 → chọn **Escalate lên Director** kèm phương án đề xuất → **[R]** trạng thái `RAISING`, sinh bản ghi `escalation_case`.
2. `director` → **Conflict cần quyết định** → **[R]** thấy conflict #2.
3. Director nhập quyết định + lý do → **[R]** trạng thái `DECIDED`, có `director_id`, `director_decision`, `decided_at`.
4. `rm` cập nhật kết quả theo quyết định → **[R]** `UPDATED` → `CLOSED`.
5. **[N]** Director bấm quyết định mà **bỏ trống lý do** → **[R]** bị chặn, yêu cầu nhập.
6. **[N]** `pm1` truy cập màn Director → **[R]** 403.

---

### BF-07 — Task / Timesheet: nộp & duyệt (Staff ↔ PM)

> Theo yêu cầu đã chốt: **TL chỉ đề cử nhân sự**; **task nộp về PM**, PM là người duyệt.

**Luồng thuận (happy path)**

1. `staff1` → **Task của tôi** → **[R]** thấy task #1 (PENDING) và #2 (RECEIVED). **[N]** Không thấy task của Staff khác.
2. Bấm **Nhận task** ở task #1 → **[R]** trạng thái `PENDING` → `RECEIVED`, nút "Nhận" biến mất.
3. Bấm **Nộp** ở task #2 → **[R]** `RECEIVED` → `SUBMITTED`, `review_note` bị xoá trắng.
4. `pm1` → **Duyệt task nộp về** → tab **Chờ duyệt** → **[R]** thấy task #2 và #3 (đều SUBMITTED, thuộc dự án PM 1 sở hữu). **[N]** Không thấy task #8 của PRJ-002.
5. Bấm **Duyệt** ở task #3 → **[R]** `SUBMITTED` → `FULFILLED`, task nhảy sang tab **Đã duyệt**.
6. `staff2` → **[R]** task #3 hiển thị "Hoàn thành", không còn nút thao tác.

**Luồng từ chối**

7. `pm1` bấm **Từ chối** ở task #2 → **[N]** bỏ trống lý do → **[R]** bị chặn ("Nhập lý do"). Nhập lý do (≤ 500 ký tự) → **[R]** `SUBMITTED` → `REQUESTING`, `review_note` lưu lý do, task sang tab **Đã trả lại**.
8. `staff1` → **[R]** task #2 hiện trạng thái "Yêu cầu chỉnh sửa" kèm **lý do** PM ghi; có nút **Nộp lại**.
9. Bấm **Nộp lại** → **[R]** `REQUESTING` → `SUBMITTED`, `review_note` được xoá.
10. Kiểm tra task #4 (seed sẵn ở `REQUESTING`) với `staff2` → **[R]** hiện lý do "Chưa validate trường hợp effort vượt 100%…" và cho nộp lại.

**Ca âm & phân quyền**

11. **[N]** `pm2` gọi duyệt task #3 (của PM 1) → **[R]** 403.
12. **[N]** PM bấm duyệt task đang ở `PENDING`/`RECEIVED` (không phải `SUBMITTED`) → **[R]** 409, không đổi trạng thái.
13. **[N]** `staff3` bấm nhận task #1 (của Staff 1) → **[R]** bị chặn.
14. **[N]** Task #5 đang `FULFILLED` → **[R]** không có hành động nào khả dụng.
15. **Đồng bộ Azure:** nếu dự án chưa gắn `azure_project_key`, mọi thao tác trên vẫn **thành công bình thường**, chỉ `azure_sync_status` giữ `NOT_SYNCED`/`FAILED` (GBR-08: lỗi đồng bộ **không được** chặn luồng PRMS). Gắn key sai vào PRJ-001 rồi duyệt 1 task → **[R]** duyệt vẫn thành công, `azure_sync_status` = `FAILED`, có log lỗi, **không** rollback.

**Timesheet giờ công** (nếu màn hình đang bật)

16. `staff1` log 8 giờ cho task #2 ngày trong khoảng dự án → **[R]** tạo bản ghi `SUBMITTED`.
17. **[N]** Log số giờ âm → bị chặn (`chk_ts_hours`).
18. **[N]** Log cho task mình không được giao → bị từ chối.

---

### BF-08 — Duyệt yêu cầu tuyển dụng (RM → Director → HR)

Dữ liệu sẵn: hiring_request #1 `PENDING` (1 Dev Lead), #2 `APPROVED` (2 QA Middle).

1. `rm` → **Yêu cầu tuyển dụng** → **[R]** thấy 2 yêu cầu.
2. Tạo yêu cầu mới: vị trí `QA`, level `Senior`, số lượng 1, lý do → **[R]** tạo thành công, `PENDING`.
3. **[N]** Số lượng = 0 → bị chặn (`chk_hrq_quantity > 0`). **[N]** Bỏ trống vị trí → báo lỗi validate.
4. `director` → **[R]** thấy #1 và yêu cầu vừa tạo ở danh sách chờ duyệt.
5. **Duyệt** #1 kèm lý do → **[R]** `APPROVED`, có `approved_by_director_id` = 2, `decided_at`.
6. **Từ chối** yêu cầu vừa tạo kèm lý do → **[R]** `REJECTED`, `decision_reason` lưu đúng.
7. `hr` → **[R]** nhìn thấy các yêu cầu `APPROVED` (#1, #2) để triển khai tuyển; cập nhật sang `FULFILLED` sau khi tuyển xong.
8. **[N]** `pm1` mở màn tuyển dụng → 403.

---

### BF-09 — Báo cáo nguồn lực định kỳ

1. `rm` → **Báo cáo** → tạo báo cáo loại `WEEKLY`, gắn PRJ-001 → **[R]** lưu ở trạng thái `DRAFT`.
2. **[N]** Bấm gửi mà **chưa chọn loại báo cáo** → **[R]** bị chặn, nhắc chọn loại.
3. Gửi báo cáo, chọn người nhận `Director 1` → **[R]** trạng thái `SENT`, có `sent_at`, xuất hiện trong `report_recipient`.
4. `director` → **[R]** thấy báo cáo trong hộp nhận, mở ra → trạng thái người nhận chuyển `RECEIVED`.
5. **[N]** `staff1` truy cập báo cáo không thuộc phạm vi của mình → **[R]** 403 / không thấy trong danh sách.
6. `admin` → **[R]** xem được toàn bộ danh mục và báo cáo hệ thống.

---

### BF-10 — Xử lý đơn nghỉ phép

Dữ liệu sẵn: #1 Staff 1 PENDING, #2 Staff 4 ACCEPTED, #3 Staff 7 REJECTED (có lý do), #4 Staff 2 PENDING.

1. `staff1` → **Nghỉ phép** → **[R]** thấy đơn #1 đang chờ duyệt.
2. Tạo đơn mới 01/10/2026–03/10/2026, lý do → **[R]** tạo thành công, `PENDING`.
3. **[N]** Ngày kết thúc **trước** ngày bắt đầu → **[R]** bị chặn (`chk_leave_dates`), báo lỗi trên form.
4. **[N]** Tạo đơn trùng khoảng với đơn đã được duyệt của cùng người → **[R]** hiện cảnh báo trùng lịch.
5. `rm` (hoặc TL/HR tuỳ phân quyền màn hình) → **Duyệt nghỉ phép** → **[R]** thấy các đơn `PENDING` (#1, #4 + đơn mới).
6. **Duyệt** đơn #1 → **[R]** `ACCEPTED`, có `reviewed_at`, `reviewer_id`.
7. **Từ chối** đơn #4: **[N]** bỏ trống lý do → **[R]** bị chặn; nhập lý do → **[R]** `REJECTED`, `reject_reason` lưu đúng.
8. `staff1` → **[R]** thấy kết quả duyệt của mình; đơn `REJECTED` hiển thị lý do.
9. `staff1` **Huỷ** đơn còn `PENDING` của mình → **[R]** `CANCELLED`.
10. **[N]** `staff2` xem/huỷ đơn của `staff1` → **[R]** bị chặn.

---

## 4. Ma trận phân quyền cần kiểm tra chéo

Đăng nhập từng role, thử mở URL của role khác — kỳ vọng **403 / redirect**, không phải màn hình trắng hay lỗi 500.

| Màn hình | admin | director | hr | rm | pm1/pm2 | tl1–3 | staff1–9 |
|---|:--:|:--:|:--:|:--:|:--:|:--:|:--:|
| Danh mục hệ thống | ✅ | — | — | — | — | — | — |
| Quản lý nhân sự | ✅ | 👁 | ✅ | 👁 | — | — | — |
| Resource Pool | — | 👁 | — | ✅ | 👁 | 👁 (team) | — |
| Dự án / Scope / Milestone | — | 👁 | — | 👁 | ✅ (của mình) | 👁 | 👁 |
| Task Management | — | — | — | — | ✅ (của mình) | — | — |
| Duyệt task nộp về | — | — | — | — | ✅ | — | — |
| Task của tôi | — | — | — | — | — | — | ✅ |
| Yêu cầu nguồn lực | — | 👁 | — | ✅ | ✅ (gửi) | ✅ (duyệt, team mình) | — |
| Conflict | — | ✅ (quyết định) | — | ✅ | 👁 | ✅ (báo) | — |
| Tuyển dụng | — | ✅ (duyệt) | 👁 | ✅ (gửi) | — | — | — |
| Nghỉ phép | — | — | 👁 | ✅ (duyệt) | — | 👁 | ✅ (gửi) |
| Kỹ năng | — | — | ✅ (chốt) | — | — | ✅ (đánh giá) | ✅ (gửi) |
| Báo cáo | ✅ | 👁 | ✅ | ✅ | ✅ | ✅ | — |

✅ = toàn quyền · 👁 = chỉ xem · — = không truy cập

---

## 5. Các "bẫy" đã biết — nếu gặp thì KHÔNG phải lỗi seed

1. **Dropdown "Gán nhân sự" rỗng** → dự án đó chưa có `allocation` nào có `allocation_request_id` khác NULL và status `Confirmed`/`Active`. PRJ-003 cố tình để trống.
2. **Trạng thái allocation phải viết hoa chữ đầu** (`Confirmed`, `Active`). Repository có 2 kiểu truy vấn: một kiểu bọc `UPPER(...)`, một kiểu so sánh trực tiếp chuỗi `'Confirmed','Active'`. Seed dùng dạng chữ hoa đầu để thoả cả hai. Nếu bạn tự thêm dòng `allocation` bằng `'ACTIVE'` toàn hoa, một số màn hình có thể không thấy.
3. **404 `No static resource api/pm/timesheet-tasks`** → không phải lỗi code, là **build cũ**. Dừng app trước, rồi `gradlew.bat clean build -x test`. Kiểm tra log khởi động có dòng `{GET /api/pm/timesheet-tasks}`.
4. **Lỗi hiện 2 lần liên tiếp trong log** (`exec-6` và `exec-2`) → React StrictMode double-render ở chế độ dev, vô hại, không xuất hiện trong bản build production.
5. **`npm run build` lỗi import** → do file `TimesheetApprovalPage.jsx` mồ côi chưa xoá (mục 0.3).
6. **Danh sách "Task chờ duyệt" của TL không lọc theo team** — schema hiện không có cột định tuyến, đây là hạn chế đã biết, không phải lỗi seed.

---

## 6. Cách seed lại nhanh

Chạy lại `PRMS_Seed_Data_V2.sql` bất cứ lúc nào — script luôn xoá sạch trước rồi seed lại từ đầu, ID luôn ổn định (staff 1–18, project 1–3, task 1–10). Không cần drop/create lại database.
