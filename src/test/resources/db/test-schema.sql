-- 1. ACCOUNT / STAFF / ORGANIZATION
-- INT IDENTITY: small/stable entities
-- ============================================================

CREATE TABLE [role] (
    role_id        INT IDENTITY(1,1) NOT NULL,
    code           NVARCHAR(50)      NOT NULL,
    name           NVARCHAR(100)     NOT NULL,
    description    NVARCHAR(500)     NULL,
    is_active      BIT               NOT NULL DEFAULT 1,
    created_at     DATETIME2(0)      NOT NULL DEFAULT SYSDATETIME(),
    updated_at     DATETIME2(0)      NULL,
    CONSTRAINT pk_role PRIMARY KEY (role_id),
    CONSTRAINT uq_role_code UNIQUE (code)
);
GO

CREATE TABLE [department] (
    department_id   INT IDENTITY(1,1) NOT NULL,
    code            NVARCHAR(50)      NOT NULL,
    name            NVARCHAR(150)     NOT NULL,
    leader_staff_id INT               NULL,
    description     NVARCHAR(500)     NULL,
    is_active       BIT               NOT NULL DEFAULT 1,
    is_deleted      BIT               NOT NULL DEFAULT 0,   -- BO SUNG CHO TEST: entity Team.deleted map toi cot nay nhung PRMS_Database.sql KHONG CO (chi co is_active) -> lech schema that, can bao lai team.
    created_at      DATETIME2(0)      NOT NULL DEFAULT SYSDATETIME(),
    updated_at      DATETIME2(0)      NULL,
    CONSTRAINT pk_department PRIMARY KEY (department_id),
    CONSTRAINT uq_department_code UNIQUE (code)
);
GO

CREATE TABLE [job_level] (
    job_level_id INT IDENTITY(1,1) NOT NULL,
    code         NVARCHAR(50)      NOT NULL,
    name         NVARCHAR(100)     NOT NULL,
    description  NVARCHAR(500)     NULL,
    sort_order   INT               NOT NULL DEFAULT 0,
    is_active    BIT               NOT NULL DEFAULT 1,
    created_at   DATETIME2(0)      NOT NULL DEFAULT SYSDATETIME(),
    updated_at   DATETIME2(0)      NULL,
    CONSTRAINT pk_job_level PRIMARY KEY (job_level_id),
    CONSTRAINT uq_job_level_code UNIQUE (code)
);
GO

CREATE TABLE [job_position] (
    job_position_id INT IDENTITY(1,1) NOT NULL,
    code            NVARCHAR(50)      NOT NULL,
    name            NVARCHAR(150)     NOT NULL,
    description     NVARCHAR(500)     NULL,
    is_active       BIT               NOT NULL DEFAULT 1,
    created_at      DATETIME2(0)      NOT NULL DEFAULT SYSDATETIME(),
    updated_at      DATETIME2(0)      NULL,
    CONSTRAINT pk_job_position PRIMARY KEY (job_position_id),
    CONSTRAINT uq_job_position_code UNIQUE (code)
);
GO

CREATE TABLE [skill_set] (
    skill_id     INT IDENTITY(1,1) NOT NULL,
    code         NVARCHAR(50)      NOT NULL,
    name         NVARCHAR(150)     NOT NULL,
    category     NVARCHAR(100)     NULL,
    description  NVARCHAR(500)     NULL,
    is_active    BIT               NOT NULL DEFAULT 1,
    created_at   DATETIME2(0)      NOT NULL DEFAULT SYSDATETIME(),
    updated_at   DATETIME2(0)      NULL,
    CONSTRAINT pk_skill_set PRIMARY KEY (skill_id),
    CONSTRAINT uq_skill_set_code UNIQUE (code)
);
GO

CREATE TABLE [staff] (
    staff_id        INT IDENTITY(1,1) NOT NULL,
    employee_code   NVARCHAR(50)      NOT NULL,
    full_name       NVARCHAR(200)     NOT NULL,
    email           NVARCHAR(254)     NOT NULL,
    phone           NVARCHAR(30)      NULL,
    department_id   INT               NULL,
    department      NVARCHAR(150)     NULL,   -- BỔ SUNG CHO TEST: entity StaffMember.department (String)
                                                -- map tới cột này nhưng PRMS_Database.sql KHÔNG CÓ cột
                                                -- này (chỉ có department_id FK) -> lệch schema thật, cần
                                                -- báo lại team kiểm tra DB thật có bị thiếu cột này không.
    job_level_id    INT               NULL,
    job_position_id INT               NULL,
    contract_type   NVARCHAR(30)      NOT NULL DEFAULT N'FULL_TIME',
    active_from     DATE              NOT NULL,
    active_to       DATE              NULL,
    status          NVARCHAR(30)      NOT NULL DEFAULT N'ACTIVE',
    is_deleted      BIT               NOT NULL DEFAULT 0,
    created_at      DATETIME2(0)      NOT NULL DEFAULT SYSDATETIME(),
    updated_at      DATETIME2(0)      NULL,
    CONSTRAINT pk_staff PRIMARY KEY (staff_id),
    CONSTRAINT uq_staff_employee_code UNIQUE (employee_code),
    CONSTRAINT uq_staff_email UNIQUE (email),
    CONSTRAINT fk_staff_department FOREIGN KEY (department_id) REFERENCES [department](department_id),
    CONSTRAINT fk_staff_job_level FOREIGN KEY (job_level_id) REFERENCES [job_level](job_level_id),
    CONSTRAINT fk_staff_job_position FOREIGN KEY (job_position_id) REFERENCES [job_position](job_position_id),
    CONSTRAINT chk_staff_contract CHECK (contract_type IN (N'FULL_TIME',N'PART_TIME',N'CONTRACTOR',N'INTERN',N'FREELANCE')),
    CONSTRAINT chk_staff_status CHECK (status IN (N'ACTIVE',N'INACTIVE',N'ON_LEAVE',N'RESIGNED',N'TERMINATED')),
    CONSTRAINT chk_staff_active_dates CHECK (active_to IS NULL OR active_to >= active_from)
);
GO

ALTER TABLE [department]
    ADD CONSTRAINT fk_department_leader_staff
    FOREIGN KEY (leader_staff_id) REFERENCES [staff](staff_id);
GO

CREATE TABLE [account] (
    account_id         INT IDENTITY(1,1) NOT NULL,
    staff_id           INT               NULL,
    role_id            INT               NOT NULL,
    username           NVARCHAR(100)     NOT NULL,
    email              NVARCHAR(254)     NOT NULL,
    password_hash      NVARCHAR(512)     NULL,
    auth_method        NVARCHAR(30)      NOT NULL DEFAULT N'LOCAL',
    status             NVARCHAR(30)      NOT NULL DEFAULT N'ACTIVE',
    failed_login_count INT               NOT NULL DEFAULT 0,
    last_login_at      DATETIME2(0)      NULL,
    is_deleted         BIT               NOT NULL DEFAULT 0,
    created_at         DATETIME2(0)      NOT NULL DEFAULT SYSDATETIME(),
    updated_at         DATETIME2(0)      NULL,
    CONSTRAINT pk_account PRIMARY KEY (account_id),
    CONSTRAINT uq_account_staff UNIQUE (staff_id),
    CONSTRAINT uq_account_username UNIQUE (username),
    CONSTRAINT uq_account_email UNIQUE (email),
    CONSTRAINT fk_account_staff FOREIGN KEY (staff_id) REFERENCES [staff](staff_id),
    CONSTRAINT fk_account_role FOREIGN KEY (role_id) REFERENCES [role](role_id),
    CONSTRAINT chk_account_auth_method CHECK (auth_method IN (N'LOCAL',N'AZURE_AD',N'GOOGLE',N'SAML')),
    CONSTRAINT chk_account_status CHECK (status IN (N'ACTIVE',N'LOCKED',N'DISABLED',N'PENDING_ACTIVATION')),
    CONSTRAINT chk_account_failed_login CHECK (failed_login_count >= 0)
);
GO

-- ============================================================
-- 2. DICTIONARY TABLES
-- ============================================================

CREATE TABLE [project_type] (
    project_type_id INT IDENTITY(1,1) NOT NULL,
    code            NVARCHAR(50)      NOT NULL,
    name            NVARCHAR(100)     NOT NULL,
    description     NVARCHAR(500)     NULL,
    is_active       BIT               NOT NULL DEFAULT 1,
    created_at      DATETIME2(0)      NOT NULL DEFAULT SYSDATETIME(),
    updated_at      DATETIME2(0)      NULL,
    CONSTRAINT pk_project_type PRIMARY KEY (project_type_id),
    CONSTRAINT uq_project_type_code UNIQUE (code)
);
GO

CREATE TABLE [report_type] (
    report_type_id INT IDENTITY(1,1) NOT NULL,
    code           NVARCHAR(50)      NOT NULL,
    name           NVARCHAR(150)     NOT NULL,
    description    NVARCHAR(500)     NULL,
    is_active      BIT               NOT NULL DEFAULT 1,
    created_at     DATETIME2(0)      NOT NULL DEFAULT SYSDATETIME(),
    updated_at     DATETIME2(0)      NULL,
    CONSTRAINT pk_report_type PRIMARY KEY (report_type_id),
    CONSTRAINT uq_report_type_code UNIQUE (code)
);
GO

CREATE TABLE [resolve_way] (
    resolve_way_id INT IDENTITY(1,1) NOT NULL,
    code           NVARCHAR(50)      NOT NULL,
    name           NVARCHAR(150)     NOT NULL,
    description    NVARCHAR(500)     NULL,
    is_active      BIT               NOT NULL DEFAULT 1,
    created_at     DATETIME2(0)      NOT NULL DEFAULT SYSDATETIME(),
    updated_at     DATETIME2(0)      NULL,
    CONSTRAINT pk_resolve_way PRIMARY KEY (resolve_way_id),
    CONSTRAINT uq_resolve_way_code UNIQUE (code)
);
GO

-- ============================================================
-- 3. PROJECT / SCOPE / MILESTONE / SKILL / TASK
-- BIGINT IDENTITY: business data grows over time
-- ============================================================

CREATE TABLE [project] (
    project_id       BIGINT IDENTITY(1,1) NOT NULL,
    project_code     NVARCHAR(50)         NOT NULL,
    project_name     NVARCHAR(250)        NOT NULL,
    project_type_id  INT                  NOT NULL,
    owner_pm_id      INT                  NOT NULL,
    description      NVARCHAR(MAX)        NULL,
    start_date       DATE                 NULL,
    end_date         DATE                 NULL,
    status           NVARCHAR(30)         NOT NULL DEFAULT N'CREATED',
    azure_project_key NVARCHAR(200)       NULL,
    is_deleted       BIT                  NOT NULL DEFAULT 0,
    created_at       DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    updated_at       DATETIME2(0)         NULL,
    CONSTRAINT pk_project PRIMARY KEY (project_id),
    CONSTRAINT uq_project_code UNIQUE (project_code),
    CONSTRAINT fk_project_type FOREIGN KEY (project_type_id) REFERENCES [project_type](project_type_id),
    CONSTRAINT fk_project_owner_pm FOREIGN KEY (owner_pm_id) REFERENCES [staff](staff_id),
    CONSTRAINT chk_project_status CHECK (status IN (N'CREATED',N'PENDING',N'ACTIVE',N'DELAYED',N'CANCELLED',N'FULFILLED',N'REACTIVATED')),
    CONSTRAINT chk_project_dates CHECK (end_date IS NULL OR start_date IS NULL OR end_date >= start_date)
);
GO

CREATE TABLE [project_scope] (
    scope_id     BIGINT IDENTITY(1,1) NOT NULL,
    project_id   BIGINT               NOT NULL,
    scope_name   NVARCHAR(200)        NOT NULL,
    description  NVARCHAR(MAX)        NULL,
    status       NVARCHAR(30)         NOT NULL DEFAULT N'IN_SCOPE',
    created_at   DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    updated_at   DATETIME2(0)         NULL,
    CONSTRAINT pk_project_scope PRIMARY KEY (scope_id),
    CONSTRAINT fk_scope_project FOREIGN KEY (project_id) REFERENCES [project](project_id),
    CONSTRAINT chk_scope_status CHECK (status IN (N'IN_SCOPE',N'OUT_OF_SCOPE',N'CHANGED'))
);
GO

CREATE TABLE [project_milestone] (
    milestone_id   BIGINT IDENTITY(1,1) NOT NULL,
    project_id     BIGINT               NOT NULL,
    milestone_name NVARCHAR(200)        NOT NULL,
    description    NVARCHAR(MAX)        NULL,
    start_date     DATE                 NOT NULL,   -- CHANGED: From-To thay cho due_date (1 project nhiều milestone)
    end_date       DATE                 NOT NULL,   -- CHANGED
    completed_at   DATETIME2(0)         NULL,
    status         NVARCHAR(30)         NOT NULL DEFAULT N'PENDING',
    created_at     DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    updated_at     DATETIME2(0)         NULL,
    CONSTRAINT pk_project_milestone PRIMARY KEY (milestone_id),
    CONSTRAINT fk_milestone_project FOREIGN KEY (project_id) REFERENCES [project](project_id),
    CONSTRAINT chk_milestone_status CHECK (status IN (N'PENDING',N'IN_PROGRESS',N'COMPLETED',N'DELAYED',N'CANCELLED')),
    CONSTRAINT chk_milestone_dates CHECK (end_date >= start_date)   -- ADDED: From-To hợp lệ
);
GO

CREATE TABLE [project_skill_requirement] (
    project_skill_requirement_id BIGINT IDENTITY(1,1) NOT NULL,
    project_id        BIGINT        NOT NULL,
    skill_id          INT           NOT NULL,
    required_level_id INT           NULL,
    quantity          INT           NOT NULL DEFAULT 1,
    is_required       BIT           NOT NULL DEFAULT 1,
    note              NVARCHAR(500) NULL,
    created_at        DATETIME2(0)  NOT NULL DEFAULT SYSDATETIME(),
    CONSTRAINT pk_project_skill_requirement PRIMARY KEY (project_skill_requirement_id),
    CONSTRAINT fk_psr_project FOREIGN KEY (project_id) REFERENCES [project](project_id),
    CONSTRAINT fk_psr_skill FOREIGN KEY (skill_id) REFERENCES [skill_set](skill_id),
    CONSTRAINT fk_psr_level FOREIGN KEY (required_level_id) REFERENCES [job_level](job_level_id),
    CONSTRAINT chk_psr_quantity CHECK (quantity > 0),
    CONSTRAINT uq_psr_project_skill_level UNIQUE (project_id, skill_id, required_level_id)
);
GO

CREATE TABLE [task] (
    task_id        BIGINT IDENTITY(1,1) NOT NULL,
    project_id     BIGINT               NOT NULL,
    assigned_staff_id INT               NULL,
    title          NVARCHAR(250)        NOT NULL,
    description    NVARCHAR(MAX)        NULL,
    priority       NVARCHAR(20)         NOT NULL DEFAULT N'MEDIUM',
    start_date     DATE                 NULL,
    due_date       DATE                 NULL,
    status         NVARCHAR(30)         NOT NULL DEFAULT N'PENDING',
    created_by_pm_id INT                NULL,
    is_deleted     BIT                  NOT NULL DEFAULT 0,
    created_at     DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    updated_at     DATETIME2(0)         NULL,
    CONSTRAINT pk_task PRIMARY KEY (task_id),
    CONSTRAINT fk_task_project FOREIGN KEY (project_id) REFERENCES [project](project_id),
    CONSTRAINT fk_task_assigned_staff FOREIGN KEY (assigned_staff_id) REFERENCES [staff](staff_id),
    CONSTRAINT fk_task_created_by_pm FOREIGN KEY (created_by_pm_id) REFERENCES [staff](staff_id),
    CONSTRAINT chk_task_priority CHECK (priority IN (N'LOW',N'MEDIUM',N'HIGH',N'CRITICAL')),
    CONSTRAINT chk_task_status CHECK (status IN (N'PENDING',N'RECEIVED',N'REQUESTING',N'CHECKED',N'SUBMITTED',N'FULFILLED',N'CANCELLED')),
    CONSTRAINT chk_task_dates CHECK (due_date IS NULL OR start_date IS NULL OR due_date >= start_date)
);
GO

CREATE TABLE [task_skill_requirement] (
    task_skill_requirement_id BIGINT IDENTITY(1,1) NOT NULL,
    task_id           BIGINT        NOT NULL,
    skill_id          INT           NOT NULL,
    required_level_id INT           NULL,
    is_required       BIT           NOT NULL DEFAULT 1,
    note              NVARCHAR(500) NULL,
    created_at        DATETIME2(0)  NOT NULL DEFAULT SYSDATETIME(),
    CONSTRAINT pk_task_skill_requirement PRIMARY KEY (task_skill_requirement_id),
    CONSTRAINT fk_tsr_task FOREIGN KEY (task_id) REFERENCES [task](task_id),
    CONSTRAINT fk_tsr_skill FOREIGN KEY (skill_id) REFERENCES [skill_set](skill_id),
    CONSTRAINT fk_tsr_level FOREIGN KEY (required_level_id) REFERENCES [job_level](job_level_id),
    CONSTRAINT uq_tsr_task_skill_level UNIQUE (task_id, skill_id, required_level_id)
);
GO

-- ============================================================
-- 4. ALLOCATION REQUEST / ALLOCATION / CONFLICT / VOTE
-- ============================================================

CREATE TABLE [allocation_request] (
    allocation_request_id BIGINT IDENTITY(1,1) NOT NULL,
    project_id        BIGINT        NOT NULL,
    task_id           BIGINT        NULL,
    requested_by_pm_id INT          NOT NULL,
    requested_staff_id INT          NULL,
    reviewed_by_tl_id INT           NULL,
    job_position_id   INT           NULL,
    job_level_id      INT           NULL,
    quantity          INT           NOT NULL DEFAULT 1,
    effort_percent    DECIMAL(5,2)  NOT NULL,
    start_date        DATE          NOT NULL,
    end_date          DATE          NOT NULL,
    status            NVARCHAR(30)  NOT NULL DEFAULT N'PENDING',
    request_note      NVARCHAR(MAX) NULL,
    review_note       NVARCHAR(MAX) NULL,
    conflict_id       BIGINT        NULL,
    is_deleted        BIT           NOT NULL DEFAULT 0,
    created_at        DATETIME2(0)  NOT NULL DEFAULT SYSDATETIME(),
    updated_at        DATETIME2(0)  NULL,
    CONSTRAINT pk_allocation_request PRIMARY KEY (allocation_request_id),
    CONSTRAINT fk_ar_project FOREIGN KEY (project_id) REFERENCES [project](project_id),
    CONSTRAINT fk_ar_task FOREIGN KEY (task_id) REFERENCES [task](task_id),
    CONSTRAINT fk_ar_requested_by_pm FOREIGN KEY (requested_by_pm_id) REFERENCES [staff](staff_id),
    CONSTRAINT fk_ar_requested_staff FOREIGN KEY (requested_staff_id) REFERENCES [staff](staff_id),
    CONSTRAINT fk_ar_reviewed_by_tl FOREIGN KEY (reviewed_by_tl_id) REFERENCES [staff](staff_id),
    CONSTRAINT fk_ar_position FOREIGN KEY (job_position_id) REFERENCES [job_position](job_position_id),
    CONSTRAINT fk_ar_level FOREIGN KEY (job_level_id) REFERENCES [job_level](job_level_id),
    CONSTRAINT chk_ar_quantity CHECK (quantity > 0),
    CONSTRAINT chk_ar_effort CHECK (effort_percent > 0 AND effort_percent <= 100),
    CONSTRAINT chk_ar_dates CHECK (end_date >= start_date),
    CONSTRAINT chk_ar_status CHECK (status IN (N'PENDING',N'SUBMITTED',N'REVIEWED',N'ALLOCATED',N'CONFLICTED',N'CANCELLED',N'FULFILLED'))
);
GO

CREATE TABLE [allocation_request_skill] (
    allocation_request_id BIGINT NOT NULL,
    skill_id              INT    NOT NULL,
    required_level_id     INT    NULL,
    is_required           BIT    NOT NULL DEFAULT 1,
    created_at            DATETIME2(0) NOT NULL DEFAULT SYSDATETIME(),
    CONSTRAINT pk_allocation_request_skill PRIMARY KEY (allocation_request_id, skill_id),
    CONSTRAINT fk_ars_request FOREIGN KEY (allocation_request_id) REFERENCES [allocation_request](allocation_request_id),
    CONSTRAINT fk_ars_skill FOREIGN KEY (skill_id) REFERENCES [skill_set](skill_id),
    CONSTRAINT fk_ars_level FOREIGN KEY (required_level_id) REFERENCES [job_level](job_level_id)
);
GO

CREATE TABLE [allocation] (
    allocation_id      BIGINT IDENTITY(1,1) NOT NULL,
    allocation_request_id BIGINT            NULL,
    staff_id           INT                  NOT NULL,
    project_id         BIGINT               NOT NULL,
    task_id            BIGINT               NULL,
    effort_percent     DECIMAL(5,2)         NOT NULL,
    start_date         DATE                 NOT NULL,
    end_date           DATE                 NOT NULL,
    status             NVARCHAR(30)         NOT NULL DEFAULT N'ACTIVE',
    azure_sync_status  NVARCHAR(30)         NOT NULL DEFAULT N'PENDING',
    is_deleted         BIT                  NOT NULL DEFAULT 0,
    created_at         DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    updated_at         DATETIME2(0)         NULL,
    CONSTRAINT pk_allocation PRIMARY KEY (allocation_id),
    CONSTRAINT fk_alloc_request FOREIGN KEY (allocation_request_id) REFERENCES [allocation_request](allocation_request_id),
    CONSTRAINT fk_alloc_staff FOREIGN KEY (staff_id) REFERENCES [staff](staff_id),
    CONSTRAINT fk_alloc_project FOREIGN KEY (project_id) REFERENCES [project](project_id),
    CONSTRAINT fk_alloc_task FOREIGN KEY (task_id) REFERENCES [task](task_id),
    CONSTRAINT chk_alloc_effort CHECK (effort_percent > 0 AND effort_percent <= 100),
    CONSTRAINT chk_alloc_dates CHECK (end_date >= start_date),
    CONSTRAINT chk_alloc_status CHECK (status IN (N'PROPOSED',N'CONFIRMED',N'ACTIVE',N'COMPLETED',N'CANCELLED')),
    CONSTRAINT chk_alloc_azure_sync CHECK (azure_sync_status IN (N'PENDING',N'SYNCED',N'FAILED',N'NOT_REQUIRED'))
);
GO

CREATE TABLE [conflict] (
    conflict_id       BIGINT IDENTITY(1,1) NOT NULL,
    affected_staff_id INT                  NOT NULL,
    detected_by_id    INT                  NULL,
    resolve_way_id    INT                  NULL,
    director_id       INT                  NULL,
    conflict_type     NVARCHAR(30)         NOT NULL,
    status            NVARCHAR(30)         NOT NULL DEFAULT N'DETECTED',
    description       NVARCHAR(MAX)        NULL,
    rm_analysis       NVARCHAR(MAX)        NULL,
    meeting_note      NVARCHAR(MAX)        NULL,
    director_decision NVARCHAR(MAX)        NULL,
    detected_at       DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    decided_at        DATETIME2(0)         NULL,
    created_at        DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    updated_at        DATETIME2(0)         NULL,
    CONSTRAINT pk_conflict PRIMARY KEY (conflict_id),
    CONSTRAINT fk_conflict_affected_staff FOREIGN KEY (affected_staff_id) REFERENCES [staff](staff_id),
    CONSTRAINT fk_conflict_detected_by FOREIGN KEY (detected_by_id) REFERENCES [staff](staff_id),
    CONSTRAINT fk_conflict_resolve_way FOREIGN KEY (resolve_way_id) REFERENCES [resolve_way](resolve_way_id),
    CONSTRAINT fk_conflict_director FOREIGN KEY (director_id) REFERENCES [staff](staff_id),
    CONSTRAINT chk_conflict_type CHECK (conflict_type IN (N'OVER_ALLOCATION',N'SCHEDULE_OVERLAP',N'SKILL_MISMATCH',N'LEAVE_CONFLICT',N'OTHER')),
    CONSTRAINT chk_conflict_status CHECK (status IN (N'DETECTED',N'ANALYSING',N'RESOLVING',N'RAISING',N'DECIDED',N'UPDATED',N'CLOSED'))
);
GO

ALTER TABLE [allocation_request]
    ADD CONSTRAINT fk_ar_conflict FOREIGN KEY (conflict_id) REFERENCES [conflict](conflict_id);
GO

CREATE TABLE [conflict_allocation] (
    conflict_id   BIGINT      NOT NULL,
    allocation_id BIGINT      NOT NULL,
    created_at    DATETIME2(0) NOT NULL DEFAULT SYSDATETIME(),
    CONSTRAINT pk_conflict_allocation PRIMARY KEY (conflict_id, allocation_id),
    CONSTRAINT fk_ca_conflict FOREIGN KEY (conflict_id) REFERENCES [conflict](conflict_id),
    CONSTRAINT fk_ca_allocation FOREIGN KEY (allocation_id) REFERENCES [allocation](allocation_id)
);
GO

CREATE TABLE [vote] (
    vote_id        BIGINT IDENTITY(1,1) NOT NULL,
    conflict_id    BIGINT               NOT NULL,
    resolve_way_id INT                  NOT NULL,
    voter_staff_id INT                  NOT NULL,
    decision       NVARCHAR(30)         NOT NULL DEFAULT N'AGREE',
    comment        NVARCHAR(MAX)        NULL,
    voted_at       DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    CONSTRAINT pk_vote PRIMARY KEY (vote_id),
    CONSTRAINT fk_vote_conflict FOREIGN KEY (conflict_id) REFERENCES [conflict](conflict_id),
    CONSTRAINT fk_vote_resolve_way FOREIGN KEY (resolve_way_id) REFERENCES [resolve_way](resolve_way_id),
    CONSTRAINT fk_vote_staff FOREIGN KEY (voter_staff_id) REFERENCES [staff](staff_id),
    CONSTRAINT chk_vote_decision CHECK (decision IN (N'AGREE',N'DISAGREE',N'ABSTAIN')),
    CONSTRAINT uq_vote_conflict_voter UNIQUE (conflict_id, voter_staff_id)
);
GO

-- ============================================================
-- 5. SKILL UPDATE / LEAVE / HIRING
-- ============================================================

CREATE TABLE [staff_skill] (
    staff_id       INT          NOT NULL,
    skill_id       INT          NOT NULL,
    level_id       INT          NOT NULL,
    is_active      BIT          NOT NULL DEFAULT 1,
    verified_by_id INT          NULL,
    verified_at    DATETIME2(0) NULL,
    created_at     DATETIME2(0) NOT NULL DEFAULT SYSDATETIME(),
    updated_at     DATETIME2(0) NULL,
    CONSTRAINT pk_staff_skill PRIMARY KEY (staff_id, skill_id),
    CONSTRAINT fk_staff_skill_staff FOREIGN KEY (staff_id) REFERENCES [staff](staff_id),
    CONSTRAINT fk_staff_skill_skill FOREIGN KEY (skill_id) REFERENCES [skill_set](skill_id),
    CONSTRAINT fk_staff_skill_level FOREIGN KEY (level_id) REFERENCES [job_level](job_level_id),
    CONSTRAINT fk_staff_skill_verified_by FOREIGN KEY (verified_by_id) REFERENCES [staff](staff_id)
);
GO

CREATE TABLE [skill_update_request] (
    skill_update_request_id BIGINT IDENTITY(1,1) NOT NULL,
    staff_id          INT          NOT NULL,
    skill_id          INT          NOT NULL,
    current_level_id  INT          NULL,
    target_level_id   INT          NOT NULL,
    evidence_note     NVARCHAR(MAX) NULL,
    tested_by_tl_id   INT          NULL,
    test_schedule_at  DATETIME2(0) NULL,
    test_result_note  NVARCHAR(MAX) NULL,
    decided_by_pm_id  INT          NULL,
    decision_note     NVARCHAR(MAX) NULL,
    status            NVARCHAR(30) NOT NULL DEFAULT N'PENDING',
    created_at        DATETIME2(0) NOT NULL DEFAULT SYSDATETIME(),
    updated_at        DATETIME2(0) NULL,
    CONSTRAINT pk_skill_update_request PRIMARY KEY (skill_update_request_id),
    CONSTRAINT fk_sur_staff FOREIGN KEY (staff_id) REFERENCES [staff](staff_id),
    CONSTRAINT fk_sur_skill FOREIGN KEY (skill_id) REFERENCES [skill_set](skill_id),
    CONSTRAINT fk_sur_current_level FOREIGN KEY (current_level_id) REFERENCES [job_level](job_level_id),
    CONSTRAINT fk_sur_target_level FOREIGN KEY (target_level_id) REFERENCES [job_level](job_level_id),
    CONSTRAINT fk_sur_tl FOREIGN KEY (tested_by_tl_id) REFERENCES [staff](staff_id),
    CONSTRAINT fk_sur_pm FOREIGN KEY (decided_by_pm_id) REFERENCES [staff](staff_id),
    CONSTRAINT chk_sur_status CHECK (status IN (N'PENDING',N'TESTING',N'PASSED',N'NOT_PASSED',N'CANCELLED'))
);
GO

CREATE TABLE [leave_request] (
    leave_request_id BIGINT IDENTITY(1,1) NOT NULL,
    staff_id         INT                  NOT NULL,
    reviewer_id      INT                  NULL,
    leave_type       NVARCHAR(30)         NULL,   -- CHANGED: bỏ bắt buộc; form chỉ nhập 'Lý do' (reason)
    start_date       DATE                 NOT NULL,
    end_date         DATE                 NOT NULL,
    reason           NVARCHAR(MAX)        NULL,
    status           NVARCHAR(30)         NOT NULL DEFAULT N'PENDING',
    reviewed_at      DATETIME2(0)         NULL,
    reject_reason    NVARCHAR(MAX)        NULL,
    created_at       DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    updated_at       DATETIME2(0)         NULL,
    CONSTRAINT pk_leave_request PRIMARY KEY (leave_request_id),
    CONSTRAINT fk_leave_staff FOREIGN KEY (staff_id) REFERENCES [staff](staff_id),
    CONSTRAINT fk_leave_reviewer FOREIGN KEY (reviewer_id) REFERENCES [staff](staff_id),
    CONSTRAINT chk_leave_type CHECK (leave_type IN (N'ANNUAL',N'SICK',N'UNPAID',N'MATERNITY',N'PATERNITY',N'OTHER')),
    CONSTRAINT chk_leave_status CHECK (status IN (N'PENDING',N'ACCEPTED',N'REJECTED',N'CANCELLED')),
    CONSTRAINT chk_leave_dates CHECK (end_date >= start_date)
);
GO

CREATE TABLE [hiring_request] (
    hiring_request_id BIGINT IDENTITY(1,1) NOT NULL,
    requested_by_rm_id INT                 NOT NULL,
    approved_by_director_id INT            NULL,
    job_position_id   INT                  NOT NULL,
    job_level_id      INT                  NULL,
    quantity          INT                  NOT NULL DEFAULT 1,
    reason            NVARCHAR(MAX)        NULL,
    status            NVARCHAR(30)         NOT NULL DEFAULT N'PENDING',
    decision_reason   NVARCHAR(MAX)        NULL,
    decided_at        DATETIME2(0)         NULL,
    created_at        DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    updated_at        DATETIME2(0)         NULL,
    CONSTRAINT pk_hiring_request PRIMARY KEY (hiring_request_id),
    CONSTRAINT fk_hrq_rm FOREIGN KEY (requested_by_rm_id) REFERENCES [staff](staff_id),
    CONSTRAINT fk_hrq_director FOREIGN KEY (approved_by_director_id) REFERENCES [staff](staff_id),
    CONSTRAINT fk_hrq_position FOREIGN KEY (job_position_id) REFERENCES [job_position](job_position_id),
    CONSTRAINT fk_hrq_level FOREIGN KEY (job_level_id) REFERENCES [job_level](job_level_id),
    CONSTRAINT chk_hrq_quantity CHECK (quantity > 0),
    CONSTRAINT chk_hrq_status CHECK (status IN (N'PENDING',N'APPROVED',N'REJECTED',N'CANCELLED',N'FULFILLED'))
);
GO

CREATE TABLE [hiring_request_skill] (
    hiring_request_id BIGINT NOT NULL,
    skill_id          INT    NOT NULL,
    required_level_id INT    NULL,
    is_required       BIT    NOT NULL DEFAULT 1,
    CONSTRAINT pk_hiring_request_skill PRIMARY KEY (hiring_request_id, skill_id),
    CONSTRAINT fk_hrs_hiring_request FOREIGN KEY (hiring_request_id) REFERENCES [hiring_request](hiring_request_id),
    CONSTRAINT fk_hrs_skill FOREIGN KEY (skill_id) REFERENCES [skill_set](skill_id),
    CONSTRAINT fk_hrs_level FOREIGN KEY (required_level_id) REFERENCES [job_level](job_level_id)
);
GO

-- ============================================================
-- 6. REPORT / SYSTEM / LOG
-- ============================================================

CREATE TABLE [report] (
    report_id      BIGINT IDENTITY(1,1) NOT NULL,
    report_type_id INT                  NOT NULL,
    created_by_staff_id INT             NOT NULL,
    project_id     BIGINT               NULL,
    department_id  INT                  NULL,
    title          NVARCHAR(250)        NOT NULL,
    content        NVARCHAR(MAX)        NULL,
    status         NVARCHAR(30)         NOT NULL DEFAULT N'DRAFT',
    created_at     DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    sent_at        DATETIME2(0)         NULL,
    updated_at     DATETIME2(0)         NULL,
    CONSTRAINT pk_report PRIMARY KEY (report_id),
    CONSTRAINT fk_report_type FOREIGN KEY (report_type_id) REFERENCES [report_type](report_type_id),
    CONSTRAINT fk_report_creator FOREIGN KEY (created_by_staff_id) REFERENCES [staff](staff_id),
    CONSTRAINT fk_report_project FOREIGN KEY (project_id) REFERENCES [project](project_id),
    CONSTRAINT fk_report_department FOREIGN KEY (department_id) REFERENCES [department](department_id),
    CONSTRAINT chk_report_status CHECK (status IN (N'DRAFT',N'SENT',N'RECEIVED',N'ARCHIVED',N'DELETED'))
);
GO

CREATE TABLE [report_recipient] (
    report_id            BIGINT       NOT NULL,
    recipient_account_id INT          NOT NULL,
    read_at              DATETIME2(0) NULL,
    is_starred           BIT          NOT NULL DEFAULT 0,
    created_at           DATETIME2(0) NOT NULL DEFAULT SYSDATETIME(),
    CONSTRAINT pk_report_recipient PRIMARY KEY (report_id, recipient_account_id),
    CONSTRAINT fk_rr_report FOREIGN KEY (report_id) REFERENCES [report](report_id),
    CONSTRAINT fk_rr_account FOREIGN KEY (recipient_account_id) REFERENCES [account](account_id)
);
GO

CREATE TABLE [system_config] (
    config_id    INT IDENTITY(1,1) NOT NULL,
    config_key   NVARCHAR(150)     NOT NULL,
    config_value NVARCHAR(MAX)     NOT NULL,
    value_type   NVARCHAR(30)      NOT NULL DEFAULT N'STRING',
    description  NVARCHAR(500)     NULL,
    is_active    BIT               NOT NULL DEFAULT 1,
    updated_by_account_id INT      NULL,
    created_at   DATETIME2(0)      NOT NULL DEFAULT SYSDATETIME(),
    updated_at   DATETIME2(0)      NULL,
    CONSTRAINT pk_system_config PRIMARY KEY (config_id),
    CONSTRAINT uq_system_config_key UNIQUE (config_key),
    CONSTRAINT fk_config_updated_by FOREIGN KEY (updated_by_account_id) REFERENCES [account](account_id),
    CONSTRAINT chk_config_value_type CHECK (value_type IN (N'STRING',N'INT',N'DECIMAL',N'BOOL',N'JSON'))
);
GO

CREATE TABLE [audit_log] (
    audit_log_id BIGINT IDENTITY(1,1) NOT NULL,
    actor_account_id INT              NULL,
    entity_name   NVARCHAR(100)       NOT NULL,
    entity_id     NVARCHAR(50)        NOT NULL,
    action        NVARCHAR(30)        NOT NULL,
    old_value     NVARCHAR(MAX)       NULL,
    new_value     NVARCHAR(MAX)       NULL,
    ip_address    NVARCHAR(45)        NULL,
    user_agent    NVARCHAR(500)       NULL,
    created_at    DATETIME2(0)        NOT NULL DEFAULT SYSDATETIME(),
    CONSTRAINT pk_audit_log PRIMARY KEY (audit_log_id),
    CONSTRAINT fk_audit_actor FOREIGN KEY (actor_account_id) REFERENCES [account](account_id),
    CONSTRAINT chk_audit_action CHECK (action IN (N'CREATE',N'UPDATE',N'DELETE',N'SOFT_DELETE',N'RESTORE',N'LOGIN',N'LOGOUT',N'IMPORT',N'EXPORT',N'APPROVE',N'REJECT',N'ESCALATE')),
    CONSTRAINT chk_audit_old_json CHECK (old_value IS NULL OR ISJSON(old_value) = 1),
    CONSTRAINT chk_audit_new_json CHECK (new_value IS NULL OR ISJSON(new_value) = 1)
);
GO

CREATE TABLE [notification_log] (
    notification_log_id BIGINT IDENTITY(1,1) NOT NULL,
    recipient_account_id INT                 NOT NULL,
    event_type     NVARCHAR(100)             NOT NULL,
    title          NVARCHAR(250)             NULL,
    message        NVARCHAR(MAX)             NULL,
    channel        NVARCHAR(30)              NOT NULL DEFAULT N'IN_APP',
    status         NVARCHAR(30)              NOT NULL DEFAULT N'QUEUED',
    sent_at        DATETIME2(0)              NULL,
    read_at        DATETIME2(0)              NULL,
    error_detail   NVARCHAR(MAX)             NULL,
    created_at     DATETIME2(0)              NOT NULL DEFAULT SYSDATETIME(),
    CONSTRAINT pk_notification_log PRIMARY KEY (notification_log_id),
    CONSTRAINT fk_notification_account FOREIGN KEY (recipient_account_id) REFERENCES [account](account_id),
    CONSTRAINT chk_notification_channel CHECK (channel IN (N'IN_APP',N'EMAIL',N'TEAMS',N'WEBHOOK')),
    CONSTRAINT chk_notification_status CHECK (status IN (N'QUEUED',N'SENT',N'DELIVERED',N'READ',N'FAILED'))
);
GO

CREATE TABLE [sync_log] (
    sync_log_id BIGINT IDENTITY(1,1) NOT NULL,
    project_id  BIGINT               NULL,
    sync_type   NVARCHAR(50)         NOT NULL,
    direction   NVARCHAR(30)         NOT NULL,
    status      NVARCHAR(30)         NOT NULL DEFAULT N'PENDING',
    total_records INT                NULL,
    success_count INT                NULL,
    error_detail NVARCHAR(MAX)       NULL,
    started_at  DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    completed_at DATETIME2(0)        NULL,
    CONSTRAINT pk_sync_log PRIMARY KEY (sync_log_id),
    CONSTRAINT fk_sync_project FOREIGN KEY (project_id) REFERENCES [project](project_id),
    CONSTRAINT chk_sync_direction CHECK (direction IN (N'INBOUND',N'OUTBOUND',N'BIDIRECTIONAL')),
    CONSTRAINT chk_sync_status CHECK (status IN (N'PENDING',N'IN_PROGRESS',N'SUCCESS',N'PARTIAL_SUCCESS',N'FAILED')),
    CONSTRAINT chk_sync_counts CHECK (
        (total_records IS NULL OR total_records >= 0)
        AND (success_count IS NULL OR success_count >= 0)
    )
);
GO

-- ============================================================
-- 7. INDEXES
-- ============================================================

CREATE INDEX idx_staff_department ON [staff](department_id) WHERE is_deleted = 0;
CREATE INDEX idx_staff_status ON [staff](status) WHERE is_deleted = 0;
CREATE INDEX idx_account_role ON [account](role_id);
CREATE INDEX idx_account_status ON [account](status) WHERE is_deleted = 0;

CREATE INDEX idx_project_owner ON [project](owner_pm_id);
CREATE INDEX idx_project_type ON [project](project_type_id);
CREATE INDEX idx_project_status ON [project](status) WHERE is_deleted = 0;
CREATE INDEX idx_project_dates ON [project](start_date, end_date);

CREATE INDEX idx_scope_project ON [project_scope](project_id);
CREATE INDEX idx_milestone_project ON [project_milestone](project_id);
CREATE INDEX idx_milestone_period ON [project_milestone](start_date, end_date);   -- CHANGED: due_date -> From-To
CREATE INDEX idx_psr_project ON [project_skill_requirement](project_id);
CREATE INDEX idx_psr_skill ON [project_skill_requirement](skill_id);

CREATE INDEX idx_task_project ON [task](project_id);
CREATE INDEX idx_task_assigned_staff ON [task](assigned_staff_id) WHERE assigned_staff_id IS NOT NULL;
CREATE INDEX idx_task_status ON [task](status) WHERE is_deleted = 0;
CREATE INDEX idx_tsr_task ON [task_skill_requirement](task_id);

CREATE INDEX idx_ar_project ON [allocation_request](project_id);
CREATE INDEX idx_ar_task ON [allocation_request](task_id) WHERE task_id IS NOT NULL;
CREATE INDEX idx_ar_requested_staff ON [allocation_request](requested_staff_id) WHERE requested_staff_id IS NOT NULL;
CREATE INDEX idx_ar_status ON [allocation_request](status) WHERE is_deleted = 0;
CREATE INDEX idx_ar_period ON [allocation_request](start_date, end_date);
CREATE INDEX idx_ar_conflict ON [allocation_request](conflict_id) WHERE conflict_id IS NOT NULL;

CREATE INDEX idx_alloc_staff_period ON [allocation](staff_id, start_date, end_date) WHERE is_deleted = 0;
CREATE INDEX idx_alloc_project ON [allocation](project_id);
CREATE INDEX idx_alloc_task ON [allocation](task_id) WHERE task_id IS NOT NULL;
CREATE INDEX idx_alloc_status ON [allocation](status) WHERE is_deleted = 0;
CREATE INDEX idx_alloc_azure_sync ON [allocation](azure_sync_status) WHERE is_deleted = 0;

CREATE INDEX idx_conflict_staff ON [conflict](affected_staff_id);
CREATE INDEX idx_conflict_status ON [conflict](status);
CREATE INDEX idx_conflict_type ON [conflict](conflict_type);
CREATE INDEX idx_vote_conflict ON [vote](conflict_id);

CREATE INDEX idx_staff_skill_skill ON [staff_skill](skill_id);
CREATE INDEX idx_sur_staff ON [skill_update_request](staff_id);
CREATE INDEX idx_sur_status ON [skill_update_request](status);
CREATE INDEX idx_leave_staff ON [leave_request](staff_id);
CREATE INDEX idx_leave_status ON [leave_request](status);
CREATE INDEX idx_hrq_status ON [hiring_request](status);

CREATE INDEX idx_report_creator ON [report](created_by_staff_id);
CREATE INDEX idx_report_status ON [report](status);
CREATE INDEX idx_report_project ON [report](project_id) WHERE project_id IS NOT NULL;
CREATE INDEX idx_rr_account ON [report_recipient](recipient_account_id);

CREATE INDEX idx_audit_actor ON [audit_log](actor_account_id);
CREATE INDEX idx_audit_entity ON [audit_log](entity_name, entity_id);
CREATE INDEX idx_audit_created ON [audit_log](created_at);
CREATE INDEX idx_notification_recipient ON [notification_log](recipient_account_id);
CREATE INDEX idx_notification_unread ON [notification_log](recipient_account_id) WHERE read_at IS NULL;
CREATE INDEX idx_sync_project ON [sync_log](project_id) WHERE project_id IS NOT NULL;
GO

PRINT N'✅ PRMS_DB schema created successfully.';
GO

-- 1) resolution_proposal (Propose/Respond — Vote.proposal_id trỏ vào đây)
CREATE TABLE [resolution_proposal] (
    proposal_id      BIGINT IDENTITY(1,1) NOT NULL,
    conflict_case_id BIGINT               NOT NULL,   -- FK -> conflict
    proposed_by_id   INT                  NOT NULL,   -- FK -> staff
    option_type      NVARCHAR(100)        NOT NULL,
    description      NVARCHAR(MAX)         NULL,
    response_status  NVARCHAR(30)         NOT NULL DEFAULT N'PENDING',
    responded_by_id  INT                  NULL,        -- FK -> staff
    responded_at     DATETIME2(0)         NULL,
    created_at       DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    updated_at       DATETIME2(0)         NULL,
    CONSTRAINT pk_resolution_proposal PRIMARY KEY (proposal_id),
    CONSTRAINT fk_rp_conflict     FOREIGN KEY (conflict_case_id) REFERENCES [conflict](conflict_id),
    CONSTRAINT fk_rp_proposed_by  FOREIGN KEY (proposed_by_id)   REFERENCES [staff](staff_id),
    CONSTRAINT fk_rp_responded_by FOREIGN KEY (responded_by_id)  REFERENCES [staff](staff_id)
);
GO

-- 2) evaluation_schedule (TL xếp lịch đánh giá skill)
CREATE TABLE [evaluation_schedule] (
    schedule_id      BIGINT IDENTITY(1,1) NOT NULL,
    skill_request_id BIGINT               NULL,        -- FK -> skill_update_request
    staff_id         INT                  NOT NULL,    -- FK -> staff
    team_lead_id     INT                  NOT NULL,    -- FK -> staff
    proposed_time    DATETIME2(0)         NOT NULL,
    scope            NVARCHAR(500)        NOT NULL,
    status           NVARCHAR(30)         NOT NULL DEFAULT N'PENDING',
    decline_reason   NVARCHAR(300)        NULL,
    responded_at     DATETIME2(0)         NULL,
    deleted          BIT                  NOT NULL DEFAULT 0,
    created_at       DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    updated_at       DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    CONSTRAINT pk_evaluation_schedule PRIMARY KEY (schedule_id),
    CONSTRAINT fk_es_skill_request FOREIGN KEY (skill_request_id) REFERENCES [skill_update_request](skill_update_request_id),
    CONSTRAINT fk_es_staff         FOREIGN KEY (staff_id)         REFERENCES [staff](staff_id),
    CONSTRAINT fk_es_team_lead     FOREIGN KEY (team_lead_id)     REFERENCES [staff](staff_id)
);
GO

-- 3) timesheet (log giờ làm theo project)
CREATE TABLE [timesheet] (
    timesheet_id   BIGINT IDENTITY(1,1) NOT NULL,
    staff_id       INT                  NOT NULL,      -- FK -> staff
    project_id     BIGINT               NOT NULL,      -- FK -> project
    work_date      DATE                 NOT NULL,
    logged_hours   DECIMAL(5,2)         NOT NULL,
    note           NVARCHAR(500)        NULL,
    status         NVARCHAR(30)         NOT NULL DEFAULT N'SUBMITTED',
    reject_reason  NVARCHAR(500)        NULL,
    reviewed_by_id INT                  NULL,          -- FK -> staff
    reviewed_at    DATETIME2(0)         NULL,
    deleted        BIT                  NOT NULL DEFAULT 0,
    created_at     DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    updated_at     DATETIME2(0)         NULL,
    CONSTRAINT pk_timesheet PRIMARY KEY (timesheet_id),
    CONSTRAINT fk_ts_staff       FOREIGN KEY (staff_id)       REFERENCES [staff](staff_id),
    CONSTRAINT fk_ts_project     FOREIGN KEY (project_id)     REFERENCES [project](project_id),
    CONSTRAINT fk_ts_reviewed_by FOREIGN KEY (reviewed_by_id) REFERENCES [staff](staff_id),
    CONSTRAINT chk_ts_hours CHECK (logged_hours >= 0)
);
GO

-- 4) import_batch (import nhân sự Excel — imported_by_id -> account)
CREATE TABLE [import_batch] (
    batch_id        BIGINT IDENTITY(1,1) NOT NULL,
    imported_by_id  INT                  NOT NULL,      -- FK -> account
    source_filename NVARCHAR(500)        NULL,
    total_rows      INT                  NOT NULL DEFAULT 0,
    created_count   INT                  NOT NULL DEFAULT 0,
    updated_count   INT                  NOT NULL DEFAULT 0,
    failed_count    INT                  NOT NULL DEFAULT 0,
    error_log       NVARCHAR(MAX)        NULL,
    imported_at     DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    CONSTRAINT pk_import_batch PRIMARY KEY (batch_id),
    CONSTRAINT fk_ib_account FOREIGN KEY (imported_by_id) REFERENCES [account](account_id)
);
GO

-- 5) escalation_case (RM đẩy conflict lên Director)
CREATE TABLE [escalation_case] (
    escalation_case_id BIGINT IDENTITY(1,1) NOT NULL,
    conflict_case_id   BIGINT               NOT NULL,   -- FK -> conflict
    created_by_rm_id   INT                  NULL,        -- FK -> staff
    recommended_option NVARCHAR(100)        NULL,
    final_analysis     NVARCHAR(MAX)        NULL,
    director_decision  NVARCHAR(MAX)        NULL,
    decision_rationale NVARCHAR(MAX)        NULL,
    decision_at        DATETIME2(0)         NULL,
    status             NVARCHAR(30)         NOT NULL DEFAULT N'PENDING',
    created_at         DATETIME2(0)         NOT NULL DEFAULT SYSDATETIME(),
    updated_at         DATETIME2(0)         NULL,
    CONSTRAINT pk_escalation_case PRIMARY KEY (escalation_case_id),
    CONSTRAINT fk_ec_conflict      FOREIGN KEY (conflict_case_id) REFERENCES [conflict](conflict_id),
    CONSTRAINT fk_ec_created_by_rm FOREIGN KEY (created_by_rm_id) REFERENCES [staff](staff_id)
);
GO

CREATE INDEX idx_rp_conflict ON [resolution_proposal](conflict_case_id);
CREATE INDEX idx_es_staff    ON [evaluation_schedule](staff_id);
CREATE INDEX idx_ts_staff    ON [timesheet](staff_id, work_date) WHERE deleted = 0;
CREATE INDEX idx_ec_conflict ON [escalation_case](conflict_case_id);
GO
PRINT N'✅ 5 bảng bổ sung (khớp entity, giữ chức năng) đã tạo.';
GO
GO

-- BỔ SUNG CHO TEST: bảng nối ManyToMany của StaffMember.skills. Không nằm
-- trong PRMS_Database.sql/PRMS_Additional_Tables.sql -- chỉ thấy định nghĩa
-- trong PRMS_Seed_Data_V2.sql (comment "ddl-auto tạo", nghĩa là bảng này
-- CHƯA từng được đưa vào file schema chính thức, tự sinh qua ddl-auto khi
-- chạy dev trước đây -- cần bổ sung migration chính thức).
CREATE TABLE [staff_member_skillset] (
    staff_id INT NOT NULL,
    skill_id INT NOT NULL,
    CONSTRAINT pk_staff_member_skillset PRIMARY KEY (staff_id, skill_id),
    CONSTRAINT fk_sms_staff FOREIGN KEY (staff_id) REFERENCES [staff](staff_id),
    CONSTRAINT fk_sms_skill FOREIGN KEY (skill_id) REFERENCES [skill_set](skill_id)
);
GO
GO

-- BỔ SUNG CHO TEST -- các cột đúng ra phải có theo migration V3
-- (bf03_task_scope_and_planning_repair.sql) nhưng PRMS_Database.sql "canonical"
-- lại KHÔNG áp dụng đủ -- lệch schema thật, cần báo lại team.
ALTER TABLE [project_scope] ADD in_scope BIT NOT NULL CONSTRAINT df_scope_in_scope DEFAULT 1;
GO
ALTER TABLE [project_scope] ADD notes NVARCHAR(500) NULL;
GO
ALTER TABLE [project_scope] ADD deleted BIT NOT NULL CONSTRAINT df_scope_deleted DEFAULT 0;
GO
ALTER TABLE [project_milestone] ADD deleted BIT NOT NULL CONSTRAINT df_milestone_deleted DEFAULT 0;
GO
ALTER TABLE [task] ADD milestone_id BIGINT NULL;
GO
ALTER TABLE [task] ADD scope_id BIGINT NULL;
GO
ALTER TABLE [task] ADD CONSTRAINT fk_task_milestone FOREIGN KEY (milestone_id) REFERENCES [project_milestone](milestone_id);
GO
ALTER TABLE [task] ADD CONSTRAINT fk_task_scope FOREIGN KEY (scope_id) REFERENCES [project_scope](scope_id);
GO
GO

-- BỔ SUNG CHO TEST: Task entity còn 4 field nữa không có trong bảng task
-- gốc (azure_work_item_id, azure_sync_status, planned_hours, review_note) --
-- cùng kiểu lệch schema đã gặp nhiều lần, khả năng cao đã được ai đó tự thêm
-- qua ddl-auto=update lúc phát triển mà chưa từng viết migration chính thức.
ALTER TABLE [task] ADD azure_work_item_id BIGINT NULL;
GO
ALTER TABLE [task] ADD azure_sync_status NVARCHAR(30) NULL;
GO
ALTER TABLE [task] ADD planned_hours DECIMAL(6,2) NULL;
GO
ALTER TABLE [task] ADD review_note NVARCHAR(500) NULL;
GO
GO

-- BỔ SUNG CHO TEST: entity SkillUpdateRequest lệch RẤT NHIỀU so với bảng
-- skill_update_request gốc trong PRMS_Database.sql (entity đã tiến hoá thêm
-- cả luồng TL đánh giá + HR quyết định mà bảng gốc chưa từng cập nhật theo -
-- lệch nghiêm trọng nhất phát hiện được từ đầu tới giờ, ưu tiên báo team gấp).
ALTER TABLE [skill_update_request] ADD justification NVARCHAR(500) NOT NULL CONSTRAINT df_sur_justification DEFAULT N'';
GO
ALTER TABLE [skill_update_request] ADD evidence NVARCHAR(255) NULL;
GO
ALTER TABLE [skill_update_request] ADD assessed_level_id INT NULL;
GO
ALTER TABLE [skill_update_request] ADD tl_comment NVARCHAR(500) NULL;
GO
ALTER TABLE [skill_update_request] ADD recommendation NVARCHAR(30) NULL;
GO
ALTER TABLE [skill_update_request] ADD assessed_by_tl_id INT NULL;
GO
ALTER TABLE [skill_update_request] ADD assessed_at DATETIME2(0) NULL;
GO
ALTER TABLE [skill_update_request] ADD hr_comment NVARCHAR(300) NULL;
GO
ALTER TABLE [skill_update_request] ADD decided_by_id INT NULL;
GO
ALTER TABLE [skill_update_request] ADD decided_at DATETIME2(0) NULL;
GO
ALTER TABLE [skill_update_request] ADD deleted BIT NOT NULL CONSTRAINT df_sur_deleted DEFAULT 0;
GO
ALTER TABLE [skill_update_request] ADD CONSTRAINT fk_sur_assessed_level FOREIGN KEY (assessed_level_id) REFERENCES [job_level](job_level_id);
GO
ALTER TABLE [skill_update_request] ADD CONSTRAINT fk_sur_assessed_by FOREIGN KEY (assessed_by_tl_id) REFERENCES [staff](staff_id);
GO
ALTER TABLE [skill_update_request] ADD CONSTRAINT fk_sur_decided_by FOREIGN KEY (decided_by_id) REFERENCES [staff](staff_id);
GO
GO

-- BỔ SUNG CHO TEST: entity LeaveRequest.deleted map cột "deleted" nhưng bảng
-- leave_request gốc KHÔNG CÓ cột xoá mềm nào -- cùng kiểu lệch đã gặp nhiều
-- lần (department, project_milestone, skill_update_request...).
ALTER TABLE [leave_request] ADD deleted BIT NOT NULL CONSTRAINT df_leave_deleted DEFAULT 0;
GO
