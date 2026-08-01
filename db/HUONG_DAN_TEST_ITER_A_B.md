# HƯỚNG DẪN TEST — Iter A + Iter B

> Phạm vi: toàn bộ chức năng đã sửa/bổ sung trong 2 phiên (37 file).
> Áp dụng cho seed `PRMS_Seed_Data_V2.sql`. Mật khẩu chung **`123456`**, đăng nhập bằng **USERNAME**.

---

## 0. Đính chính về tài khoản test

Bạn nhắc `staff1 → staff18`, nhưng seed hiện tại chỉ có **staff1 → staff9**, và có thêm **tl3** (bạn không nhắc tới). Tổng đúng 18 *tài khoản*, không phải 18 staff:

| Nhóm | Username | staff_id |
|---|---|---|
| Ban điều hành | `admin` `director` `hr` `rm` `pm1` `pm2` | 1–6 |
| Team Lead | `tl1` `tl2` `tl3` | 7, 8, 9 |
| Nhân viên | `staff1` … `staff9` | 10–18 |

**Phân team** — cực kỳ quan trọng vì Iter B đổi người duyệt đơn nghỉ phép sang TL, mọi kịch bản đều phụ thuộc bảng này:

| Team (department) | Team Lead | Thành viên |
|---|---|---|
| DEV (1) | `tl1` | `staff1` `staff2` `staff3` |
| QA (2) | `tl2` | `staff4` `staff5` `staff6` |
| PMO (3) | `director` | admin, director, hr, rm, pm1, pm2 |
| DEV2 (4) | `tl3` | `staff7` `staff8` `staff9` |

**Dự án:** PRJ-001 *(pm1, 01/01/2026 → 31/12/2026)* · PRJ-002 *(pm2, 01/03 → 30/11/2026)* · PRJ-003 *(pm1, trạng thái CREATED)*

**Công suất đang bị chiếm** (quyết định màu đỏ/xanh ở kịch bản TC-05):

| Nhân viên | Đang dùng | Dự án | Khoảng thời gian |
|---|---|---|---|
| `staff1` | 50% | PRJ-001 | 01/04 → 30/09/2026 |
| `staff2` | 50% | PRJ-001 | 01/04 → 30/09/2026 |
| `staff3` | 40% | PRJ-001 | 01/04 → 31/12/2026 |
| `staff4` | 60% | PRJ-002 | 01/03 → 30/11/2026 |
| `staff5` | 50% | PRJ-002 | 01/03 → 30/11/2026 |
| `staff6` `staff7` `staff8` `staff9` | 0% | — | hoàn toàn rỗi |

> Các kịch bản dưới đây giả định **ngày hệ thống là 30/07/2026** (khớp môi trường hiện tại). Nếu ngày thật khác, đổi mọi mốc ngày sang tương lai tương ứng — nhiều rule chặn ngày quá khứ.

---

## 1. Chuẩn bị

1. Dừng backend đang chạy.
2. Build lại (dự án dùng **Gradle**):
   ```
   cd D:\Semester_9\PRMS_project\prms-backend
   gradlew.bat clean build -x test
   gradlew.bat bootRun
   ```
3. Chạy lại `PRMS_Seed_Data_V2.sql` để có dữ liệu sạch.
4. Frontend: `npm run dev`.

**Không cần đổi schema.** Toàn bộ 2 iteration không thêm/sửa bảng hay cột nào — kể cả tính năng huỷ yêu cầu kỹ năng (dùng trạng thái `CANCELLED` vốn đã có sẵn trong CHECK constraint `chk_sur_status` nhưng trước đây chưa nơi nào dùng).

---

## 2. Tổng hợp chức năng đã update / fix

### 2.1 Iter A

| Mã | Chức năng | Loại | File chính |
|---|---|---|---|
| A1 | Validate màn thông tin tài khoản | Fix | `MyProfilePage.jsx`, `ProfileService.java`, `UpdateProfileRequest.java` |
| A2 | Sửa / huỷ yêu cầu cập nhật kỹ năng | Mới | `SkillRequestService/Controller.java`, `MySkillRequestsPage.jsx` |
| A3 | Tự huỷ yêu cầu sau 5 lần từ chối lịch đánh giá | Mới | `EvaluationScheduleService.java`, `EvaluationScheduleRepository.java` |
| A4 | PM sửa yêu cầu nguồn lực · TL đổi ứng viên | Mới | `AllocationRequestService/Controller.java`, `PMAllocationRequestsPage.jsx`, `TLAllocationRequestsPage.jsx` |

Chi tiết A1 — 4 lỗi validate:
- Xác nhận mật khẩu trước đây chỉ so sánh sau khi bấm submit rồi bắn toast; giờ là validator gắn trên `Form.Item` (`dependencies`), lỗi hiện ngay dưới ô nhập.
- Rule `required` và `min: 6` bị gộp chung một message → tách thành 2 rule.
- Chưa chặn mật khẩu mới trùng mật khẩu cũ → thêm chặn ở **cả FE và BE**.
- `UpdateProfileRequest` thiếu `@Size` → email quá 254 ký tự rơi xuống lỗi DB thay vì lỗi validate.

### 2.2 Iter B

| Mã | Chức năng | Loại | File chính |
|---|---|---|---|
| B1 | Vượt effort: cảnh báo đỏ thay vì chặn cứng | Đổi hành vi | `AllocationRequestService.java`, `CandidateWorkloadDto.java`, `CandidateWorkloadPanel.jsx`, `TLAllocationRequestsPage.jsx` |
| B2 | Đơn nghỉ phép do **TL** duyệt, RM read-only + xin xem xét lại, Staff sửa đơn | Đổi hành vi | `LeaveRequestService/Controller/Repository.java`, `LeaveApprovalPage.jsx` (mới), `TLLeaveRequestsPage.jsx` (mới), `MyLeaveRequestsPage.jsx` |
| B3 | Update cho Resource Request · Hiring Request · Escalation | Mới (chỉ BE) | `ResourceRequestService.java`, `ResourceRequirementService.java`, `EscalationService.java` + 3 controller |
| BF | 3 lỗi trạng thái `APPROVED` ↔ `ACCEPTED` | Fix | `LeaveRequestRepository.java`, `MyLeaveRequestsPage.jsx` |

Chi tiết B1 — trước đây `blockReason` gộp 2 tình huống khác bản chất vào một, nên cả hai đều bị khoá. Giờ tách bằng cờ `hardBlocked`:

| Tình huống | `hardBlocked` | Hành vi |
|---|---|---|
| Trùng phân bổ trong **chính dự án đang xét** | `true` | Vẫn khoá — chọn cũng vô ích vì bước PM duyệt sẽ chặn |
| Tổng effort **vượt 100%** | `false` | Tô **đỏ**, vẫn chọn được, có hộp xác nhận, sinh conflict cho RM/Director |

> Điểm dễ vỡ nhất: `checkCapacity()` được gọi ở **cả** `confirm()` của TL **và** `approve()` của PM. Nếu chỉ nới ở TL thì yêu cầu kẹt cứng ở REVIEWED — TL chọn được nhưng PM duyệt là ăn 409. Đã sửa đồng bộ cả hai. TC-05 kiểm tra đúng chuỗi này.

Chi tiết BF — DB lưu trạng thái duyệt là `ACCEPTED`, nhưng 3 chỗ vẫn dò `APPROVED`:

| Vị trí | Hậu quả trước khi sửa | Mức độ |
|---|---|---|
| `existsOverlapping` (repository) | Chốt chống trùng lịch **không bao giờ khớp đơn đã duyệt** → nhân viên tạo được đơn mới trùng thẳng vào kỳ nghỉ đã được duyệt | **Nặng** |
| `findApprovedInPeriod` (repository) | Luôn trả rỗng (hiện chưa nơi nào gọi, nhưng sai sẵn) | Nhẹ |
| Tab "Đã duyệt" màn Staff | Luôn trắng | Trung bình |

---

## 3. Kịch bản test

### TC-01 · A1 — Validate màn thông tin tài khoản

Đăng nhập `staff1` → menu **Thông tin tài khoản** (`/staff/profile`).

| # | Thao tác | Kỳ vọng |
|---|---|---|
| 1 | **Đổi mật khẩu** → để trống *Mật khẩu mới* → submit | Lỗi *"Vui lòng nhập mật khẩu mới"* (không phải câu về 6 ký tự) |
| 2 | Nhập *Mật khẩu mới* = `123` | Lỗi *"Mật khẩu mới tối thiểu 6 ký tự"* — hiện **ngay dưới ô**, chưa cần submit |
| 3 | Hiện tại `123456`, mới `123456` | Lỗi *"Mật khẩu mới phải khác mật khẩu hiện tại"* |
| 4 | Mới `abc123`, xác nhận `abc999` | Lỗi *"Mật khẩu xác nhận không khớp"* gắn tại ô xác nhận, **không** phải toast đỏ góc màn |
| 5 | Mới `abc123`, xác nhận `abc123` → submit | Đổi thành công. Đăng xuất, đăng nhập lại bằng `abc123` để xác nhận |
| 6 | **Sửa Email** → nhập `sai-email` | Lỗi *"Email không hợp lệ"* |
| 7 | Dán email dài > 254 ký tự | Ô nhập tự chặn ở 254 (`maxLength`) |

> Sau bước 5 mật khẩu `staff1` đã đổi. Hoặc đổi lại về `123456`, hoặc dùng `staff2` cho các kịch bản sau.

### TC-02 · A2 — Sửa / huỷ yêu cầu cập nhật kỹ năng

Seed có yêu cầu #1 của `staff1` (kỹ năng Java, trạng thái **PENDING**) và #2 của `staff2` (**TESTING**), #3 của `staff4` (**PASSED**).

Đăng nhập `staff1` → **Yêu cầu kỹ năng**.

| # | Thao tác | Kỳ vọng |
|---|---|---|
| 1 | Xem dòng yêu cầu PENDING | Có **2 nút mới**: *Sửa* và *Huỷ* |
| 2 | Bấm *Sửa* | Modal mở với **dữ liệu điền sẵn đúng** (kỹ năng, level mong muốn, lý do, bằng chứng). Tiêu đề *"Sửa yêu cầu cập nhật kỹ năng"*, nút *"Lưu thay đổi"* |
| 3 | Đổi lý do → Lưu | Toast *"Đã cập nhật yêu cầu."*, bảng hiện giá trị mới |
| 4 | *Sửa* → đổi sang kỹ năng mà mình **đã có** yêu cầu mở khác | Lỗi 409 *"You already have a pending request for this skill."* |
| 5 | Bấm *Huỷ* → xác nhận | Trạng thái đổi thành **Đã huỷ**, 2 nút biến mất |
| 6 | Đăng nhập `staff2`, xem yêu cầu **TESTING** | **Không** có nút Sửa/Huỷ (đã lên lịch đánh giá thì khoá) |

Kiểm tra chốt bảo mật (dùng Postman, xem §5 để lấy token): đăng nhập `staff2`, gọi `PUT /api/skill-requests/1` (yêu cầu của staff1) → phải trả **403** *"Bạn chỉ có thể sửa yêu cầu của chính mình"*.

### TC-03 · A3 — Tự huỷ sau 5 lần từ chối lịch đánh giá

Cần chạy vòng lặp 5 lần giữa `tl1` và `staff1`. Trước khi bắt đầu, đảm bảo yêu cầu kỹ năng #1 của `staff1` đang **PENDING** (nếu TC-02 đã huỷ nó, cho `staff1` gửi yêu cầu mới).

Lặp **5 lần** các bước sau:

1. `tl1` → **Skill Requests** → chọn yêu cầu của Staff 1 → **Lên lịch đánh giá**, đặt thời gian ở tương lai → gửi.
2. `staff1` → **Yêu cầu kỹ năng** → *Phản hồi lịch* → chọn **Không đồng ý** → nhập lý do → xác nhận.

| Lần | Kỳ vọng sau khi staff1 từ chối |
|---|---|
| 1 → 4 | Yêu cầu quay về **PENDING** (Chờ lên lịch đánh giá), `tl1` lập lịch lại được |
| **5** | Yêu cầu chuyển **Đã huỷ** (`CANCELLED`) |

Sau lần thứ 5, `tl1` thử lên lịch lần nữa → lỗi 409:
> *"Yêu cầu này đã bị huỷ (nhân viên từ chối lịch quá 5 lần). Nhân viên cần gửi yêu cầu mới."*

Trước khi sửa: vòng lặp này **vô hạn**, không có trạng thái kết thúc.

### TC-04 · A4 — PM sửa yêu cầu nguồn lực

Seed có yêu cầu #4 (PRJ-001, QA Middle, 30%, 01/05 → 30/09/2026, **PENDING**, chưa chỉ định TL).

Đăng nhập `pm1` → **Yêu cầu nguồn lực**.

| # | Thao tác | Kỳ vọng |
|---|---|---|
| 1 | Xem dòng #4 (Chờ xử lý) | Có **icon bút chì** mới ở cột Hành động |
| 2 | Bấm icon sửa | Modal *"Sửa yêu cầu #4"*, **mọi trường điền sẵn đúng** (vị trí, cấp bậc, kỹ năng, effort 30%, khoảng ngày). Có banner *"Không đổi được dự án"* |
| 3 | Đổi effort → `50`, TL phụ trách → **Team Lead 2**, ngày → 01/08 → 30/11/2026 → Lưu | Toast *"Đã cập nhật yêu cầu."* |
| 4 | Đổi ngày sang 01/01 → 31/03/**2027** (ngoài timeline PRJ-001) → Lưu | Lỗi 400 nêu rõ ngày kết thúc muộn hơn ngày kết thúc dự án |
| 5 | Xem dòng #1 (Đã phân bổ) | **Không** có icon sửa |

Nếu bước 2 mở ra form **trống**, đó là lỗi hồi quy của việc điền sẵn (`initialValues` + `destroyOnClose`) — báo lại ngay.

> Bước 3 tạo đúng tiền đề cho TC-05: một yêu cầu 50% trên PRJ-001 giao cho `tl2`.

### TC-05 · B1 — Vượt effort: cảnh báo đỏ, không chặn *(kịch bản quan trọng nhất)*

Tiền đề: yêu cầu #4 sau TC-04 — PRJ-001, 50% effort, 01/08 → 30/11/2026, TL phụ trách = `tl2`.
Ứng viên của `tl2` là `staff4` (60% ở PRJ-002), `staff5` (50% ở PRJ-002), `staff6` (0%).

Toán: `staff4` 60 + 50 = **110% → vượt trần**, nhưng phần đang chiếm nằm ở **PRJ-002** nên không phải trùng dự án → **mềm, vẫn chọn được**.

**Bước 1 — `tl2` chọn người**

| # | Thao tác | Kỳ vọng |
|---|---|---|
| 1 | `tl2` → **Allocation Requests** → mở yêu cầu #4 | Dropdown ứng viên hiện 3 người |
| 2 | Xem `staff4` | Chữ **màu đỏ, in đậm**, kèm *"Đang dùng 60%, cộng 50% sẽ vượt 100% — chọn người này sẽ tạo xung đột phân bổ cần RM/Director xử lý"*. **Vẫn bấm chọn được** (trước đây bị khoá xám) |
| 3 | Xem `staff5` / `staff6` | Bình thường, không đỏ (`staff5` đúng 100%, chưa vượt) |
| 4 | Chọn `staff4` | Panel dưới hiện `Alert` **vàng** *"Vượt công suất — vẫn chọn được, nhưng sẽ tạo xung đột"* (không phải `Alert` đỏ *"Không chọn được nhân sự này"*) |
| 5 | Bấm **Gửi nhân sự cho PM** | Hộp xác nhận *"Nhân sự này đã vượt công suất"* với 2 nút *Vẫn gửi và chấp nhận xung đột* / *Chọn người khác* |
| 6 | Bấm *Vẫn gửi…* | Thành công, yêu cầu → **Chờ PM duyệt** |

**Bước 2 — `pm1` duyệt (đây là chỗ trước đây vỡ)**

| # | Thao tác | Kỳ vọng |
|---|---|---|
| 7 | `pm1` → mở yêu cầu #4 → **Duyệt** | **Duyệt thành công**. Trước khi sửa: lỗi 409 *"…sẽ thành 110% (vượt 100%)"* → luồng kẹt cứng vĩnh viễn |
| 8 | Xem ghi chú của yêu cầu | Có tiền tố `[Vượt công suất] Staff 4 đã dùng 60%…`, **chỉ xuất hiện một lần** (không lặp 2 lần) |

**Bước 3 — conflict tự sinh**

| # | Thao tác | Kỳ vọng |
|---|---|---|
| 9 | `rm` → **Conflict Cases** | Có case **mới** loại `OVER_ALLOCATION` cho **Staff 4** |

**Bước 4 — chặn cứng vẫn phải chặn** *(dùng yêu cầu khác)*

`tl1` → mở một yêu cầu của **PRJ-001** → xem `staff1` / `staff2` / `staff3`: cả 3 phải **xám và không chọn được**, lý do *"Đã có phân bổ trùng thời gian trong chính dự án này"* — vì cả 3 đều đã có phân bổ PRJ-001 chồng lịch. Đây là ranh giới giữa 2 mức: **không được** nới thành đỏ-chọn-được.

### TC-06 · A4 — TL đổi lại ứng viên đã gửi

Tiền đề: một yêu cầu đang **Chờ PM duyệt** mà PM chưa bấm gì. Nếu TC-05 đã duyệt xong #4, hãy để `pm1` tạo yêu cầu mới trên PRJ-001 giao cho `tl2`, rồi `tl2` gửi `staff6`.

| # | Thao tác | Kỳ vọng |
|---|---|---|
| 1 | `tl2` mở lại yêu cầu đang *Chờ PM duyệt* | Banner *"Đang chờ PM duyệt Staff 6 — Bạn vẫn đổi được sang người khác…"*, dropdown **điền sẵn Staff 6**, nút **Đổi ứng viên** |
| 2 | Đổi sang `staff5` → **Đổi ứng viên** | Toast *"Đã đổi ứng viên, yêu cầu vẫn đang chờ PM duyệt."* Trạng thái **giữ nguyên** Chờ PM duyệt |
| 3 | Chọn lại đúng `staff5` rồi bấm Đổi | Lỗi 400 *"Ứng viên mới trùng với ứng viên đã gửi"* |
| 4 | `pm1` duyệt → `tl2` mở lại | Không còn nút *Đổi ứng viên* |

Trước khi sửa: `tl2` **phải chờ PM bấm Từ chối** mới chọn lại được người — chọn nhầm là kẹt.

### TC-07 · B2 — TL duyệt đơn nghỉ phép

Seed: đơn #1 `staff1` PENDING (10–12/08), #4 `staff2` PENDING (01–05/09) — cả hai thuộc team `tl1`. Đơn #2 `staff4` ACCEPTED (team `tl2`), đơn #3 `staff7` REJECTED (team `tl3`).

| # | Thao tác | Kỳ vọng |
|---|---|---|
| 1 | `tl1` → menu trái | Có mục **mới** *"Đơn nghỉ phép"* (`/tl/leave-requests`) |
| 2 | Mở, tab *Chờ duyệt* | Thấy đúng **2 đơn** của `staff1` và `staff2`. **Không** thấy đơn của `staff4` / `staff7` |
| 3 | *Xem xét & Duyệt* đơn `staff1` | Modal hiện danh sách task đang giao của nhân viên |
| 4 | Chọn **Từ chối**, để trống lý do → xác nhận | Lỗi *"Vui lòng nhập lý do từ chối"* |
| 5 | Chọn **Duyệt** → xác nhận | Thành công; cột *Người duyệt* hiện **Team Lead 1** |
| 6 | `tl2` → Đơn nghỉ phép | Chỉ thấy đơn của `staff4` `staff5` `staff6` |

Kiểm tra chốt phân quyền (Postman): `tl2` gọi `PATCH /api/leave-requests/4/decision` (đơn của `staff2`, team `tl1`) → **403** *"Staff 2 không thuộc team bạn phụ trách nên bạn không duyệt được đơn này."*

### TC-08 · B2 — RM read-only + yêu cầu xem xét lại

| # | Thao tác | Kỳ vọng |
|---|---|---|
| 1 | `rm` → **Leave Requests** | Banner xanh *"Đơn nghỉ phép do Team Lead của nhân viên duyệt"*. Thấy đơn của **toàn bộ** trung tâm |
| 2 | Xem đơn PENDING | **Không** còn nút *Xem xét & Duyệt* |
| 3 | Xem đơn **đã duyệt / đã từ chối** | Có nút **Yêu cầu xem xét lại** |
| 4 | Bấm nút đó trên đơn #2 (`staff4`, ACCEPTED) → để trống lý do | Lỗi *"Nhập lý do để Team Lead hiểu vì sao đơn bị mở lại"* |
| 5 | Nhập lý do → *Chuyển về chờ duyệt* | Đơn về **Chờ duyệt**, cột *Người duyệt* thành `—` |
| 6 | `tl2` mở đơn đó | Có `Alert` **vàng** *"RM đã yêu cầu xem xét lại đơn này"* kèm nguyên văn lý do |
| 7 | `rm` bấm *Yêu cầu xem xét lại* trên một đơn đang PENDING | Nút không hiện (chỉ áp dụng cho đơn đã quyết định) |

### TC-09 · B2 — Staff sửa đơn nghỉ phép

Dùng `staff2`, đơn #4 (01–05/09/2026, PENDING).

| # | Thao tác | Kỳ vọng |
|---|---|---|
| 1 | `staff2` → **Đơn nghỉ phép** | Dòng PENDING có **2 icon**: bút chì (Sửa) + chặn (Huỷ). Có thêm cột *Người duyệt* |
| 2 | Bấm Sửa | Modal *"Sửa đơn nghỉ phép"*, **điền sẵn đúng** ngày và lý do |
| 3 | Đổi sang 10–15/09/2026 → *Lưu thay đổi* | Toast *"Đã cập nhật đơn nghỉ phép."* |
| 4 | Sửa, đặt ngày bắt đầu vào **quá khứ** | Lỗi *"Ngày bắt đầu không được ở trong quá khứ."* |
| 5 | Sửa, giữ **nguyên** khoảng ngày cũ → Lưu | **Thành công** — không được báo trùng lịch với chính nó |
| 6 | Xem dòng đơn đã được duyệt | Không có icon Sửa/Huỷ |

Bước 5 là chốt quan trọng: `update()` dùng `existsOverlappingExcluding` để loại chính đơn đang sửa, nếu không thì đơn tự chặn chính mình.

### TC-10 · BF — Hồi quy 3 lỗi `APPROVED` ↔ `ACCEPTED`

**10a — Chốt chống trùng lịch (lỗi nặng nhất)**

| # | Thao tác | Kỳ vọng |
|---|---|---|
| 1 | `staff6` tạo đơn nghỉ **20 → 22/08/2026** | Thành công |
| 2 | `tl2` **duyệt** đơn đó | Thành công, đơn `ACCEPTED` |
| 3 | `staff6` tạo đơn nghỉ **21 → 25/08/2026** (trùng đơn vừa duyệt) | **Bị chặn 409** *"You already have a leave request covering part of this period."* |

Trước khi sửa: bước 3 **tạo thành công** — nhân viên có 2 kỳ nghỉ chồng nhau, một đã được duyệt.

**10b — Tab "Đã duyệt" của Staff**

`staff4` → **Đơn nghỉ phép** → tab **Đã duyệt** → phải thấy đơn 01–03/07/2026. Trước khi sửa: tab này **luôn trắng**.

### TC-11 · B3 — Update 3 luồng còn lại *(chỉ có API, chưa có UI)*

Ba endpoint đã xong ở backend nhưng **chưa nối nút trên giao diện** — lý do ở §4. Test bằng Postman/curl.

| Luồng | Endpoint | Role | Điều kiện |
|---|---|---|---|
| Resource Request | `PUT /api/resource-requests/{id}` | RM | chỉ khi `PENDING` + đúng người tạo |
| Hiring Request | `PUT /api/hiring-requirements/{id}` | RM | chỉ khi `PENDING` + đúng người tạo |
| Escalation | `PUT /api/escalations/{id}` | RM | chỉ khi Director **chưa** quyết + đúng người gửi |

Seed có hiring request #1 (`PENDING`, của `rm`) và #2 (`APPROVED`).

| # | Thao tác | Kỳ vọng |
|---|---|---|
| 1 | `PUT /api/hiring-requirements/1` với body giống lúc tạo, đổi `headcount` = 3 | **200**, `quantity` = 3 |
| 2 | `PUT /api/hiring-requirements/2` (đã APPROVED) | **409** *"Chỉ sửa được yêu cầu đang chờ Director duyệt (PENDING)"* |
| 3 | `PUT /api/escalations/{id}` với `conflictCaseId` **khác** conflict gốc | **400** *"Không đổi được conflict của escalation đã gửi — hãy tạo escalation mới."* |
| 4 | Escalation đã có quyết định của Director → `PUT` | **409**, viện dẫn GBR-05 |

---

## 4. Việc còn tồn đọng — cần bạn quyết

**4.1 UI Sửa cho Resource Request / Hiring Request.** Bảng `hiring_request` không có cột riêng cho `title` / `priority` / `neededBy` / `skill`; backend đang **nhồi cả 4 vào một chuỗi text** trong cột `reason`. Muốn form Sửa điền sẵn thì phải viết parser bóc chuỗi đó ra — mà Iter D (tái cấu trúc hiring, mục 2.8 báo cáo audit) sẽ thay chính cái format này, nên parser viết ra là code dùng một lần rồi xoá. Mình chọn không làm form điền sẵn rỗng. Nếu bạn muốn có UI ngay, xác nhận là chấp nhận phần parser sẽ bị bỏ.

**4.2 UI Sửa cho Escalation.** RM **không có trang danh sách escalation nào** (chỉ Director có `DirectorEscalationPage`). Không có chỗ đặt nút Sửa mà không dựng thêm một trang mới — việc này vượt phạm vi "thêm nút".

**4.3 Trùng lặp cần dọn.** `ResourceRequestService` và `ResourceRequirementService` **cùng ghi vào bảng `hiring_request`** — hai cài đặt song song cho cùng một nghiệp vụ. Nên hợp nhất trong Iter D.

**4.4 Hai file code chết** (đã báo ở phiên trước, chưa nhận được quyết định): `features/staff/pages/StaffProfilePage.jsx` (toàn bộ là mock hard-code, không được import ở đâu) và `features/teamLead/components/StaffProfileModal.jsx`.

**4.5 Docs chưa cập nhật** theo yêu cầu. 8 điểm code lệch UCS/FDS đã liệt kê ở §4 báo cáo audit; sau Iter B thì các điểm 1 (leave đổi người duyệt), 2 (allocation có U) và 3 (GBR-01 từ "chặn" thành "cảnh báo + sinh conflict") **đã thành sự thật trong code** nên cần sửa tài liệu sớm, kẻo lần audit sau lại bị tính là sai lệch.

---

## 5. Phụ lục — lấy JWT để test API

```bash
# Đăng nhập
curl -X POST http://localhost:8080/api/auth/login \
  -H "Content-Type: application/json" \
  -d '{"username":"rm","password":"123456"}'
# → { "token": "eyJ...", ... }

# Dùng token
curl -X PUT http://localhost:8080/api/hiring-requirements/1 \
  -H "Authorization: Bearer eyJ..." \
  -H "Content-Type: application/json" \
  -d '{"jobPositionId":1,"jobLevelId":4,"headcount":3,
       "title":"Dev Lead cho PRJ-001","priority":"HIGH",
       "justification":"Bổ sung sau conflict request #8",
       "skills":[{"skillName":"Java","level":"SENIOR","quantity":1}]}'
```

---

## 6. Checklist rút gọn

- [ ] TC-01 — 7 bước validate profile
- [ ] TC-02 — Sửa/huỷ yêu cầu kỹ năng + chốt 403
- [ ] TC-03 — 5 lần từ chối → tự huỷ
- [ ] TC-04 — PM sửa yêu cầu nguồn lực (form điền sẵn đúng)
- [ ] **TC-05 — Cảnh báo đỏ → TL gửi → PM duyệt được → conflict tự sinh → hard block vẫn chặn**
- [ ] TC-06 — TL đổi ứng viên
- [ ] TC-07 — TL duyệt đơn theo team + chốt 403 chéo team
- [ ] TC-08 — RM read-only + xin xem xét lại
- [ ] TC-09 — Staff sửa đơn nghỉ (kể cả bước 5 giữ nguyên ngày)
- [ ] **TC-10a — Chốt trùng lịch với đơn đã duyệt**
- [ ] TC-10b — Tab "Đã duyệt" của Staff
- [ ] TC-11 — 3 endpoint update qua API
