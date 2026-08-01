# CLAUDE.md

Behavioral guidelines to reduce common LLM coding mistakes, merged with
project-specific context for **PRMS (Project Resource Management System)**.

**Tradeoff:** These guidelines bias toward caution over speed. For trivial
tasks, use judgment.

---

## PART A — WORKING STYLE (apply to every task in this project)

### 1. Think Before Coding
**Don't assume. Don't hide confusion. Surface tradeoffs.**

Before implementing:
- State your assumptions explicitly. If uncertain, ask.
- If multiple interpretations exist, present them — don't pick silently.
- If a simpler approach exists, say so. Push back when warranted.
- If something is unclear, stop. Name what's confusing. Ask.

### 2. Simplicity First
**Minimum code that solves the problem. Nothing speculative.**
- No features beyond what was asked.
- No abstractions for single-use code.
- No "flexibility" or "configurability" that wasn't requested.
- No error handling for impossible scenarios.
- If you write 200 lines and it could be 50, rewrite it.

Ask yourself: "Would a senior engineer say this is overcomplicated?" If yes,
simplify.

### 3. Surgical Changes
**Touch only what you must. Clean up only your own mess.**

When editing existing code:
- Don't "improve" adjacent code, comments, or formatting.
- Don't refactor things that aren't broken.
- Match existing style, even if you'd do it differently.
- If you notice unrelated dead code, mention it — don't delete it.

When your changes create orphans:
- Remove imports/variables/functions that YOUR changes made unused.
- Don't remove pre-existing dead code unless asked.

The test: Every changed line should trace directly to the user's request.

### 4. Goal-Driven Execution
**Define success criteria. Loop until verified.**

Transform tasks into verifiable goals:
- "Add validation" → "Write tests for invalid inputs, then make them pass"
- "Fix the bug" → "Write a test that reproduces it, then make it pass"
- "Refactor X" → "Ensure tests pass before and after"

For multi-step tasks, state a brief plan:
```
1. [Step] → verify: [check]
2. [Step] → verify: [check]
3. [Step] → verify: [check]
```

Strong success criteria let you loop independently. Weak criteria ("make it
work") require constant clarification.

**These guidelines are working if:** fewer unnecessary changes in diffs,
fewer rewrites due to overcomplication, and clarifying questions come before
implementation rather than after mistakes.

---

## PART B — PROJECT CONTEXT: PRMS

Stack: Backend Spring Boot 4 / Java 21 / SQL Server (`PRMS_DB`), Frontend
React/Vite/Ant Design. 7 role: Admin, Director, HR, Resource Manager (RM),
Project Manager (PM), Team Lead (TL), Staff.

**Tiếng Việt / Unicode (fix 2026-07-22):** cột text tiếng Việt phải là `NVARCHAR`.
Cách fix DUY NHẤT & đúng: chạy `db/migration/fix_vietnamese_nvarchar.sql` để đổi
các cột text sang NVARCHAR. **KHÔNG đụng entity, KHÔNG @Nationalized, KHÔNG bật
use_nationalized_character_data** — cả hai đều ép Hibernate đọc bằng getNString và
crash "conversion from varchar to NCHAR" trên các cột varchar còn lại (username,
role.name...). Lý do script là đủ: mapping String→varchar mặc định đọc bằng
getString chạy tốt cả trên cột nvarchar; MS JDBC gửi tham số dạng Unicode
(sendStringParametersAsUnicode=true mặc định) nên GHI vào cột NVARCHAR ra đúng
tiếng Việt. Hibernate ddl-auto=update KHÔNG tự revert các cột `@Column(length=n)`
thường (đã kiểm chứng qua log — nó bỏ qua các cột này). Khi thêm bảng/cột text mới
tiếng Việt: đặt `columnDefinition = "NVARCHAR(n)"` trong @Column (hoặc bổ sung vào
script), KHÔNG dùng @Nationalized. Dữ liệu cũ đã lưu "?" thì mất, phải nhập lại.

**Docs = nguồn chân lý (source of truth).** Mọi lần code lệch với UCS/FDS/PRD
đều phải được coi là sai lệch cần xử lý — trừ khi có bằng chứng rõ ràng docs
bị lỗi (đã có vài trường hợp xác nhận, xem mục D).

Trước khi sửa bất kỳ SCR/UC nào: đọc đúng phần UCS + FDS liên quan, đối
chiếu với code hiện tại theo Part A (Think Before Coding), rồi mới sửa.

---

## PART C — TRẠNG THÁI HIỆN TẠI (đã audit, tính đến phiên làm việc gần nhất)

Đây là kết quả audit thật đã xác minh bằng code — dùng làm baseline, KHÔNG
audit lại từ đầu, chỉ verify nhanh nếu nghi ngờ đã thay đổi.

### C.1 Đã hoàn thiện & đúng docs (không cần đụng vào)
SCR-01, 02, 08(FE), 10, 12, 15, 17, 18, 21, 24, 25, 26, 31, 32, 33, 34(tồn
tại, nội dung FDS gốc bị lỗi không đối chiếu chi tiết được), 36 (đúng ở chỗ
xác nhận CHƯA làm), 43, 44, 45, 46, 50, 51, 52, 54.

### C.2 Bug cụ thể, effort thấp — sửa ngay không cần hỏi
- **SCR-16 (Update Staff Dialog):** ✅ **Done (2026-07-22).**
  `HREmployeesPage.jsx` — đã thêm `.filter((l) => l.active !== false)` vào
  `setJobLevels`, đồng nhất với `jobPositions`/`skillsets`.

### C.3 Chưa làm hoàn toàn (không có UI, không có logic)
- **SCR-29 — Planning List (Milestone + Scope):** ✅ **Done (2026-07-22).**
  Xây mới từ đầu. BE: entity `Milestone` (bảng `milestone`) + `ProjectScope`
  (bảng `project_scope`) — additive, ddl-auto tự tạo, kèm DDL tay
  `db/migration/V2__planning_milestone_scope.sql`; `PlanningController`
  (`/api/pm/planning`: GET/POST/PUT cho milestones + scope-items) +
  `PlanningService` (PM sửa dự án mình, Director GET read-only mọi dự án).
  UC-21 BR-02 (không xoá → status CANCELLED) và UC-22 BR-01 (bắt buộc
  In/Out-of-Scope) đã áp. FE: `features/shared/pages/ProjectPlanningPage.jsx`
  (component dùng chung 2 bảng milestone+scope) + wrapper `PMPlanningPage`
  (CRUD) / `DirectorPlanningPage` (readOnly), route `/pm/planning` +
  `/director/planning`, menu 2 role. **Gap docs↔code cố ý bỏ:** UC-21 BR-01
  "milestone target date phải nằm trong khoảng ngày dự án" KHÔNG enforce
  được vì bảng `project` không có start/end date (chỉ name/status/owner) —
  thêm ngày cho Project thuộc SCR-27 (Done, ngoài phạm vi). Target date vẫn
  bắt buộc, chỉ bỏ range check. Muốn áp BR-01 → cần bổ sung Project dates trước.
- **SCR-36 — Vote Dialog:** ✅ **Done (2026-07-22, chốt: xây vote thật).**
  Trước đây `Vote`/`ResolveWay` là bảng chết. Nay: `Vote` entity gắn thêm
  `proposal_id` (ddl-auto tự thêm cột — bảng vote trống nên an toàn) → vote
  bầu Approve/Reject trên TỪNG `resolution_proposal`, có tally. BE:
  `ConflictService.castVote` (chặn vote 2 lần/proposal, khoá khi
  Resolved/Escalated/Closed) + `ensureResolveWay` (set cột `resolve_way_id`
  NOT NULL sẵn có = resolve_way ứng Resolution Type, lazily seed dictionary —
  KHỎI sửa schema); `ProposalDto` thêm approveCount/rejectCount/voteCount/
  myVote. Endpoint mới `POST /api/conflicts/proposals/{proposalId}/vote`
  [RM/PM/TL/DIRECTOR]; nới quyền `POST /api/conflicts/{id}/proposals`
  (Propose) cho 4 role. "Raise to Director" tái dùng escalation RM có sẵn.
  FE: `features/shared/pages/ResolveWaysPage.jsx` (SCR-35 list + SCR-36 dialog
  Propose/Vote/Escalate). **Lưu ý:** luồng cũ `respond` (PM/TL Accept/Reject
  set response_status) VẪN giữ, song song cơ chế vote mới — 2 cơ chế cùng tồn
  tại, không xoá để không phá ConflictCasesPage/PMConflictPage.
- **SCR-40/41 — Create/Update Report:** ✅ **Done (2026-07-22, phạm vi RM).**
  BE bổ sung `PUT /api/reports/{id}` (SCR-41: chỉ chủ report, chỉ khi PENDING;
  `ReportDto` thêm `senderStaffId`/`projectId`). FE: service dùng chung
  `features/shared/services/reportService.js`; form Create/Update đã nối vào
  `ReportsPage.jsx` (RM) — nút "Tạo báo cáo" + nút "Sửa" trên report của
  chính mình còn PENDING. **Giới hạn:** TL và PM được phép tạo/sửa theo FDS
  nhưng CHƯA có trang Report List (thuộc SCR-39/42, phiên khác) nên chưa có
  UI cho 2 role đó; HR cũng chưa có trang list `/api/reports` (HRReportsPage
  hiện tại là FT-57 on-demand HR report, module khác).
  **Cập nhật 2026-07-22:** đã bổ sung **HR Report List** (`HRReportListPage`
  = wrapper `RoleReportsPage`, route `/hr/report-list` + menu) — HR nay có
  trang list/create/update/detail đúng SCR-39/42. TL & PM đã có từ trước.
  Chỉ còn thiếu trang list cho TL/PM/HR là ĐỦ 5 actor của SCR-39.
- **SCR-53 — System Config (cấu hình Azure DevOps):** ✅ **Done (2026-07-22,
  code thật — trước đó Excel ghi "Done" giả).** BE: entity `SystemConfig`
  (bảng `system_config`, Hibernate ddl-auto tự tạo) + `SystemConfigController`
  (`/api/admin/system-config`: GET/PUT config, POST /test, POST /sync,
  GET /synced-items, /project-mappings — Admin only); `AzureDevOpsClient` giờ
  ưu tiên config DB, fallback properties; PAT KHÔNG bao giờ trả plaintext
  (chỉ mask ••••+4 ký tự cuối). FE: `SystemConfigPage.jsx` (Admin) — form
  config, Test Connection, sync status cards, project mapping, synced data
  table, Manual Sync. ❗ Còn tồn đọng hạ tầng: PAT thật đang hard-code làm
  default trong `application.properties` (committed vào git) — cần revoke
  token + chuyển sang biến môi trường/secret manager (việc infra, ngoài code).
- **SCR-06/07 — Account List / Edit Account Dialog:** ✅ **Done (2026-07-22).**
  BE mới: `AccountController` (`/api/admin/accounts`: GET list, PUT /{id} đổi
  role, PATCH /{id}/lock, /{id}/reset-password, /{id}/toggle-active — Admin
  only) + `AccountAdminService` với BR theo FDS: không tự khoá/vô hiệu hoá
  chính mình, không gỡ Admin ACTIVE cuối cùng, deactivate cascade huỷ
  assignment tương lai. Unlock giữ nguyên `PATCH /api/auth/accounts/{id}/unlock`
  (JOB-01 auto-unlock 15'). FE: `userService.js` mới + `UserManagementPage.jsx`
  thay mock bằng API thật. Lưu ý theo FDS/WBS: KHÔNG có nút "Thêm user"
  (SCR-06 chỉ R, SCR-07 chỉ U — tài khoản sinh từ luồng HR tạo staff);
  reset password trả mật khẩu tạm một lần (chưa có hạ tầng email gửi link).

### C.4 Sai actor / kiến trúc — CẦN CHỐT NGHIỆP VỤ TRƯỚC KHI SỬA CODE
- **SCR-47/48/49 — Allocation Request:** Docs quy định **PM tạo yêu cầu, TL
  đề xuất ứng viên**. Code thật: `AllocationController` và
  `ResourceRequestController` đều khoá `@PreAuthorize("hasRole('RESOURCE_MANAGER')")`
  — PM và TL không có quyền truy cập ở bất kỳ đâu. Toàn bộ luồng bị thiết kế
  lại RM-centric. **Không tự ý sửa** — cần họp chốt: giữ RM-centric (và sửa
  lại docs cho khớp), hay xây lại đúng PM→TL như docs.
- **SCR-09 — Result Review Skill:** Backend (`SkillRequestService.decide()`)
  và FE (`HRSkillRequestsPage.jsx`) đều đồng thuận cho phép HR quyết định cả
  khi status `PENDING` — bỏ qua bước TL đánh giá (`REVIEWED`) mà docs yêu cầu
  là điều kiện bắt buộc. **Cần chốt nghiệp vụ**: có được phép bypass hay
  không, trước khi sửa `decidable` logic.
- **SCR-35 — Resolve Way List:** ✅ **Done (2026-07-22, chốt: mở quyền).**
  Trang Resolve Way dùng chung `ResolveWaysPage.jsx` mở cho TL/RM/PM/Director
  (route `/{role}/resolve-ways` + menu 4 role); action gate theo FDS: Propose/
  Vote cho cả 4 (khi InReview), "Raise to Director" chỉ RM (InReview + vote
  chưa đồng thuận). Vote tally hiển thị per phương án (xem SCR-36). BE `GET
  /api/conflicts/{id}` (detail, chứa proposals+tally) vốn đã mở cho 5 role.
- **SCR-03/05 — Leave Request "scoped to RM's team":** Docs dùng khái niệm
  "RM's team" nhưng data model không có team gắn với RM (chỉk TL có
  `team_id`). Backend hiện trả toàn bộ tổ chức cho RM. Cần hỏi BA làm rõ ý
  định trước khi thêm logic lọc.

### C.5 Thiếu actor (module tồn tại nhưng thiếu 1+ role được docs yêu cầu)
- **SCR-27/28 — Project List / Task List:** ✅ **Done (2026-07-22).**
  Director đã xem được read-only toàn bộ: BE mở GET `/api/pm/projects` +
  `/api/pm/tasks` cho DIRECTOR (method-level @PreAuthorize; service phân
  nhánh — Director thấy tất cả, PM giữ nguyên chỉ thấy của mình); FE thêm
  `DirectorProjectsPage.jsx` + `DirectorTasksPage.jsx` (không có nút
  tạo/sửa/xoá), route `/director/projects` + `/director/tasks`, menu trong
  `MainLayout.jsx`, service qua `directorService.js`.
- **SCR-30 — Task Assigning:** ✅ **Done (2026-07-22).** Đã thêm Select
  "Người được giao" (`assignedStaffId`) vào modal Create/Update Task của
  `PMTasksPage.jsx`. PM lấy danh sách nhân sự qua endpoint rút gọn
  `GET /api/hr/staff/options` (StaffOptionDto chỉ có id + fullName, lọc sẵn
  staff ACTIVE ở BE — KHÔNG dùng chung StaffMemberDto đầy đủ của HR vì DTO
  đó lộ email/phone/hợp đồng/ngày vào-ra; quyền PM trên `GET /api/hr/staff`
  đầy đủ đã được thu hồi lại). Unassign hoạt động: `UpdateTaskRequest` phân
  biệt field vắng mặt vs `assignedStaffId: null` tường minh (flag
  `assignedStaffIdPresent` set trong setter, Jackson chỉ gọi setter khi field
  có mặt); FE gửi `null` tường minh khi PM clear ô chọn. Giới hạn còn lại
  (để phiên riêng): chưa có API lọc nhân sự theo Assignment hợp lệ trên
  project — dropdown hiện show tất cả staff active.
- **SCR-39/42 — Report List/Detail cho TL & PM:** ✅ **Done (2026-07-22).**
  FE: `features/shared/pages/RoleReportsPage.jsx` (component dùng chung,
  pattern TLConflictPage→PMConflictPage) + wrapper `TLReportsPage.jsx` /
  `PMReportsPage.jsx`, route `/tl/reports` + `/pm/reports`, menu tương ứng;
  List + Detail modal + form Create/Update (SCR-40/41) tích hợp sẵn.
  BE: `ReportService.list()/detail()` giờ lọc data scope theo FDS —
  TL = report của team mình (+ của chính mình), PM = report thuộc dự án
  mình sở hữu (+ của chính mình), RM/HR/Director = toàn trung tâm; detail
  ngoài scope trả 403. **Gap còn lại:** HR có trong Who-can-see của FDS
  nhưng chưa có trang list `/api/reports` (HRReportsPage hiện tại là FT-57
  on-demand report, module khác) — sheet thống kê chỉ yêu cầu TL & PM.

### C.6 Excel tracking (Report_2_1_Project_Tracking.xlsx, sheet WBS) bị lỗi thời
Nhiều dòng ghi "None/Doing" trong khi code thực tế đã Done (SCR-08 BE,
SCR-13, 14, 19, 20, 22, 23, 25(FE), 26(FE), 31, 38(Dashboard — đã xong 7/7
role!), 42, 43, 51, 52, 54...). Việc đầu tiên của Iter 1 là **cập nhật lại
Excel đúng thực trạng** trước khi lập kế hoạch tiếp — nếu không, kế hoạch
Iter 2/3 sẽ dựa trên số liệu sai.

---

## PART D — LỖI RIÊNG CỦA TÀI LIỆU (không phải lỗi code, không tự sửa code)
- **UC-43 (UCS):** Tiêu đề "Create Conflict" nhưng nội dung bên trong là
  "Create Report Type" — lỗi copy-paste khi soạn UCS. Cần BA sửa lại tiêu
  đề, không phải việc của dev.
- **SCR-31/32/33 và SCR-34 (FDS):** Nội dung bảng trong file docx bị lặp/hỏng
  (SCR-31 lặp lại 9 lần, SCR-34 hiển thị nhầm nội dung Project Type). Cần
  bản FDS gốc sửa lại trước khi đối chiếu chi tiết business rule của các SCR
  này.

---

## PART E — KẾ HOẠCH ITERATION ĐỀ XUẤT (2 tuần/iter)

Không chia theo thứ tự SCR-01→54. Ưu tiên theo: rủi ro báo cáo sai → quyết
định nghiệp vụ cần chốt sớm → phụ thuộc kỹ thuật → effort/giá trị.

### Iter 1 — "Dọn nợ + Chốt quyết định nghiệp vụ"
1. Họp chốt nghiệp vụ đầu iter (bắt buộc trước khi code Iter 2):
   - Allocation Request: RM-centric hay PM/TL như docs gốc?
   - Skill Request: HR có được bypass TL không?
   - Leave Request: "RM's team" nghĩa là gì?
2. SCR-53 System Config — vá lỗ hổng báo cáo Done giả, làm thật hoặc báo cáo
   lại đúng trạng thái.
3. SCR-16 — fix bug filter active (effort thấp, làm ngay).
4. SCR-06/07 — thay mock bằng API thật.
5. Cập nhật lại toàn bộ Excel WBS theo đúng thực trạng.

### Iter 2 — "Sửa đúng theo quyết định đã chốt + vá gap actor"
1. SCR-47/48/49 — build lại đúng theo quyết định đã chốt ở Iter 1.
2. SCR-30 — thêm field gán nhân sự vào Task modal.
3. SCR-27/28 — thêm Director xem Project/Task (read-only).
4. SCR-09 — áp dụng quyết định bypass HR/TL đã chốt.

### Iter 3 — "Hoàn thiện module còn thiếu hẳn"
1. SCR-39/40/41/42 — Report cho TL & PM (List + Create + Update).
2. SCR-29 — Planning List (Milestone/Scope), xây từ đầu. **Cân nhắc tách
   thành Iter 4 riêng (buffer) nếu team nhỏ** — đây là hạng mục nặng nhất,
   không nên nhồi chung với Report trong cùng 2 tuần.
3. SCR-35/36 — Resolve Way / Vote, theo quyết định: implement thật hoặc dọn
   bảng chết khỏi schema.

**Nguyên tắc xuyên suốt mọi iter:** việc "xây mới hoàn toàn" (Planning) nên
nằm cuối lộ trình, không nằm cùng iter với các module khách hàng nhìn thấy
nhiều (Dashboard, Report) — nếu trễ tiến độ, thà cắt scope Planning còn hơn
cắt Report/Dashboard.

---

## PART F — QUY TẮC KHI COWORK LÀM VIỆC TRÊN REPO NÀY
- Luôn đối chiếu 3 chiều: **Docs (UCS/FDS) ↔ Backend ↔ Frontend** trước khi
  kết luận một SCR/UC là "xong".
- "Có trang UI" không đồng nghĩa "đúng docs" — phải đọc kỹ Display
  Condition/Business Rule trong FDS và Precondition/Alternative Flow trong
  UCS, không chỉ check sự tồn tại của route.
- Khi phát hiện sai lệch thuộc nhóm C.4 (actor/kiến trúc), **dừng lại, hỏi
  người dùng**, không tự ý chọn hướng sửa.
- Khi phát hiện bug nhỏ, rõ ràng, effort thấp (nhóm C.2 style), sửa ngay và
  báo cáo ngắn gọn thay vì hỏi lại.
- Mọi lần sửa xong 1 hạng mục: cập nhật lại dòng tương ứng trong
  `Report_2_1_Project_Tracking.xlsx` (sheet WBS) để tránh tái diễn tình
  trạng Excel lỗi thời như đã phát hiện ở Part C.6.
