# Lỗi phát hiện qua Integration Test (L2)

Danh sách lỗi tìm được trong quá trình viết integration test cho backend PRMS.

**Phạm vi tài liệu này:** chỉ ghi nhận và bàn giao. Người viết test KHÔNG sửa
code chính — mỗi mục dưới đây cần một người khác nhận và xử lý.

**Cách đọc:** mỗi mục có `Bằng chứng` (cách tái hiện, thường là một test case đã
có sẵn), `Nguyên nhân` (vị trí chính xác trong mã nguồn) và `Hệ quả` (chuyện gì
xảy ra với người dùng thật). Đừng sửa khi chưa đọc phần Hệ quả — vài mục trông
nhỏ nhưng làm hỏng cả một luồng nghiệp vụ.

Trạng thái tính đến **2026-08-12**, suite: 391 test, 391 pass.

---

## Đã sửa (còn trong working tree, CHƯA commit)

Ba mục dưới đây đã được vá để bộ test chạy được. Ai commit thì rà lại giúp.

| # | Lỗi | File |
|---|---|---|
| F-1 | Gọi sai vai trò → **500** thay vì 403 (ảnh hưởng 176 endpoint) | `exception/GlobalExceptionHandler.java` |
| F-2 | Thiếu tham số bắt buộc → **500** thay vì 400 (30 endpoint) | `exception/GlobalExceptionHandler.java` |
| F-3 | Chưa đăng nhập → **403** thay vì 401 (toàn hệ thống) | `config/SecurityConfig.java` |

F-3 là mục nghiêm trọng nhất trong ba: `axiosClient.js` bên FE chỉ tự đăng xuất
khi nhận **401**. BE trả 403 nghĩa là token hết hạn mà người dùng bị kẹt lại,
không bị đá về màn đăng nhập.

---

## B-01 · `allocation.task_id` không tồn tại → PM duyệt task luôn 500

**Mức độ: Cao.** Chặn hoàn toàn một luồng nghiệp vụ chính.

**Bằng chứng**
`TaskWorkflowControllerIT` TC-015 / TC-016 / TC-021 đỏ ngay lần chạy đầu:

```
Invalid column name 'task_id'.
UPDATE allocation SET status = N'COMPLETED', updated_at = SYSDATETIME()
WHERE task_id = ? AND is_deleted = 0 AND UPPER(status) IN ('CONFIRMED','ACTIVE')
```

**Nguyên nhân**

1. `model/entity/Allocation.java` **cố ý không map** cột `task_id` (có ghi rõ
   trong javadoc của lớp).
2. `repository/AssignmentRepository.java:103` và `:120` lại có 2 native query
   đọc/ghi thẳng vào `allocation.task_id`.
3. `spring.jpa.hibernate.ddl-auto=update` sinh schema **từ entity**, nên cột này
   không bao giờ được tạo.
4. Repo hiện không còn file DDL nào (thư mục `db/` đã mất khi nhánh được reset về
   code quanna), nên **không có gì tạo cột đó cả**.

**Hệ quả**
Trên bất kỳ CSDL nào dựng mới từ code này, PM bấm "duyệt task" sẽ nhận 500 và
công suất của nhân sự không bao giờ được trả lại — họ vĩnh viễn bị coi là đang
bận. Máy đang chạy có thể không lộ lỗi nếu `PRMS_DB` từng được tạo bằng script
tay có sẵn cột, nhưng người mới clone về sẽ gặp ngay.

**Gợi ý hướng sửa (cần chốt)**
Map `task_id` vào entity `Allocation`, hoặc bổ sung một file DDL migration. Chọn
hướng nào cũng được, miễn là cột tồn tại trên CSDL dựng mới.

**Ghi chú về test**
`src/test/resources/seed-test.sql` có thêm 2 dòng `ALTER TABLE allocation ADD
task_id` để test kiểm được *logic nghiệp vụ* của luồng duyệt. Đó là vá cho môi
trường test, **không phải bản sửa** — sửa xong ở code chính thì gỡ 2 dòng đó đi.

---

## B-02 · Phát hiện xung đột bỏ qua toàn bộ allocation

**Mức độ: Cao.** Lệch UC-24 / UC-29 BR-02.

**Nguyên nhân**
Chuỗi gọi khi phát hiện quá tải:

```
ConflictService.checkAndCreateConflictCase()      :571
  └─ effortCalc.peakUtilizationFromToday()        :422
      └─ peakUtilization()                        :414
          └─ utilizationSegments()                :400
              └─ plannedWorkIntervals()           :291   ← CHỈ đọc bảng task
```

`EffortCalculationService` có sẵn `reservationIntervals()` (dòng 324) đọc bảng
`allocation`, nhưng **không nhánh nào của luồng phát hiện xung đột gọi tới nó**.

**Hệ quả**
`TlTeamService.assign()` gọi `checkAndCreateConflictCase()` ngay sau khi tạo
Allocation (đúng theo GBR-01) — nhưng vì allocation không được tính vào đỉnh
tải, hàm luôn thấy 0% và **không bao giờ sinh ConflictCase**. Cụ thể: TL gán
một người vào 3 dự án cùng lúc, mỗi dự án 60%, tổng 180% → hệ thống im lặng.
Toàn bộ module Conflict Management chỉ chạy được khi có ai đó tạo conflict thủ
công.

**Cần chốt trước khi sửa**
Đây không phải lỗi gõ nhầm mà là quyết định thiết kế: `reserved` (đã giữ chỗ) và
`planned` (khối lượng task) được cố ý tách bạch — javadoc của
`StaffEffortTimelineDto` giải thích lý do. Câu hỏi cho BA: xung đột
over-allocation tính trên **reserved**, trên **planned**, hay trên tổng cả hai?

---

## B-03 · Gọi sai HTTP method → 500 thay vì 405

**Mức độ: Trung bình.**

**Bằng chứng**
`DELETE /api/pm/planning/milestones/1` (endpoint chỉ có GET/POST/PUT) trả **500**.
Đã dò bằng một test tạm rồi gỡ bỏ.

**Nguyên nhân**
`HttpRequestMethodNotSupportedException` rơi vào handler bắt tất cả
`Exception.class` ở `exception/GlobalExceptionHandler.java:64`.

**Hệ quả**
Mọi lần gọi sai method — FE gõ nhầm route, hoặc người ngoài dò endpoint — đều bị
ghi nhận là "lỗi máy chủ" trong log và hệ thống giám sát. Cùng họ với F-1/F-2 đã
sửa, chỉ là sót một loại ngoại lệ.

**Gợi ý** Thêm handler cho `HttpRequestMethodNotSupportedException` → 405, đặt
trước handler `Exception.class`.

---

## B-04 · Director xem được danh sách dự án nhưng không mở được chi tiết

**Mức độ: Trung bình.** Lệch SCR-27.

**Bằng chứng** `ProjectControllerIT` TC-007 (đang assert đúng hành vi hiện tại
là 403, kèm ghi chú lệch docs).

**Nguyên nhân**
`controller/ProjectController.java` khai `@PreAuthorize("hasRole('PROJECT_MANAGER')")`
ở cấp class, rồi ghi đè riêng cho `GET /` thêm DIRECTOR. `GET /{id}` không được
ghi đè.

**Hệ quả**
Director mở màn Project List thấy đủ dự án, bấm vào một dòng thì nhận 403.

**Đối chiếu** `PlanningController` lại mở DIRECTOR cho **cả hai** endpoint GET —
tức Director đọc được milestone/scope của một dự án nhưng không đọc được thông
tin của chính dự án đó. Hai controller không nhất quán.

---

## B-05 · `prms.working-day.holidays` là cấu hình chết; effort không trừ ngày lễ

**Mức độ: Trung bình.**

**Bằng chứng**
`grep -rn "holidays" src/` chỉ ra 2 dòng, cả hai đều nằm trong file properties —
**không có dòng code Java nào đọc khoá này**. Test đầu tiên của
`TaskControllerIT` TC-016 đặt task trọn vào 01→03/05/2026 (lễ 30/4-1/5 + cuối
tuần) và vẫn tạo được (201).

**Nguyên nhân**
`service/WorkingDayService.java` chỉ loại thứ Bảy/Chủ nhật. Javadoc của lớp này
tự ghi rõ là chưa trừ ngày nghỉ lễ, kèm lý do (chưa có bảng lưu lịch nghỉ).

**Hệ quả**
Task chạy qua kỳ nghỉ Tết được chia cho nhiều ngày công hơn thực tế → effort
tính ra **thấp hơn thực tế**, nhân sự trông rảnh hơn thật. Đúng như javadoc mô
tả: 32 giờ trải trên tuần có ngày Quốc khánh ra 80%/ngày, đáng lẽ phải 100%.

**Việc tối thiểu** Xoá khoá chết khỏi `application.properties` để không ai tưởng
tính năng đã có. Việc lớn hơn (thêm lịch nghỉ) cần bổ sung bảng, ngoài phạm vi.

---

## B-06 · `jwt.expiration` 24 giờ, NFR yêu cầu 30 phút

**Mức độ: Thấp** (nhưng là mục bảo mật).

`application.properties:41` → `jwt.expiration=86400000` (24 giờ).

Token sống 24 giờ nghĩa là token bị lộ vẫn dùng được trọn một ngày. Cần chốt lại
với tài liệu NFR rồi hạ xuống, hoặc sửa NFR cho khớp thực tế.

---

## B-07 · `syncIntervalMinutes` là setting chết

**Mức độ: Thấp.**

Trường này có mặt ở `SaveSystemConfigRequest`, `SystemConfigDto`, entity
`SystemConfig` và được `SystemConfigService:187` đọc ra trả về FE — nhưng
**không có job nào dùng nó để đặt chu kỳ đồng bộ**. Admin chỉnh số phút trên màn
System Config và tin rằng đã đổi lịch sync, thực tế không có gì thay đổi.

Chọn một: nối vào job đồng bộ thật, hoặc gỡ khỏi UI để khỏi hứa suông.

---

## B-09 · `/allocations/timeline` bắt buộc truyền khoảng ngày rồi bỏ qua

**Mức độ: Trung bình.**

**Bằng chứng** `AllocationControllerIT` TC-009: gọi endpoint hai lần với
`2026-01-01 → 2026-12-31` và `1999-01-01 → 1999-01-02`, kết quả trả về **giống
hệt nhau từng ký tự**.

**Nguyên nhân**
`AllocationService.getTimeline(String startDate, String endDate)` nhận hai tham
số nhưng **không tham chiếu tới chúng ở bất kỳ dòng nào** trong thân hàm; đỉnh
tải luôn tính trên cửa sổ mặc định của `EffortCalculationService`. Biến
`LocalDate today` khai ở đầu hàm cũng không được dùng.

Ở phía controller, hai tham số này lại là `@RequestParam` **bắt buộc** — thiếu
thì 400.

**Hệ quả**
Bộ lọc khoảng thời gian trên màn Resource Timeline của RM không có tác dụng. RM
chọn "quý 4" và tin rằng đang xem tải quý 4, thực tế vẫn là cửa sổ mặc định.

---

## B-10 · Native INSERT ở `approve()` thiếu cột → PM duyệt yêu cầu nguồn lực 500

**Mức độ: Cao.** Cùng gốc rễ với B-01.

**Bằng chứng**
`AllocationRequestControllerIT` TC-025 / TC-027 / TC-028 đỏ ngay lần chạy đầu:

```
Cannot insert the value NULL into column 'is_deleted', table 'allocation'
Cannot insert the value NULL into column 'created_at', table 'allocation'
INSERT INTO allocation (allocation_request_id, staff_id, project_id,
    effort_percent, start_date, end_date, status, azure_sync_status) VALUES (...)
```

**Nguyên nhân**
`AllocationRequestService.approve()` (dòng 528–555) sinh allocation bằng **native
INSERT** — buộc phải vậy vì entity `Allocation` không map `task_id` và
`allocation_request_id` (chính là B-01). Câu INSERT chỉ liệt kê 8 cột, bỏ qua
`is_deleted` và `created_at`. Cả hai cột này entity khai `nullable = false`
nhưng **không kèm giá trị mặc định**, nên schema sinh từ entity là `NOT NULL`
không default → INSERT đổ.

**Hệ quả**
PM bấm "Duyệt" trên yêu cầu nguồn lực → 500. Đây là bước **duy nhất** sinh ra
allocation trong toàn hệ thống, nên hỏng bước này là hỏng cả chuỗi
PM tạo yêu cầu → TL đề xuất → PM duyệt → nhân sự được phân bổ → PM giao task.

**Nhận xét chung cho B-01 + B-10**
Ba chỗ trong mã nguồn dùng native SQL đọc/ghi bảng `allocation` với giả định
schema được tạo bằng script tay:

| Vị trí | Giả định |
|---|---|
| `AssignmentRepository:103` | có cột `task_id` |
| `AssignmentRepository:120` | có cột `task_id` |
| `AllocationRequestService:528` | `is_deleted` và `created_at` có DEFAULT |

Script đó không còn trong repo. Nên xử lý một lần cho cả ba: hoặc map đủ cột vào
entity `Allocation` và bỏ native query, hoặc đưa DDL vào một file migration được
version-control.

**Ghi chú về test**
`seed-test.sql` mục 0a/0b thêm cột `task_id` và 2 default constraint để test kiểm
được logic nghiệp vụ. Sửa xong ở code chính thì gỡ các dòng đó đi.

---

## B-11 · Ngày phân công trong kho nguồn lực hiển thị sai

**Mức độ: Trung bình.** Sai dữ liệu hiển thị, sửa rất nhanh.

**Bằng chứng** `ResourceInventoryControllerIT` TC-013. Phân bổ thật chạy
**02/03/2026 → 31/10/2026**, API trả về:

```json
"startDate": "2026-03-61",
"endDate":   "2026-10-304"
```

**Nguyên nhân**
`ResourceInventoryService:51`:

```java
DateTimeFormatter.ofPattern("yyyy-MM-DD")
```

Chữ `DD` viết hoa trong khuôn định dạng của Java là **ngày thứ mấy trong NĂM**
(day-of-year), không phải ngày trong tháng. 61 là ngày thứ 61 của năm 2026 (tức
02/03), 304 là ngày thứ 304 (tức 31/10). Khuôn đúng là `yyyy-MM-dd` với `dd` viết
thường.

**Hệ quả**
Mọi ngày bắt đầu/kết thúc trong phần "phân công hiện tại" ở màn chi tiết nguồn
lực của RM đều sai. Với ngày ≤ 31/01 thì con số trông vẫn hợp lý nên lỗi dễ lọt
qua khi kiểm thử tay vào đầu năm.

**Sửa** Đổi `"yyyy-MM-DD"` thành `"yyyy-MM-dd"`. Một ký tự.

---

## B-12 · `PUT /api/resources/{id}` trả 200 nhưng không lưu gì

**Mức độ: Trung bình.**

**Bằng chứng** `ResourceInventoryControllerIT` TC-015: gửi
`{"level":"Senior","department":"Frontend Team","skills":["Java"],"note":"..."}`
→ 200. Đọc lại chi tiết ngay sau đó: level vẫn `Junior`, department vẫn
`Backend Team`, note vẫn null.

**Nguyên nhân**
`ResourceInventoryService.updateResource()` nhận `UpdateResourceRequest` nhưng
thân hàm chỉ có:

```java
staff.setUpdatedAt(OffsetDateTime.now());
staffRepo.save(staff);
```

Không trường nào trong request được đọc.

**Hệ quả**
RM sửa hồ sơ nguồn lực, thấy báo thành công, đóng form — dữ liệu không đổi. Đây
là kiểu lỗi tệ hơn cả báo lỗi thẳng, vì người dùng tin là đã lưu.

**Cần chốt** Hai hướng: cài đặt thật (level/department vốn đã sửa được ở màn HR —
có thể trùng chức năng), hoặc gỡ nút Sửa khỏi màn RM. Chọn hướng nào là quyết
định nghiệp vụ, không phải quyết định kỹ thuật.

---

## B-13 · `GET /api/skill-requests/{id}` không kiểm tra phạm vi

**Mức độ: Trung bình.** Lộ dữ liệu giữa các nhân viên.

**Bằng chứng** `SkillRequestControllerIT` TC-009: staff_01 gọi
`GET /api/skill-requests/{id}` với id của yêu cầu do **staff_02** nộp → **200**,
trả về đầy đủ lý do, bằng chứng, nhận xét của TL.

**Nguyên nhân**
`SkillRequestService.detail(id)` chỉ gọi `getActive(id)` rồi map sang DTO. Không
có bước kiểm tra người gọi. Trong khi đó endpoint danh sách (`list`) lại lọc rất
chặt theo vai trò — Staff chỉ thấy của mình, TL chỉ thấy team mình.

**Hệ quả**
Nhân viên đoán id (số tăng dần) là đọc được toàn bộ yêu cầu nâng kỹ năng của
đồng nghiệp, gồm cả nhận xét đánh giá của Team Lead. Màn hình không có đường
dẫn tới đó, nhưng gọi thẳng API thì được.

**Gợi ý** Áp cùng bộ luật với `list()`: Staff chỉ đọc của mình, TL chỉ đọc team
mình, HR đọc tất cả.

---

## B-14 · TL chủ động đánh giá kỹ năng → 500 khi gửi kết quả

**Mức độ: Cao.** Chặn hoàn toàn một nhánh của UC-15/UC-16.

**Bằng chứng** `EvaluationScheduleControllerIT` TC-026:

```
Cannot insert the value NULL into column 'target_level_id',
table 'skill_update_request'; column does not allow nulls. INSERT fails.
```

**Nguyên nhân**
`EvaluationScheduleService.recordResult()` (dòng 276–281) xử lý trường hợp lịch
đánh giá KHÔNG gắn sẵn yêu cầu kỹ năng bằng cách tự dựng một bản ghi
`SkillUpdateRequest`:

```java
r = SkillUpdateRequest.builder()
        .staff(s.getStaff())
        .skillset(skill)
        .justification("Đánh giá kỹ năng do Teamlead khởi tạo (UC-15)")
        .status(HrStatus.SKILL_REQ_SCHEDULED)
        .build();
```

Thiếu `.requestedLevel(...)`, trong khi cột `target_level_id` là NOT NULL.
Trớ trêu là `SkillRequestService.create()` có comment ghi rõ ràng buộc này
("target_level_id là NOT NULL trong DB → level mong muốn BẮT BUỘC") — chỗ kia
biết, chỗ này quên.

**Hệ quả**
Hai đường vào module đánh giá kỹ năng:

| Đường | Trạng thái |
|---|---|
| Staff nộp yêu cầu → TL lập lịch → TL ghi kết quả | Chạy tốt |
| TL chủ động lập lịch (không gắn yêu cầu) → ghi kết quả | **500** |

Đường thứ hai chính là UC-15 "Teamlead khởi tạo đánh giá" — TL làm hết các bước,
đến lúc bấm gửi kết quả thì mất trắng.

**Gợi ý** Đặt `requestedLevel` bằng `assessedLevel` mà TL vừa chấm (hợp lý nhất
vì không ai "mong muốn" bậc nào trong luồng này), hoặc bỏ NOT NULL của cột.

---

## B-15 · Hai quy ước trạng thái khác nhau trên cùng cột `conflict.status`

**Mức độ: Trung bình.** Làm hỏng chốt khoá bỏ phiếu.

**Bằng chứng** `ConflictControllerIT` TC-025: vụ việc mang trạng thái
`"Escalated"` vẫn bỏ phiếu được (200), trong khi javadoc của `castVote` ghi rõ
"voting bị khoá khi conflict đã Resolved/Escalated/Closed (FDS)".

**Nguyên nhân**
Hai service cùng ghi vào cột `conflict.status` nhưng dùng hai bộ giá trị:

| Nơi ghi | Giá trị |
|---|---|
| `ConflictService.close()` action ESCALATE | `RAISING` |
| `ConflictService.close()` action RESOLVE | `CLOSED` |
| `EscalationService.escalate()` | `Escalated` |
| `EscalationService.implementDecision()` | `Closed` |

`ConflictService.castVote()` chặn bằng `Set.of("CLOSED", "RAISING")` — so sánh
phân biệt hoa thường, nên `"Escalated"` và `"Closed"` do `EscalationService` ghi
đều lọt qua.

**Hệ quả**
Xung đột đã được RM trình lên Giám đốc (đường `POST /api/escalations`) vẫn nhận
thêm phiếu bầu, kể cả sau khi Giám đốc đã quyết. Phiếu bầu lúc đó vô nghĩa nhưng
vẫn hiện trong tally, làm người xem tưởng phương án còn đang được cân nhắc.

Tình cờ, đường `POST /api/conflicts/{id}/close` với action ESCALATE lại chặn
đúng, vì nó ghi `RAISING`. Cùng một hành vi nghiệp vụ, hai đường vào, hai kết
quả khác nhau.

**Gợi ý** Thống nhất một bộ giá trị viết hoa cho cột này, hoặc tối thiểu là so
sánh không phân biệt hoa thường ở mọi nơi đọc trạng thái conflict.

---

## B-08 · PAT Azure DevOps thật hard-code trong repo

**Mức độ: Cần xử lý ngay** (không phải lỗi code, là sự cố lộ bí mật).

`application.properties:80`:

```
azure.devops.pat=${AZURE_DEVOPS_PAT:<token thật nằm ở đây>}
```

Token thật đang là **giá trị mặc định** và đã được commit vào lịch sử git. Ai
clone repo cũng đọc được, và xoá dòng này ở commit mới **không đủ** — token vẫn
nằm trong lịch sử.

**Việc cần làm, theo thứ tự**

1. **Revoke token** trên Azure DevOps ngay. Đây là việc bắt buộc và không thể
   thay thế bằng bước nào khác.
2. Cấp token mới, đặt qua biến môi trường `AZURE_DEVOPS_PAT`, bỏ giá trị mặc
   định trong file properties.
3. Cân nhắc dọn lịch sử git nếu repo từng được đẩy ra ngoài phạm vi nhóm.

Môi trường test đã an toàn: `application-test.properties` đặt
`azure.devops.pat=` rỗng nên `AzureDevOpsClient.isConfigured()` trả false và test
không bao giờ gọi ra Azure thật.
