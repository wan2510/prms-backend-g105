-- ============================================================================
-- PRMS — SEED DEMO: Conflict + Escalation-to-Director (cho buoi demo hoi dong)
-- ----------------------------------------------------------------------------
-- CHAY SAU seed v2 (100 nhan vien). Script nay CHI THEM du lieu nghiep vu de
-- demo vong doi xung dot; KHONG dung toi Azure DevOps (project.azure_project_key
-- = NULL la hop le, khong co loi goi Azure nao khi seed thang vao DB).
--
-- Chay lai duoc nhieu lan: dau script XOA sach du lieu demo cu (nhan dien qua
-- project code 'PRJ-DEMO-%' va conflict co mo ta chua '[SEED-DEMO]').
--
-- 4 vu viec, moi vu chua san mot vai buoc va CO Y BO TRONG buoc cho tung role
-- thao tac truc tiep truoc hoi dong:
--   #A (be4  - Le My Hoa)      : ANALYSING, CHUA co phuong an
--        -> RM/PM/TL demo "Bat dau phan tich / Them phuong an".
--   #B (be9  - Do Xuan Giang)  : ANALYSING, co 2 phuong an, RM da vote 1 phieu
--        -> PM & TL demo "Bo phieu" (Tan thanh / Phan doi).
--   #C (be11 - Duong Minh Hung): RAISING (da trinh len Director), 2 phuong an,
--        PM+TL+RM da vote, escalation PENDING, DIRECTOR CHUA vote/quyet
--        -> Director demo "Tan thanh phuong an" + "Ban hanh phan quyet rang buoc".
--   #D (be6  - To Cong Kien)   : ANALYSING + Director DA quyet (finalDecisionType
--        = ADJUST_TIMELINE, source DIRECTOR), escalation CLOSED
--        -> RM demo "thuc thi" (Sua phan bo / Thay nguoi) roi tu dong.
--
-- Moi nhan su cua 4 vu deu duoc seed PHAN BO THAT gay qua tai (>100%) trong cua
-- so hom nay..+3 ngay, de vu viec OVER_ALLOCATION KHONG bi he thong tu dong dong
-- khi RM/Director mo man danh sach (revaluateOverAllocation chi giu vu viec khi
-- nhan su con that su qua tai).
-- ============================================================================
USE PRMS_DB;
GO
SET NOCOUNT ON;

DECLARE @now  DATETIME2(0) = SYSDATETIME();
DECLARE @now7 DATETIME2(7) = SYSDATETIME();
DECLARE @d0   DATE = CAST(SYSDATETIME() AS DATE);          -- hom nay
DECLARE @d3   DATE = DATEADD(DAY, 3,  CAST(SYSDATETIME() AS DATE)); -- +3 ngay (khoang phan bo)
DECLARE @d30  DATE = DATEADD(DAY, 30, CAST(SYSDATETIME() AS DATE)); -- +30 ngay (timeline du an)

-- ── ID nhan su theo employee_code (seed v2) ────────────────────────────────
DECLARE @pm1 INT = (SELECT staff_id FROM [dbo].[staff] WHERE employee_code = N'PM-001');  -- Dao Hong Uyen (PM)
DECLARE @rm1 INT = (SELECT staff_id FROM [dbo].[staff] WHERE employee_code = N'RM-001');  -- Do Dieu Van (RM)
DECLARE @tl  INT = (SELECT staff_id FROM [dbo].[staff] WHERE employee_code = N'TL-001');  -- Nguyen Quoc Hai (TL backend)
DECLARE @dir INT = (SELECT staff_id FROM [dbo].[staff] WHERE employee_code = N'DIR-001'); -- Giam Doc Dieu Hanh
DECLARE @be4  INT = (SELECT staff_id FROM [dbo].[staff] WHERE employee_code = N'STA-004'); -- Le My Hoa
DECLARE @be6  INT = (SELECT staff_id FROM [dbo].[staff] WHERE employee_code = N'STA-006'); -- To Cong Kien
DECLARE @be9  INT = (SELECT staff_id FROM [dbo].[staff] WHERE employee_code = N'STA-009'); -- Do Xuan Giang
DECLARE @be11 INT = (SELECT staff_id FROM [dbo].[staff] WHERE employee_code = N'STA-011'); -- Duong Minh Hung

DECLARE @jpBE INT = (SELECT job_position_id FROM [dbo].[job_position] WHERE code = N'BACKEND_DEV');
DECLARE @jlMID INT = (SELECT job_level_id FROM [dbo].[job_level] WHERE code = N'MIDDLE');
DECLARE @ptNew INT = (SELECT project_type_id FROM [dbo].[project_type] WHERE code = N'NEW_DEVELOPMENT');

IF @pm1 IS NULL OR @rm1 IS NULL OR @tl IS NULL OR @dir IS NULL
   OR @be4 IS NULL OR @be6 IS NULL OR @be9 IS NULL OR @be11 IS NULL
BEGIN
    RAISERROR(N'Thieu nhan su seed v2 (PM-001/RM-001/TL-001/DIR-001/STA-004/006/009/011). Hay chay seed v2 truoc.', 16, 1);
    RETURN;
END;

-- ============================================================================
-- BUOC 0 — Xoa sach du lieu DEMO cu (chay lai nhieu lan khong bi trung)
-- ============================================================================
DECLARE @demoConflicts TABLE(id BIGINT);
INSERT INTO @demoConflicts(id)
  SELECT conflict_id FROM [dbo].[conflict] WHERE description LIKE N'%[SEED-DEMO]%';

DECLARE @demoProjects TABLE(id BIGINT);
INSERT INTO @demoProjects(id)
  SELECT project_id FROM [dbo].[project] WHERE project_code LIKE N'PRJ-DEMO-%';

DELETE FROM [dbo].[vote]                WHERE conflict_id      IN (SELECT id FROM @demoConflicts);
DELETE FROM [dbo].[resolution_proposal] WHERE conflict_case_id IN (SELECT id FROM @demoConflicts);
DELETE FROM [dbo].[escalation_case]     WHERE conflict_case_id IN (SELECT id FROM @demoConflicts);
DELETE FROM [dbo].[conflict]            WHERE conflict_id      IN (SELECT id FROM @demoConflicts);
DELETE FROM [dbo].[allocation]          WHERE project_id       IN (SELECT id FROM @demoProjects);
DELETE FROM [dbo].[allocation_request]  WHERE project_id       IN (SELECT id FROM @demoProjects);
DELETE FROM [dbo].[project]             WHERE project_id       IN (SELECT id FROM @demoProjects);

-- ============================================================================
-- BUOC 1 — 2 du an demo (KHONG lien ket Azure: azure_project_key = NULL)
-- ============================================================================
INSERT INTO [dbo].[project]
  (project_code, project_name, project_type_id, owner_pm_id, description,
   start_date, end_date, status, azure_project_key, is_deleted, created_at)
VALUES (N'PRJ-DEMO-A', N'Dự án Demo Alpha', @ptNew, @pm1,
   N'Dự án demo phục vụ kịch bản xung đột phân bổ. [SEED-DEMO]',
   @d0, @d30, N'ACTIVE', NULL, 0, @now);
DECLARE @pA BIGINT = SCOPE_IDENTITY();

INSERT INTO [dbo].[project]
  (project_code, project_name, project_type_id, owner_pm_id, description,
   start_date, end_date, status, azure_project_key, is_deleted, created_at)
VALUES (N'PRJ-DEMO-B', N'Dự án Demo Beta', @ptNew, @pm1,
   N'Dự án demo phục vụ kịch bản xung đột phân bổ. [SEED-DEMO]',
   @d0, @d30, N'ACTIVE', NULL, 0, @now);
DECLARE @pB BIGINT = SCOPE_IDENTITY();

-- ============================================================================
-- BUOC 2 — resolve_way cho cac loai phuong an (vote.resolve_way_id NOT NULL)
--   Code = Resolution Type (dung voi ensureResolveWay cua backend).
-- ============================================================================
INSERT INTO [dbo].[resolve_way](code, name, description, is_active, created_at)
SELECT v.code, v.name, v.name, 1, @now
FROM (VALUES
  (N'ADJUST_TIMELINE',      N'Điều chỉnh timeline'),
  (N'REBALANCE_ALLOCATION', N'Cân bằng lại % phân bổ'),
  (N'SUBSTITUTE_STAFF',     N'Thay thế nhân sự')
) v(code, name)
WHERE NOT EXISTS (SELECT 1 FROM [dbo].[resolve_way] x WHERE x.code = v.code);

DECLARE @rwAdjust  INT = (SELECT resolve_way_id FROM [dbo].[resolve_way] WHERE code = N'ADJUST_TIMELINE');
DECLARE @rwRebal   INT = (SELECT resolve_way_id FROM [dbo].[resolve_way] WHERE code = N'REBALANCE_ALLOCATION');
DECLARE @rwSubst   INT = (SELECT resolve_way_id FROM [dbo].[resolve_way] WHERE code = N'SUBSTITUTE_STAFF');

-- ============================================================================
-- BUOC 3 — Phan bo THAT gay qua tai cho 4 nhan su (moi nguoi 2 phan bo chong lich)
--   allocation.allocation_request_id PHAI khac NULL thi moi tinh vao "muc giu cho".
-- ============================================================================
-- Helper: tao 1 allocation_request (ALLOCATED) + 1 allocation (CONFIRMED) cho 1 nguoi
--   -> lam tay tung cai vi T-SQL khong co procedure inline trong 1 batch.

-- be4: 60% (Alpha) + 70% (Beta) = 130%
INSERT INTO [dbo].[allocation_request]
  (project_id, requested_by_pm_id, requested_staff_id, reviewed_by_tl_id, job_position_id, job_level_id,
   quantity, effort_percent, start_date, end_date, status, is_deleted, created_at)
VALUES (@pA, @pm1, @be4, @tl, @jpBE, @jlMID, 1, 60.00, @d0, @d3, N'ALLOCATED', 0, @now);
DECLARE @arBe4A BIGINT = SCOPE_IDENTITY();
INSERT INTO [dbo].[allocation]
  (allocation_request_id, staff_id, project_id, effort_percent, start_date, end_date, status, azure_sync_status, is_deleted, created_at)
VALUES (@arBe4A, @be4, @pA, 60.00, @d0, @d3, N'CONFIRMED', N'NOT_REQUIRED', 0, @now);

INSERT INTO [dbo].[allocation_request]
  (project_id, requested_by_pm_id, requested_staff_id, reviewed_by_tl_id, job_position_id, job_level_id,
   quantity, effort_percent, start_date, end_date, status, is_deleted, created_at)
VALUES (@pB, @pm1, @be4, @tl, @jpBE, @jlMID, 1, 70.00, @d0, @d3, N'ALLOCATED', 0, @now);
DECLARE @arBe4B BIGINT = SCOPE_IDENTITY();
INSERT INTO [dbo].[allocation]
  (allocation_request_id, staff_id, project_id, effort_percent, start_date, end_date, status, azure_sync_status, is_deleted, created_at)
VALUES (@arBe4B, @be4, @pB, 70.00, @d0, @d3, N'CONFIRMED', N'NOT_REQUIRED', 0, @now);

-- be9: 80% + 55% = 135%
INSERT INTO [dbo].[allocation_request]
  (project_id, requested_by_pm_id, requested_staff_id, reviewed_by_tl_id, job_position_id, job_level_id,
   quantity, effort_percent, start_date, end_date, status, is_deleted, created_at)
VALUES (@pA, @pm1, @be9, @tl, @jpBE, @jlMID, 1, 80.00, @d0, @d3, N'ALLOCATED', 0, @now);
DECLARE @arBe9A BIGINT = SCOPE_IDENTITY();
INSERT INTO [dbo].[allocation]
  (allocation_request_id, staff_id, project_id, effort_percent, start_date, end_date, status, azure_sync_status, is_deleted, created_at)
VALUES (@arBe9A, @be9, @pA, 80.00, @d0, @d3, N'CONFIRMED', N'NOT_REQUIRED', 0, @now);

INSERT INTO [dbo].[allocation_request]
  (project_id, requested_by_pm_id, requested_staff_id, reviewed_by_tl_id, job_position_id, job_level_id,
   quantity, effort_percent, start_date, end_date, status, is_deleted, created_at)
VALUES (@pB, @pm1, @be9, @tl, @jpBE, @jlMID, 1, 55.00, @d0, @d3, N'ALLOCATED', 0, @now);
DECLARE @arBe9B BIGINT = SCOPE_IDENTITY();
INSERT INTO [dbo].[allocation]
  (allocation_request_id, staff_id, project_id, effort_percent, start_date, end_date, status, azure_sync_status, is_deleted, created_at)
VALUES (@arBe9B, @be9, @pB, 55.00, @d0, @d3, N'CONFIRMED', N'NOT_REQUIRED', 0, @now);

-- be6: 90% + 55% = 145%
INSERT INTO [dbo].[allocation_request]
  (project_id, requested_by_pm_id, requested_staff_id, reviewed_by_tl_id, job_position_id, job_level_id,
   quantity, effort_percent, start_date, end_date, status, is_deleted, created_at)
VALUES (@pA, @pm1, @be6, @tl, @jpBE, @jlMID, 1, 90.00, @d0, @d3, N'ALLOCATED', 0, @now);
DECLARE @arBe6A BIGINT = SCOPE_IDENTITY();
INSERT INTO [dbo].[allocation]
  (allocation_request_id, staff_id, project_id, effort_percent, start_date, end_date, status, azure_sync_status, is_deleted, created_at)
VALUES (@arBe6A, @be6, @pA, 90.00, @d0, @d3, N'CONFIRMED', N'NOT_REQUIRED', 0, @now);

INSERT INTO [dbo].[allocation_request]
  (project_id, requested_by_pm_id, requested_staff_id, reviewed_by_tl_id, job_position_id, job_level_id,
   quantity, effort_percent, start_date, end_date, status, is_deleted, created_at)
VALUES (@pB, @pm1, @be6, @tl, @jpBE, @jlMID, 1, 55.00, @d0, @d3, N'ALLOCATED', 0, @now);
DECLARE @arBe6B BIGINT = SCOPE_IDENTITY();
INSERT INTO [dbo].[allocation]
  (allocation_request_id, staff_id, project_id, effort_percent, start_date, end_date, status, azure_sync_status, is_deleted, created_at)
VALUES (@arBe6B, @be6, @pB, 55.00, @d0, @d3, N'CONFIRMED', N'NOT_REQUIRED', 0, @now);

-- be11: 75% + 87.5% = 162.5% (giong kich ban that trong anh)
INSERT INTO [dbo].[allocation_request]
  (project_id, requested_by_pm_id, requested_staff_id, reviewed_by_tl_id, job_position_id, job_level_id,
   quantity, effort_percent, start_date, end_date, status, is_deleted, created_at)
VALUES (@pA, @pm1, @be11, @tl, @jpBE, @jlMID, 1, 75.00, @d0, @d3, N'ALLOCATED', 0, @now);
DECLARE @arBe11A BIGINT = SCOPE_IDENTITY();
INSERT INTO [dbo].[allocation]
  (allocation_request_id, staff_id, project_id, effort_percent, start_date, end_date, status, azure_sync_status, is_deleted, created_at)
VALUES (@arBe11A, @be11, @pA, 75.00, @d0, @d3, N'CONFIRMED', N'NOT_REQUIRED', 0, @now);

INSERT INTO [dbo].[allocation_request]
  (project_id, requested_by_pm_id, requested_staff_id, reviewed_by_tl_id, job_position_id, job_level_id,
   quantity, effort_percent, start_date, end_date, status, is_deleted, created_at)
VALUES (@pB, @pm1, @be11, @tl, @jpBE, @jlMID, 1, 87.50, @d0, @d3, N'ALLOCATED', 0, @now);
DECLARE @arBe11B BIGINT = SCOPE_IDENTITY();
INSERT INTO [dbo].[allocation]
  (allocation_request_id, staff_id, project_id, effort_percent, start_date, end_date, status, azure_sync_status, is_deleted, created_at)
VALUES (@arBe11B, @be11, @pB, 87.50, @d0, @d3, N'CONFIRMED', N'NOT_REQUIRED', 0, @now);

-- ============================================================================
-- VU VIEC #A — be4 — ANALYSING, CHUA co phuong an (RM/PM/TL demo "Them phuong an")
-- ============================================================================
INSERT INTO [dbo].[conflict]
  (affected_staff_id, detected_by_id, conflict_type, status, description, detected_at, created_at)
VALUES (@be4, @rm1, N'OVER_ALLOCATION', N'ANALYSING',
   N'Nhân sự Lê Mỹ Hoa bị over-allocated (đỉnh tải 130%). [SEED-DEMO] [A: chưa có phương án]',
   @now, @now);
-- (khong tao proposal/vote: de trong cho RM/PM/TL demo)

-- ============================================================================
-- VU VIEC #B — be9 — ANALYSING, 2 phuong an, RM da vote 1 phieu
--   (PM & TL demo bo phieu)
-- ============================================================================
INSERT INTO [dbo].[conflict]
  (affected_staff_id, detected_by_id, conflict_type, status, description, detected_at, created_at)
VALUES (@be9, @rm1, N'OVER_ALLOCATION', N'ANALYSING',
   N'Nhân sự Đỗ Xuân Giang bị over-allocated (đỉnh tải 135%). [SEED-DEMO] [B: đang bỏ phiếu]',
   @now, @now);
DECLARE @cB BIGINT = SCOPE_IDENTITY();

INSERT INTO [dbo].[resolution_proposal]
  (conflict_case_id, proposed_by_id, option_type, description, response_status, created_at)
VALUES (@cB, @pm1, N'REBALANCE_ALLOCATION',
   N'Giảm % phân bổ ở Dự án Demo Beta xuống 40% để tổng tải về dưới trần.', N'Pending', @now7);
DECLARE @cB_p1 BIGINT = SCOPE_IDENTITY();

INSERT INTO [dbo].[resolution_proposal]
  (conflict_case_id, proposed_by_id, option_type, description, response_status, created_at)
VALUES (@cB, @rm1, N'ADJUST_TIMELINE',
   N'Lùi mốc bắt đầu của Dự án Demo Alpha để hai giai đoạn không chồng nhau.', N'Pending', @now7);
DECLARE @cB_p2 BIGINT = SCOPE_IDENTITY();

-- RM da bo 1 phieu (moi nguoi chi 1 phieu / vu viec do uq_vote_conflict_voter)
INSERT INTO [dbo].[vote]
  (conflict_id, resolve_way_id, voter_staff_id, decision, proposal_id, comment, voted_at)
VALUES (@cB, @rwRebal, @rm1, N'AGREE', @cB_p1, N'RM ủng hộ cân bằng lại phân bổ.', @now);
-- (PM & TL CHUA vote: de trong cho demo)

-- ============================================================================
-- VU VIEC #C — be11 — RAISING (da trinh len Director), 2 phuong an,
--   PM+TL+RM da vote (Tan thanh: 3), escalation PENDING, DIRECTOR CHUA quyet.
--   (Director demo: Tan thanh phuong an + Ban hanh phan quyet rang buoc)
-- ============================================================================
INSERT INTO [dbo].[conflict]
  (affected_staff_id, detected_by_id, conflict_type, status, description, detected_at, created_at)
VALUES (@be11, @rm1, N'OVER_ALLOCATION', N'RAISING',
   N'Nhân sự Dương Minh Hùng bị over-allocated (đỉnh tải 162.5%). [SEED-DEMO] [C: đã trình lên Director]',
   @now, @now);
DECLARE @cC BIGINT = SCOPE_IDENTITY();

INSERT INTO [dbo].[resolution_proposal]
  (conflict_case_id, proposed_by_id, option_type, description, response_status, created_at)
VALUES (@cC, @rm1, N'ADJUST_TIMELINE',
   N'Điều chỉnh timeline: lùi giai đoạn của một dự án để giãn tải cho Dương Minh Hùng.', N'Pending', @now7);
DECLARE @cC_p1 BIGINT = SCOPE_IDENTITY();

INSERT INTO [dbo].[resolution_proposal]
  (conflict_case_id, proposed_by_id, option_type, description, response_status, created_at)
VALUES (@cC, @pm1, N'REBALANCE_ALLOCATION',
   N'Cân bằng lại % phân bổ và bổ sung một nhân sự khác chia tải.', N'Pending', @now7);
DECLARE @cC_p2 BIGINT = SCOPE_IDENTITY();

-- PM + TL + RM deu Tan thanh phuong an "Dieu chinh timeline" (=> Tan thanh: 3).
-- DIRECTOR CHUA bo phieu -> de trong cho demo.
INSERT INTO [dbo].[vote] (conflict_id, resolve_way_id, voter_staff_id, decision, proposal_id, comment, voted_at)
VALUES (@cC, @rwAdjust, @pm1, N'AGREE', @cC_p1, N'PM: điều chỉnh timeline hợp lý nhất.', @now);
INSERT INTO [dbo].[vote] (conflict_id, resolve_way_id, voter_staff_id, decision, proposal_id, comment, voted_at)
VALUES (@cC, @rwAdjust, @tl,  N'AGREE', @cC_p1, N'TL: đồng ý giãn tiến độ.', @now);
INSERT INTO [dbo].[vote] (conflict_id, resolve_way_id, voter_staff_id, decision, proposal_id, comment, voted_at)
VALUES (@cC, @rwAdjust, @rm1, N'AGREE', @cC_p1, N'RM: đồng ý, trình Director quyết.', @now);

-- Ho so escalation dang cho Director xu ly (PENDING). recommended_option de trong
-- (theo huong nghiep vu moi: Director bo phieu chu khong duyet phuong an dat san).
INSERT INTO [dbo].[escalation_case]
  (conflict_case_id, created_by_rm_id, status, final_analysis, recommended_option, created_at)
VALUES (@cC, @rm1, N'PENDING',
   N'Nhân sự Dương Minh Hùng vượt trần 162.5% ở khoảng ' + CONVERT(NVARCHAR(10), @d0, 103)
   + N' → ' + CONVERT(NVARCHAR(10), @d3, 103)
   + N'. Đã bàn 2 phương án, cần Director quyết hướng xử lý.',
   NULL, @now7);

-- ============================================================================
-- VU VIEC #D — be6 — ANALYSING + Director DA quyet (Final Decision = ADJUST_TIMELINE,
--   source DIRECTOR). escalation CLOSED. (RM demo thuc thi: Sua phan bo / Thay nguoi)
-- ============================================================================
INSERT INTO [dbo].[conflict]
  (affected_staff_id, detected_by_id, director_id, conflict_type, status, description,
   rm_analysis, director_decision, detected_at, decided_at, created_at,
   final_decision_at, final_decision_source, final_decision_type, final_decision_by_id)
VALUES (@be6, @rm1, @dir, N'OVER_ALLOCATION', N'ANALYSING',
   N'Nhân sự Tô Công Kiên bị over-allocated (đỉnh tải 145%). [SEED-DEMO] [D: Director đã quyết - RM thực thi]',
   N'[Phương án cuối] Director quyết định: Điều chỉnh timeline — Giãn tiến độ dự án Alpha cho Tô Công Kiên.',
   N'Chốt phương án: Điều chỉnh timeline. RM thực thi điều chỉnh phân bổ cho phù hợp.',
   @now, @now, @now,
   @now7, N'DIRECTOR', N'ADJUST_TIMELINE', @dir);
DECLARE @cD BIGINT = SCOPE_IDENTITY();

INSERT INTO [dbo].[resolution_proposal]
  (conflict_case_id, proposed_by_id, option_type, description, response_status, created_at)
VALUES (@cD, @rm1, N'ADJUST_TIMELINE',
   N'Điều chỉnh timeline: giãn tiến độ Dự án Demo Alpha để giảm tải.', N'Accepted', @now7);
DECLARE @cD_p1 BIGINT = SCOPE_IDENTITY();

INSERT INTO [dbo].[resolution_proposal]
  (conflict_case_id, proposed_by_id, option_type, description, response_status, created_at)
VALUES (@cD, @tl, N'SUBSTITUTE_STAFF',
   N'Thay thế nhân sự: chuyển một phần việc cho đồng nghiệp cùng team.', N'Pending', @now7);
DECLARE @cD_p2 BIGINT = SCOPE_IDENTITY();

-- PM + TL + RM + DIRECTOR deu Tan thanh phuong an ADJUST_TIMELINE
-- (Director da bo phieu -> "Giam doc da chon" + finalDecisionType khop).
INSERT INTO [dbo].[vote] (conflict_id, resolve_way_id, voter_staff_id, decision, proposal_id, comment, voted_at)
VALUES (@cD, @rwAdjust, @pm1, N'AGREE', @cD_p1, N'PM đồng ý.', @now);
INSERT INTO [dbo].[vote] (conflict_id, resolve_way_id, voter_staff_id, decision, proposal_id, comment, voted_at)
VALUES (@cD, @rwAdjust, @tl,  N'AGREE', @cD_p1, N'TL đồng ý.', @now);
INSERT INTO [dbo].[vote] (conflict_id, resolve_way_id, voter_staff_id, decision, proposal_id, comment, voted_at)
VALUES (@cD, @rwAdjust, @rm1, N'AGREE', @cD_p1, N'RM đồng ý.', @now);
INSERT INTO [dbo].[vote] (conflict_id, resolve_way_id, voter_staff_id, decision, proposal_id, comment, voted_at)
VALUES (@cD, @rwAdjust, @dir, N'AGREE', @cD_p1, N'Giám đốc chốt phương án điều chỉnh timeline.', @now);

-- Ho so escalation da DONG (Director da quyet). director_decision + decision_at.
INSERT INTO [dbo].[escalation_case]
  (conflict_case_id, created_by_rm_id, status, final_analysis, director_decision, recommended_option, decision_at, created_at)
VALUES (@cD, @rm1, N'CLOSED',
   N'Nhân sự Tô Công Kiên vượt trần 145%. RM trình Director quyết hướng xử lý.',
   N'[ĐỒNG Ý] Điều chỉnh timeline — RM thực thi điều chỉnh phân bổ.',
   NULL, @now7, @now7);

-- ============================================================================
-- TONG KET
-- ============================================================================
PRINT N'=== Seed DEMO conflict/escalation xong ===';
SELECT c.conflict_id AS [#], s.full_name AS [Nhan vien], c.status AS [Trang thai],
       c.final_decision_type AS [FinalDecision],
       (SELECT COUNT(*) FROM [dbo].[resolution_proposal] p WHERE p.conflict_case_id=c.conflict_id) AS [So phuong an],
       (SELECT COUNT(*) FROM [dbo].[vote] v WHERE v.conflict_id=c.conflict_id) AS [So phieu],
       (SELECT COUNT(*) FROM [dbo].[escalation_case] e WHERE e.conflict_case_id=c.conflict_id) AS [Escalation],
       LEFT(c.description, 120) AS [Ghi chu demo]
FROM [dbo].[conflict] c
JOIN [dbo].[staff] s ON s.staff_id = c.affected_staff_id
WHERE c.description LIKE N'%[SEED-DEMO]%'
ORDER BY c.conflict_id;
GO
