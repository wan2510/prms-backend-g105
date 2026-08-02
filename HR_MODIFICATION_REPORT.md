# PRMS HR Backend — Modification Report

56 files: 35 new, 21 modified. Every change is traced to the documentation
(UCS/PRD/FDS/TDS). Zero parallel architectures: all new classes were confirmed
absent from the codebase (see BACKEND_INDEX.md §8) and follow the existing
conventions (Integer/Long identity PKs, snake_case @Column, `deleted` soft
delete, Lombok, AppException, @PreAuthorize, AuditLog).

> DB note: `spring.jpa.hibernate.ddl-auto=update` creates the 4 new tables
> (skill_update_request, evaluation_schedule, leave_request, import_batch),
> the 2 new staff_member columns and the hiring_request_skill join table on
> first boot. No manual migration required.
> Build note: run `gradlew compileJava` after pulling — Maven Central is
> blocked in my sandbox, so final compilation happens on your machine.

---

## NEW FILES

### Skill-update workflow (UC-05 → UC-15 → UC-42 → UC-17 → UC-16; SCR-05/13/14/15)

**model/entity/SkillUpdateRequest.java** · **repository/SkillUpdateRequestRepository.java**
Reason: TDS defines table `SkillRequest`; UCS names the record type; grep confirmed nothing implements it.
Reused: StaffMember, Skillset, JobLevel FKs; `deleted` soft-delete convention; prePersist pattern.
Impact: new table `skill_update_request`; statuses PENDING→SCHEDULED→REVIEWED→COMPLETED/REJECTED.

**model/entity/EvaluationSchedule.java** · **repository/EvaluationScheduleRepository.java**
Reason: UCS UC-15/42 postconditions name an "EvaluationSchedule record"; absent from codebase.
Impact: new table `evaluation_schedule`; PENDING→ACCEPTED/DECLINED/CANCELLED; ACCEPTED→COMPLETED.

**service/SkillRequestService.java** · **controller/SkillRequestController.java** (`/api/skill-requests`)
Reason: UC-05 (Staff create, BR-01 one open request per skill), UC-52 (HR all / TL team / Staff own per SCR-13), UC-16 (HR approve-and-apply → staff skill/level updated, request COMPLETED; reject → REJECTED).
Reused: CurrentUserService, AuditService, dictionary repos, StaffMemberRepository, AppException, @PreAuthorize role model.

**service/EvaluationScheduleService.java** · **controller/EvaluationScheduleController.java** (`/api/evaluation-schedules`)
Reason: UC-15 (TL schedules; future date BR-01; one PENDING per staff BR-02; team-membership check via Team.teamLead), UC-42 (Staff accept/decline; declined releases the linked request), UC-17 (TL records result on ACCEPTED schedule → request REVIEWED, schedule COMPLETED; one result per schedule BR-01).

**model/dto/skill/** — CreateSkillRequestRequest, SkillRequestDto, TlEvaluationRequest, HrSkillDecisionRequest, CreateEvaluationScheduleRequest, RespondScheduleRequest, EvaluationScheduleDto (7 files)
Reason: no equivalent DTOs existed for these flows; field rules mirror the UCS request-field tables verbatim (max lengths, required flags, enumerated choices).

### Leave workflow (UC-07/08/09; SCR-03/08)

**model/entity/LeaveRequest.java** · **repository/LeaveRequestRepository.java**
Reason: TDS defines `LeaveRecord`; UCS defines the full approval workflow; grep found zero leave functionality (only a hardcoded "on_leave" label in ResourceInventoryService).
Impact: new table `leave_request`; PENDING→APPROVED/REJECTED/CANCELLED; APPROVED rows act as availability markers (`findApprovedInPeriod` for UC-23/UC-39 consumers).

**service/LeaveRequestService.java** · **controller/LeaveRequestController.java** (`/api/leave-requests`)
Reason: UC-09 (Staff create; AF-01 date-order, BR-01 no past start, BR-02/AF-02 overlap rejection), UC-07 (BR-01 scoping: Staff own / RM all + status & date filters), UC-08 (RM decision; BR-01 PENDING-only; SCR-08 mandatory rejection reason; AF-02 approval succeeds with warning listing overlapping active assignments — reuses AssignmentRepository.findActiveByStaff).

**model/dto/leave/** — CreateLeaveRequestRequest, LeaveRequestDto, LeaveDecisionRequest, LeaveDecisionResponse (4 files).

### Import / Export (UC-13/14; SCR-12)

**model/entity/ImportBatch.java** · **repository/ImportBatchRepository.java**
Reason: TDS entity `ImportBatch` [FT-14, FT-20]; absent from codebase.

**service/StaffImportExportService.java**
Reason: UC-13 (export new-staff accounts by creation date range, xlsx/csv, onboarding fields only BR-01, AF-01 empty period → 404, SystemLog entry) and UC-14 (template download; dry-run preview = step 4; confirmed run = steps 5–7 with per-row atomicity BR-02, in-file + DB uniqueness BR-01, dictionary-name validation AF-03, unsupported-format rejection AF-01, error report persisted on ImportBatch).
Reused: PasswordGenerator (same temp-password policy as manual creation), RoleRepository("STAFF"), all dictionary repos, HrStatus, AuditService.

### HR dashboard (UC-39)

**service/HrDashboardService.java** · **controller/HrDashboardController.java** (`GET /api/hr/dashboard`)
Reason: UC-39 BR-01 — HR sees "staffing and skill-request summary" computed live; Admin/Director dashboards existed, HR's did not. Same service pattern as AdminDashboardService.
**model/dto/hr/HrDashboardDto.java**, **model/dto/hr/StaffImportResultDto.java**.

### Shared infrastructure (deduplication — not parallel architecture)

**service/CurrentUserService.java** — extraction of the currentAccount()/currentStaff() helper copy-pasted in 7 services.
**service/AuditService.java** — extraction of the audit() helper copy-pasted in 4 services (identical AuditLog shape).
**util/PasswordGenerator.java** — moved verbatim from StaffManagementService so UC-14 import shares one policy.
**util/HrStatus.java** — canonical status vocabulary; fixes the "Active" vs "ACTIVE" mismatch that made HR-created accounts unable to log in.
**model/dto/common/PagedResponse.java** — generic pagination envelope (UC-06); PaginatedResourceResponse is hard-typed to ResourceInventoryDto and left untouched.

---

## MODIFIED FILES

**model/entity/StaffMember.java**
Reason: UC-01 BR-01 requires a unique Employee Code; FDS SCR-07 shows Phone. Both confirmed absent.
Impact: +`employee_code` (unique) and `phone` columns; nothing removed.

**model/entity/HiringRequest.java**
Reason: UC-49 BR-01 requires ≥1 skillset per hiring request; the DB join table `hiring_request_skill` already existed but was deliberately unmapped (per in-file comment).
Impact: +ManyToMany `requiredSkills` over the existing table.

**service/StaffManagementService.java** (rework)
Reason: UC-01/06 gaps — no BR-01/BR-02 validation, in-memory listing, discarded temp password, mixed-case statuses breaking login, no audit.
Reused: existing repos, DictionaryService entities, new shared services.
Impact: employee-code uniqueness (AF-02 message from UCS), active-dictionary + ≥1-skill enforcement, repo-level filtered/paged `search()`, `detail()`, normalized ACTIVE/TERMINATED + DISABLED account on deactivate, future-assignment cancellation kept, temp password returned once, AuditLog on create/update/toggle.

**controller/StaffManagementController.java**
Impact — API: `GET /api/hr/staff/search` (filters jobLevelId/jobPositionId/skillsetId/status/search + page/size), `GET /{id}`, `GET /export?from&to&format`, `GET /import/template`, `POST /import?dryRun=`, list + teams now readable by RM/TL (SCR-06); all mutations remain HR-only.

**repository/StaffMemberRepository.java** — +findByEmployeeCode…, +search (UC-06 filters, Pageable), +status/created-since counts. 
**repository/UserAccountRepository.java** — +findCreatedBetween (UC-13). 
**repository/HiringRequestRepository.java** — +RM-scoped list (UC-51 BR-01), +duplicate-PENDING check (UC-49 AF-02), +awaiting-HR count.

**model/dto/hr/CreateStaffRequest / UpdateStaffRequest / StaffMemberDto**
Reason: UC-01 request-field table (employee code, phone, required job level/position, ≥1 skill, start ≤ today, max lengths).
Impact: FE must now send `employeeCode` on create/update forms (documented requirement). StaffMemberDto additive: employeeCode, phone, temporaryPassword (create response only).

**model/dto/profile/ProfileDto.java** · **service/ProfileService.java**
Reason: UC-02 step 3 requires job level/position, skillsets and assignment summary; AF-01 requires account-only display for staff-less accounts; status check was case-broken.
Impact — API: `GET /api/profile/me` response enriched (additive).

**service/ResourceRequirementService.java** · **controller/HiringRequirementController.java**
Reason: UC-49 BR-01/AF-01/AF-02 and UC-51 BR-01 were unenforced.
Impact — API: `GET /api/hiring-requirements?status=` now RM-scoped (RM sees own only); create returns 201, validates headcount ≥1 and skills-by-name against the dictionary, folds project into `reason` (same convention as ResourceRequestService), 409 duplicate warning with `confirmDuplicate` override; skills persisted to `hiring_request_skill`; audit via shared AuditService. `HiringRequestDto` + requiredSkillNames.

**model/dto/requirement/CreateResourceRequirementRequest.java**
Reason: validation only — original FE field shape (title, projectId, jobPositionId, neededBy, headcount, justification, priority, skills[{skillName,level,quantity}]) preserved; added @Min(1), @NotBlank justification, @NotEmpty skills, confirmDuplicate.

**service/AuthService.java** — lastLoginAt was only stamped when failedLoginCount ≠ 0; SCR-04's Last Login column never updated on normal logins. Now stamped on every successful login.

**controller/ReportController.java** — UC-41 Allowed Roles are TL/RM/PM/HR; create was TL/PM-only. 
**controller/ConflictController.java** · **service/ConflictService.java** — UC-32 Allowed Roles include HR (read-only, full-list scope like Director); FDS SCR-20 listed fewer roles — UCS Allowed Roles section wins.

**build.gradle.kts** — +org.apache.poi:poi-ooxml:5.2.5 (UC-13/14 xlsx).

---

## Known items for the team

1. Pre-existing duplication: `/api/resource-requests` and `/api/hiring-requirements` both operate on `hiring_request` with near-identical logic. Left untouched (both have live FE consumers); recommend consolidating into ResourceRequirementService in a dedicated refactor.
2. `CreateStaffRequest.employeeCode` is now required (UC-01) — the HR create/edit form must send it.
3. Notifications ("system notifies X") are represented by status-driven lists, consistent with every existing module; no notification infrastructure exists in the backend.
4. TDS-template UUID PKs were not adopted — the live schema and all existing modules use identity PKs; business behavior follows the UCS/PRD.
5. Verification: `gradlew compileJava` must run on your machine (sandbox has no Maven access). Static syntax + full symbol cross-reference checks passed here.
