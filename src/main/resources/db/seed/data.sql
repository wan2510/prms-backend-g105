USE PRMS_DB;
GO
SET NOCOUNT ON;
DECLARE @now DATETIME2(0) = SYSDATETIME();

BEGIN TRAN;

  EXEC sp_MSforeachtable @command1 = N'ALTER TABLE ? NOCHECK CONSTRAINT ALL';

  -- Bang nghiep vu (giao dich) - xoa het, thu tu khong quan trong vi FK dang tat.
  DELETE FROM [dbo].[audit_log];
  DELETE FROM [dbo].[import_batch];
  DELETE FROM [dbo].[vote];
  DELETE FROM [dbo].[resolution_proposal];
  DELETE FROM [dbo].[escalation_case];
  DELETE FROM [dbo].[conflict];
  DELETE FROM [dbo].[timesheet];
  DELETE FROM [dbo].[skill_update_request];
  DELETE FROM [dbo].[evaluation_schedule];
  DELETE FROM [dbo].[leave_request];
  DELETE FROM [dbo].[hiring_request_skill];
  DELETE FROM [dbo].[hiring_request];
  DELETE FROM [dbo].[report];
  DELETE FROM [dbo].[allocation];
  DELETE FROM [dbo].[allocation_request_skill];
  DELETE FROM [dbo].[allocation_request];
  DELETE FROM [dbo].[task];
  DELETE FROM [dbo].[project_milestone];
  DELETE FROM [dbo].[project_scope];
  DELETE FROM [dbo].[project];

  -- Bang nhan su - xoa sau cung.
  DELETE FROM [dbo].[staff_member_skillset];
  DELETE FROM [dbo].[account];
  DELETE FROM [dbo].[staff];
  DELETE FROM [dbo].[department];

  EXEC sp_MSforeachtable @command1 = N'ALTER TABLE ? WITH CHECK CHECK CONSTRAINT ALL';

COMMIT;
GO
DECLARE @now DATETIME2(0) = SYSDATETIME();

/* ROLE */
DECLARE @roles TABLE(code NVARCHAR(50), name NVARCHAR(100));
INSERT INTO @roles VALUES
  (N'ADMIN',N'Admin'), (N'DIRECTOR',N'Director'), (N'HR',N'Human Resource'),
  (N'RESOURCE_MANAGER',N'Resource Manager'), (N'PROJECT_MANAGER',N'Project Manager'),
  (N'TEAM_LEAD',N'Team Lead'), (N'STAFF',N'Staff');
INSERT INTO [dbo].[role](code,name,description,is_active,created_at,updated_at)
SELECT r.code,r.name,r.name,1,@now,NULL FROM @roles r
WHERE NOT EXISTS(SELECT 1 FROM [dbo].[role] x WHERE x.code=r.code);

/* JOB LEVEL (mo rong hon ban cu) */
DECLARE @lv TABLE(code NVARCHAR(50), name NVARCHAR(100), sort_order INT);
INSERT INTO @lv VALUES
  (N'INTERN',N'Thực tập sinh',1), (N'FRESHER',N'Fresher',2), (N'JUNIOR',N'Junior',3),
  (N'MIDDLE',N'Middle',4), (N'SENIOR',N'Senior',5), (N'LEAD',N'Lead',6),
  (N'PRINCIPAL',N'Principal / Expert',7), (N'MANAGER',N'Manager',8),
  (N'DIRECTOR_LEVEL',N'Director Level',9);
INSERT INTO [dbo].[job_level](code,name,description,sort_order,is_active,created_at,updated_at)
SELECT l.code,l.name,N'Cấp bậc '+l.name,l.sort_order,1,@now,NULL FROM @lv l
WHERE NOT EXISTS(SELECT 1 FROM [dbo].[job_level] x WHERE x.code=l.code);

/* JOB POSITION (mo rong hon ban cu) */
DECLARE @pos TABLE(code NVARCHAR(50), name NVARCHAR(150));
INSERT INTO @pos VALUES
  (N'BACKEND_DEV',N'Backend Developer'),
  (N'FRONTEND_DEV',N'Frontend Developer'),
  (N'FULLSTACK_DEV',N'Fullstack Developer'),
  (N'MOBILE_DEV',N'Mobile Developer'),
  (N'QA_ENGINEER',N'QA / Test Engineer'),
  (N'DEVOPS_ENGINEER',N'DevOps Engineer'),
  (N'DATA_ENGINEER',N'Data Engineer'),
  (N'DATA_SCIENTIST',N'Data Scientist'),
  (N'BUSINESS_ANALYST',N'Business Analyst'),
  (N'UIUX_DESIGNER',N'UI/UX Designer'),
  (N'SCRUM_MASTER',N'Scrum Master'),
  (N'TEAM_LEAD',N'Team Lead'),
  (N'PROJECT_MANAGER',N'Project Manager'),
  (N'RESOURCE_MANAGER',N'Resource Manager'),
  (N'HR_SPECIALIST',N'HR Specialist'),
  (N'SYSTEM_ADMIN',N'System Administrator'),
  (N'DIRECTOR',N'Director'),
  (N'SOLUTION_ARCHITECT',N'Solution Architect'),
  (N'SECURITY_ENGINEER',N'Security Engineer'),
  (N'DATABASE_ADMIN',N'Database Administrator'),
  (N'PRODUCT_OWNER',N'Product Owner'),
  (N'TECHNICAL_WRITER',N'Technical Writer'),
  (N'SITE_RELIABILITY_ENGINEER',N'Site Reliability Engineer'),
  (N'QA_LEAD',N'QA Lead');
INSERT INTO [dbo].[job_position](code,name,description,is_active,created_at,updated_at)
SELECT p.code,p.name,p.name,1,@now,NULL FROM @pos p
WHERE NOT EXISTS(SELECT 1 FROM [dbo].[job_position] x WHERE x.code=p.code);

/* SKILL SET (mo rong hon ban cu) */
DECLARE @sk TABLE(code NVARCHAR(50), name NVARCHAR(150), category NVARCHAR(100));
INSERT INTO @sk VALUES
  (N'DOTNET_CORE',N'.NET Core',N'Backend'),
  (N'JAVA_SPRING',N'Java / Spring Boot',N'Backend'),
  (N'NODEJS',N'Node.js',N'Backend'),
  (N'PYTHON_DJANGO',N'Python / Django',N'Backend'),
  (N'GOLANG',N'Golang',N'Backend'),
  (N'CSHARP_ASPNET',N'C# / ASP.NET',N'Backend'),
  (N'MICROSERVICES',N'Microservices',N'Backend'),
  (N'REST_API',N'REST API Design',N'Backend'),
  (N'GRAPHQL',N'GraphQL',N'Backend'),
  (N'SQL_DATABASE',N'SQL Database',N'Backend'),
  (N'REACT',N'React',N'Frontend'),
  (N'ANGULAR',N'Angular',N'Frontend'),
  (N'VUEJS',N'Vue.js',N'Frontend'),
  (N'NEXTJS',N'Next.js',N'Frontend'),
  (N'TYPESCRIPT',N'TypeScript',N'Frontend'),
  (N'HTML_CSS',N'HTML / CSS',N'Frontend'),
  (N'TAILWIND',N'Tailwind CSS',N'Frontend'),
  (N'REDUX',N'Redux / State Mgmt',N'Frontend'),
  (N'ANDROID_KOTLIN',N'Android (Kotlin)',N'Mobile'),
  (N'IOS_SWIFT',N'iOS (Swift)',N'Mobile'),
  (N'FLUTTER',N'Flutter',N'Mobile'),
  (N'REACT_NATIVE',N'React Native',N'Mobile'),
  (N'API_TESTING_POSTMAN',N'API Testing (Postman)',N'QA'),
  (N'AUTOMATION_SELENIUM',N'Automation (Selenium)',N'QA'),
  (N'MANUAL_TESTING',N'Manual Testing',N'QA'),
  (N'CYPRESS',N'Cypress',N'QA'),
  (N'JMETER_PERF',N'Performance (JMeter)',N'QA'),
  (N'TESTNG',N'TestNG / JUnit',N'QA'),
  (N'AWS_CLOUD',N'AWS Cloud',N'DevOps'),
  (N'AZURE_CLOUD',N'Azure Cloud',N'DevOps'),
  (N'GCP_CLOUD',N'Google Cloud Platform',N'DevOps'),
  (N'DOCKER',N'Docker',N'DevOps'),
  (N'KUBERNETES',N'Kubernetes',N'DevOps'),
  (N'CICD_JENKINS',N'CI/CD (Jenkins/GitHub Actions)',N'DevOps'),
  (N'TERRAFORM',N'Terraform',N'DevOps'),
  (N'LINUX_ADMIN',N'Linux Administration',N'DevOps'),
  (N'GIT_VERSION_CONTROL',N'Git / Version Control',N'DevOps'),
  (N'BUSINESS_ANALYSIS',N'Business Analysis',N'BA'),
  (N'REQUIREMENT_ANALYSIS',N'Requirement Analysis',N'BA'),
  (N'UML_MODELING',N'UML Modeling',N'BA'),
  (N'AGILE_SCRUM',N'Agile / Scrum',N'BA'),
  (N'DATA_ENGINEERING',N'Data Engineering / ETL',N'Data'),
  (N'DATA_ANALYSIS',N'Data Analysis',N'Data'),
  (N'MACHINE_LEARNING',N'Machine Learning',N'Data'),
  (N'POWER_BI',N'Power BI / Data Visualization',N'Data'),
  (N'UI_DESIGN',N'UI Design',N'Design'),
  (N'UX_RESEARCH',N'UX Research',N'Design'),
  (N'PROTOTYPING',N'Prototyping (Figma)',N'Design'),
  (N'DESIGN_SYSTEM',N'Design System',N'Design'),
  (N'TECHNICAL_WRITING',N'Technical Writing',N'Soft Skill'),
  (N'MENTORING',N'Mentoring / Coaching',N'Soft Skill'),
  (N'STAKEHOLDER_MGMT',N'Stakeholder Management',N'Soft Skill');
INSERT INTO [dbo].[skill_set](code,name,category,description,is_active,created_at,updated_at)
SELECT s.code,s.name,s.category,N'Kỹ năng '+s.name,1,@now,NULL FROM @sk s
WHERE NOT EXISTS(SELECT 1 FROM [dbo].[skill_set] x WHERE x.code=s.code);

/* PROJECT TYPE (mo rong hon ban cu) */
DECLARE @pt TABLE(code NVARCHAR(50), name NVARCHAR(100), descr NVARCHAR(500));
INSERT INTO @pt VALUES
  (N'NEW_DEVELOPMENT',N'Phát triển mới',N'Dự án xây dựng sản phẩm/hệ thống mới hoàn toàn'),
  (N'ENHANCEMENT',N'Nâng cấp / Mở rộng',N'Dự án bổ sung tính năng cho hệ thống hiện có'),
  (N'MAINTENANCE',N'Bảo trì',N'Dự án bảo trì, sửa lỗi hệ thống hiện có'),
  (N'MIGRATION',N'Di trú hệ thống',N'Dự án chuyển đổi nền tảng, di trú dữ liệu'),
  (N'RESEARCH_POC',N'Nghiên cứu / POC',N'Dự án nghiên cứu, chứng minh khái niệm'),
  (N'OUTSOURCING',N'Gia công phần mềm',N'Dự án nhận gia công cho khách hàng nước ngoài'),
  (N'INTERNAL_TOOL',N'Công cụ nội bộ',N'Dự án xây dựng công cụ phục vụ nội bộ công ty');
INSERT INTO [dbo].[project_type](code,name,description,is_active,created_at,updated_at)
SELECT p.code,p.name,p.descr,1,@now,NULL FROM @pt p
WHERE NOT EXISTS(SELECT 1 FROM [dbo].[project_type] x WHERE x.code=p.code);

/* REPORT TYPE (mo rong hon ban cu) */
DECLARE @rt TABLE(code NVARCHAR(50), name NVARCHAR(150));
INSERT INTO @rt VALUES
  (N'PROGRESS',N'Báo cáo tiến độ'),
  (N'RESOURCE_REQUEST',N'Báo cáo yêu cầu nhân sự'),
  (N'ISSUE',N'Báo cáo vấn đề / rủi ro'),
  (N'QUALITY',N'Báo cáo chất lượng'),
  (N'FINANCIAL',N'Báo cáo tài chính dự án'),
  (N'RETROSPECTIVE',N'Báo cáo tổng kết / rút kinh nghiệm');
INSERT INTO [dbo].[report_type](code,name,description,is_active,created_at,updated_at)
SELECT r.code,r.name,r.name,1,@now,NULL FROM @rt r
WHERE NOT EXISTS(SELECT 1 FROM [dbo].[report_type] x WHERE x.code=r.code);

/* DEPARTMENT (9 phong ban - moi TL phu trach 1 phong, sau khi co staff se UPDATE leader) */
DECLARE @dept TABLE(dept_key NVARCHAR(20), team_name NVARCHAR(150), pos_code NVARCHAR(50), dept_code NVARCHAR(50));
INSERT INTO @dept VALUES
  (N'backend',N'Backend Team',N'BACKEND_DEV',N'DEP-BE'),
  (N'frontend',N'Frontend Team',N'FRONTEND_DEV',N'DEP-FE'),
  (N'fullstack',N'Fullstack Team',N'FULLSTACK_DEV',N'DEP-FS'),
  (N'mobile',N'Mobile Team',N'MOBILE_DEV',N'DEP-MOB'),
  (N'qa',N'QA Team',N'QA_ENGINEER',N'DEP-QA'),
  (N'devops',N'DevOps Team',N'DEVOPS_ENGINEER',N'DEP-DEVOPS'),
  (N'data',N'Data Team',N'DATA_ENGINEER',N'DEP-DATA'),
  (N'ba',N'Business Analysis Team',N'BUSINESS_ANALYST',N'DEP-BA'),
  (N'uiux',N'UI/UX Team',N'UIUX_DESIGNER',N'DEP-UIUX');
INSERT INTO [dbo].[department](name,leader_staff_id,job_position_id,description,is_deleted,code,is_active,created_at,updated_at)
SELECT d.team_name,NULL,jp.job_position_id,N'Phòng ban '+d.team_name,0,d.dept_code,1,@now,NULL
FROM @dept d JOIN [dbo].[job_position] jp ON jp.code=d.pos_code
WHERE NOT EXISTS(SELECT 1 FROM [dbo].[department] x WHERE x.code=d.dept_code);

/* STAFF + ACCOUNT (100 tai khoan, password bcrypt('123456'), username de nho: be1, fe1, tl.be, pm1, rm1, hr1, admin, director) */
DECLARE @pwd NVARCHAR(512)=N'$2a$10$Tm7.V3xSlbC3X8kgcSXBxeLgX6PDOqTEhVzME767ppyO9fJMp6dTC';
DECLARE @staff TABLE(emp NVARCHAR(50),fullname NVARCHAR(200),email NVARCHAR(254),username NVARCHAR(100),role_code NVARCHAR(50),pos_code NVARCHAR(50),lvl_code NVARCHAR(50),dept_key NVARCHAR(20));
INSERT INTO @staff VALUES
  (N'TL-001',N'Nguyễn Quốc Hải',N'tl.be@prms.local',N'tl.be',N'TEAM_LEAD',N'BACKEND_DEV',N'LEAD',N'backend'),
  (N'TL-002',N'Hoàng Hữu Vũ',N'tl.fe@prms.local',N'tl.fe',N'TEAM_LEAD',N'FRONTEND_DEV',N'LEAD',N'frontend'),
  (N'TL-003',N'Đoàn Minh Bình',N'tl.fs@prms.local',N'tl.fs',N'TEAM_LEAD',N'FULLSTACK_DEV',N'LEAD',N'fullstack'),
  (N'TL-004',N'Lê Công Hải',N'tl.mob@prms.local',N'tl.mob',N'TEAM_LEAD',N'MOBILE_DEV',N'LEAD',N'mobile'),
  (N'TL-005',N'Trịnh Công Đạt',N'tl.qa@prms.local',N'tl.qa',N'TEAM_LEAD',N'QA_ENGINEER',N'LEAD',N'qa'),
  (N'TL-006',N'Vũ Bích Oanh',N'tl.devops@prms.local',N'tl.devops',N'TEAM_LEAD',N'DEVOPS_ENGINEER',N'LEAD',N'devops'),
  (N'TL-007',N'Đào Thị Tuyết',N'tl.data@prms.local',N'tl.data',N'TEAM_LEAD',N'DATA_ENGINEER',N'LEAD',N'data'),
  (N'TL-008',N'Cao Minh Khoa',N'tl.ba@prms.local',N'tl.ba',N'TEAM_LEAD',N'BUSINESS_ANALYST',N'LEAD',N'ba');
INSERT INTO @staff VALUES
  (N'TL-009',N'Hoàng Kim Tuyết',N'tl.uiux@prms.local',N'tl.uiux',N'TEAM_LEAD',N'UIUX_DESIGNER',N'LEAD',N'uiux'),
  (N'STA-001',N'Phạm Ngọc Lan',N'be1@prms.local',N'be1',N'STAFF',N'BACKEND_DEV',N'INTERN',N'backend'),
  (N'STA-002',N'Thái Tuyết Phương',N'be2@prms.local',N'be2',N'STAFF',N'BACKEND_DEV',N'JUNIOR',N'backend'),
  (N'STA-003',N'Lương Thanh Tài',N'be3@prms.local',N'be3',N'STAFF',N'BACKEND_DEV',N'INTERN',N'backend'),
  (N'STA-004',N'Lê Mỹ Hoa',N'be4@prms.local',N'be4',N'STAFF',N'BACKEND_DEV',N'SENIOR',N'backend'),
  (N'STA-005',N'Đoàn Kim Trang',N'be5@prms.local',N'be5',N'STAFF',N'BACKEND_DEV',N'INTERN',N'backend'),
  (N'STA-006',N'Tô Công Kiên',N'be6@prms.local',N'be6',N'STAFF',N'BACKEND_DEV',N'JUNIOR',N'backend'),
  (N'STA-007',N'Thái Công Tân',N'be7@prms.local',N'be7',N'STAFF',N'BACKEND_DEV',N'INTERN',N'backend');
INSERT INTO @staff VALUES
  (N'STA-008',N'Võ Bích Quyên',N'be8@prms.local',N'be8',N'STAFF',N'BACKEND_DEV',N'JUNIOR',N'backend'),
  (N'STA-009',N'Đỗ Xuân Giang',N'be9@prms.local',N'be9',N'STAFF',N'BACKEND_DEV',N'JUNIOR',N'backend'),
  (N'STA-010',N'Vương Đình Tài',N'be10@prms.local',N'be10',N'STAFF',N'BACKEND_DEV',N'FRESHER',N'backend'),
  (N'STA-011',N'Dương Minh Hùng',N'be11@prms.local',N'be11',N'STAFF',N'BACKEND_DEV',N'SENIOR',N'backend'),
  (N'STA-012',N'Tô Xuân Quang',N'be12@prms.local',N'be12',N'STAFF',N'BACKEND_DEV',N'INTERN',N'backend'),
  (N'STA-013',N'Kiều Văn Phong',N'fe1@prms.local',N'fe1',N'STAFF',N'FRONTEND_DEV',N'JUNIOR',N'frontend'),
  (N'STA-014',N'Võ Ngọc Hà',N'fe2@prms.local',N'fe2',N'STAFF',N'FRONTEND_DEV',N'SENIOR',N'frontend'),
  (N'STA-015',N'Phan Bích Lan',N'fe3@prms.local',N'fe3',N'STAFF',N'FRONTEND_DEV',N'MIDDLE',N'frontend');
INSERT INTO @staff VALUES
  (N'STA-016',N'Võ Đình Hải',N'fe4@prms.local',N'fe4',N'STAFF',N'FRONTEND_DEV',N'SENIOR',N'frontend'),
  (N'STA-017',N'Lương Phương Linh',N'fe5@prms.local',N'fe5',N'STAFF',N'FRONTEND_DEV',N'SENIOR',N'frontend'),
  (N'STA-018',N'Đỗ Kim Diễm',N'fe6@prms.local',N'fe6',N'STAFF',N'FRONTEND_DEV',N'SENIOR',N'frontend'),
  (N'STA-019',N'Lê Thị Xuân',N'fe7@prms.local',N'fe7',N'STAFF',N'FRONTEND_DEV',N'INTERN',N'frontend'),
  (N'STA-020',N'Chu Đình Phong',N'fe8@prms.local',N'fe8',N'STAFF',N'FRONTEND_DEV',N'MIDDLE',N'frontend'),
  (N'STA-021',N'Hồ Minh Tuấn',N'fe9@prms.local',N'fe9',N'STAFF',N'FRONTEND_DEV',N'MIDDLE',N'frontend'),
  (N'STA-022',N'Trịnh Thị Thảo',N'fe10@prms.local',N'fe10',N'STAFF',N'FRONTEND_DEV',N'INTERN',N'frontend'),
  (N'STA-023',N'Mai Tuyết Dung',N'fe11@prms.local',N'fe11',N'STAFF',N'FRONTEND_DEV',N'JUNIOR',N'frontend');
INSERT INTO @staff VALUES
  (N'STA-024',N'Huỳnh Bích Anh',N'fs1@prms.local',N'fs1',N'STAFF',N'FULLSTACK_DEV',N'JUNIOR',N'fullstack'),
  (N'STA-025',N'Đinh Hữu Tân',N'fs2@prms.local',N'fs2',N'STAFF',N'FULLSTACK_DEV',N'JUNIOR',N'fullstack'),
  (N'STA-026',N'Hoàng Xuân Kiên',N'fs3@prms.local',N'fs3',N'STAFF',N'FULLSTACK_DEV',N'FRESHER',N'fullstack'),
  (N'STA-027',N'Vương Xuân Quân',N'fs4@prms.local',N'fs4',N'STAFF',N'FULLSTACK_DEV',N'INTERN',N'fullstack'),
  (N'STA-028',N'Tăng Xuân Trung',N'fs5@prms.local',N'fs5',N'STAFF',N'FULLSTACK_DEV',N'JUNIOR',N'fullstack'),
  (N'STA-029',N'Trần Công Trung',N'fs6@prms.local',N'fs6',N'STAFF',N'FULLSTACK_DEV',N'SENIOR',N'fullstack'),
  (N'STA-030',N'Lê Thanh Quang',N'fs7@prms.local',N'fs7',N'STAFF',N'FULLSTACK_DEV',N'INTERN',N'fullstack'),
  (N'STA-031',N'Hoàng Thanh Tài',N'fs8@prms.local',N'fs8',N'STAFF',N'FULLSTACK_DEV',N'FRESHER',N'fullstack');
INSERT INTO @staff VALUES
  (N'STA-032',N'Đinh Phương Linh',N'mob1@prms.local',N'mob1',N'STAFF',N'MOBILE_DEV',N'FRESHER',N'mobile'),
  (N'STA-033',N'Cao Quốc Minh',N'mob2@prms.local',N'mob2',N'STAFF',N'MOBILE_DEV',N'JUNIOR',N'mobile'),
  (N'STA-034',N'Lâm Mỹ Mai',N'mob3@prms.local',N'mob3',N'STAFF',N'MOBILE_DEV',N'INTERN',N'mobile'),
  (N'STA-035',N'Vũ Hữu Khoa',N'mob4@prms.local',N'mob4',N'STAFF',N'MOBILE_DEV',N'INTERN',N'mobile'),
  (N'STA-036',N'Đoàn Công An',N'mob5@prms.local',N'mob5',N'STAFF',N'MOBILE_DEV',N'INTERN',N'mobile'),
  (N'STA-037',N'Vũ Hữu Trung',N'mob6@prms.local',N'mob6',N'STAFF',N'MOBILE_DEV',N'INTERN',N'mobile'),
  (N'STA-038',N'Lê Mỹ Hạnh',N'mob7@prms.local',N'mob7',N'STAFF',N'MOBILE_DEV',N'JUNIOR',N'mobile'),
  (N'STA-039',N'Phan Mỹ Diễm',N'mob8@prms.local',N'mob8',N'STAFF',N'MOBILE_DEV',N'SENIOR',N'mobile');
INSERT INTO @staff VALUES
  (N'STA-040',N'Vũ Bích Uyên',N'mob9@prms.local',N'mob9',N'STAFF',N'MOBILE_DEV',N'MIDDLE',N'mobile'),
  (N'STA-041',N'Phạm Hữu Vũ',N'qa1@prms.local',N'qa1',N'STAFF',N'QA_ENGINEER',N'MIDDLE',N'qa'),
  (N'STA-042',N'Ngô Hồng Mai',N'qa2@prms.local',N'qa2',N'STAFF',N'QA_ENGINEER',N'INTERN',N'qa'),
  (N'STA-043',N'Trần Minh Hoàng',N'qa3@prms.local',N'qa3',N'STAFF',N'QA_ENGINEER',N'JUNIOR',N'qa'),
  (N'STA-044',N'Vũ Công Giang',N'qa4@prms.local',N'qa4',N'STAFF',N'QA_ENGINEER',N'SENIOR',N'qa'),
  (N'STA-045',N'Hoàng Hồng Giang',N'qa5@prms.local',N'qa5',N'STAFF',N'QA_ENGINEER',N'JUNIOR',N'qa'),
  (N'STA-046',N'Vũ Ngọc Mai',N'qa6@prms.local',N'qa6',N'STAFF',N'QA_ENGINEER',N'SENIOR',N'qa'),
  (N'STA-047',N'Trần Anh Quang',N'qa7@prms.local',N'qa7',N'STAFF',N'QA_ENGINEER',N'INTERN',N'qa');
INSERT INTO @staff VALUES
  (N'STA-048',N'Tăng Công Đông',N'qa8@prms.local',N'qa8',N'STAFF',N'QA_ENGINEER',N'MIDDLE',N'qa'),
  (N'STA-049',N'Lý Kim Xuân',N'qa9@prms.local',N'qa9',N'STAFF',N'QA_ENGINEER',N'MIDDLE',N'qa'),
  (N'STA-050',N'Huỳnh Minh An',N'qa10@prms.local',N'qa10',N'STAFF',N'QA_ENGINEER',N'MIDDLE',N'qa'),
  (N'STA-051',N'Tăng Bích Hoa',N'qa11@prms.local',N'qa11',N'STAFF',N'QA_ENGINEER',N'MIDDLE',N'qa'),
  (N'STA-052',N'Hoàng Kim Hoa',N'devops1@prms.local',N'devops1',N'STAFF',N'DEVOPS_ENGINEER',N'FRESHER',N'devops'),
  (N'STA-053',N'Đoàn Anh Bình',N'devops2@prms.local',N'devops2',N'STAFF',N'DEVOPS_ENGINEER',N'JUNIOR',N'devops'),
  (N'STA-054',N'Trần Đức Quân',N'devops3@prms.local',N'devops3',N'STAFF',N'DEVOPS_ENGINEER',N'SENIOR',N'devops'),
  (N'STA-055',N'Trần Anh Cường',N'devops4@prms.local',N'devops4',N'STAFF',N'DEVOPS_ENGINEER',N'FRESHER',N'devops');
INSERT INTO @staff VALUES
  (N'STA-056',N'Vương Hữu Vũ',N'devops5@prms.local',N'devops5',N'STAFF',N'DEVOPS_ENGINEER',N'FRESHER',N'devops'),
  (N'STA-057',N'Phạm Phương Hạnh',N'devops6@prms.local',N'devops6',N'STAFF',N'DEVOPS_ENGINEER',N'SENIOR',N'devops'),
  (N'STA-058',N'Vương Hữu Nam',N'devops7@prms.local',N'devops7',N'STAFF',N'DEVOPS_ENGINEER',N'SENIOR',N'devops'),
  (N'STA-059',N'Tăng Diệu Hà',N'devops8@prms.local',N'devops8',N'STAFF',N'DEVOPS_ENGINEER',N'JUNIOR',N'devops'),
  (N'STA-060',N'Võ Minh Duy',N'data1@prms.local',N'data1',N'STAFF',N'DATA_ENGINEER',N'JUNIOR',N'data'),
  (N'STA-061',N'Bùi Ngọc Anh',N'data2@prms.local',N'data2',N'STAFF',N'DATA_ENGINEER',N'MIDDLE',N'data'),
  (N'STA-062',N'Lê Anh Giang',N'data3@prms.local',N'data3',N'STAFF',N'DATA_ENGINEER',N'SENIOR',N'data'),
  (N'STA-063',N'Hoàng Tuyết Yến',N'data4@prms.local',N'data4',N'STAFF',N'DATA_ENGINEER',N'INTERN',N'data');
INSERT INTO @staff VALUES
  (N'STA-064',N'Đỗ Quốc Đông',N'data5@prms.local',N'data5',N'STAFF',N'DATA_ENGINEER',N'MIDDLE',N'data'),
  (N'STA-065',N'Vương Mỹ Anh',N'data6@prms.local',N'data6',N'STAFF',N'DATA_ENGINEER',N'SENIOR',N'data'),
  (N'STA-066',N'Tăng Ngọc Yến',N'data7@prms.local',N'data7',N'STAFF',N'DATA_ENGINEER',N'FRESHER',N'data'),
  (N'STA-067',N'Phạm Ngọc Trâm',N'ba1@prms.local',N'ba1',N'STAFF',N'BUSINESS_ANALYST',N'SENIOR',N'ba'),
  (N'STA-068',N'Võ Quốc Tuấn',N'ba2@prms.local',N'ba2',N'STAFF',N'BUSINESS_ANALYST',N'FRESHER',N'ba'),
  (N'STA-069',N'Phan Diệu Ngọc',N'ba3@prms.local',N'ba3',N'STAFF',N'BUSINESS_ANALYST',N'MIDDLE',N'ba'),
  (N'STA-070',N'Lâm Thị Cúc',N'ba4@prms.local',N'ba4',N'STAFF',N'BUSINESS_ANALYST',N'MIDDLE',N'ba'),
  (N'STA-071',N'Trần Thị Huệ',N'ba5@prms.local',N'ba5',N'STAFF',N'BUSINESS_ANALYST',N'FRESHER',N'ba');
INSERT INTO @staff VALUES
  (N'STA-072',N'Huỳnh Bích Nhi',N'ba6@prms.local',N'ba6',N'STAFF',N'BUSINESS_ANALYST',N'MIDDLE',N'ba'),
  (N'STA-073',N'Phạm Hữu Trung',N'ba7@prms.local',N'ba7',N'STAFF',N'BUSINESS_ANALYST',N'FRESHER',N'ba'),
  (N'STA-074',N'Kiều Xuân Thắng',N'ba8@prms.local',N'ba8',N'STAFF',N'BUSINESS_ANALYST',N'SENIOR',N'ba'),
  (N'STA-075',N'Ngô Đình Bình',N'uiux1@prms.local',N'uiux1',N'STAFF',N'UIUX_DESIGNER',N'JUNIOR',N'uiux'),
  (N'STA-076',N'Lâm Thị Yến',N'uiux2@prms.local',N'uiux2',N'STAFF',N'UIUX_DESIGNER',N'JUNIOR',N'uiux'),
  (N'STA-077',N'Tô Công Vũ',N'uiux3@prms.local',N'uiux3',N'STAFF',N'UIUX_DESIGNER',N'INTERN',N'uiux'),
  (N'STA-078',N'Mai Mỹ Yến',N'uiux4@prms.local',N'uiux4',N'STAFF',N'UIUX_DESIGNER',N'MIDDLE',N'uiux'),
  (N'STA-079',N'Tăng Công Tân',N'uiux5@prms.local',N'uiux5',N'STAFF',N'UIUX_DESIGNER',N'FRESHER',N'uiux');
INSERT INTO @staff VALUES
  (N'STA-080',N'Lâm Minh An',N'uiux6@prms.local',N'uiux6',N'STAFF',N'UIUX_DESIGNER',N'FRESHER',N'uiux'),
  (N'PM-001',N'Đào Hồng Uyên',N'pm1@prms.local',N'pm1',N'PROJECT_MANAGER',N'PROJECT_MANAGER',N'SENIOR',NULL),
  (N'PM-002',N'Võ Đình Phong',N'pm2@prms.local',N'pm2',N'PROJECT_MANAGER',N'PROJECT_MANAGER',N'SENIOR',NULL),
  (N'PM-003',N'Hồ Văn Tân',N'pm3@prms.local',N'pm3',N'PROJECT_MANAGER',N'PROJECT_MANAGER',N'SENIOR',NULL),
  (N'PM-004',N'Vũ Kim Vân',N'pm4@prms.local',N'pm4',N'PROJECT_MANAGER',N'PROJECT_MANAGER',N'SENIOR',NULL),
  (N'RM-001',N'Đỗ Diệu Vân',N'rm1@prms.local',N'rm1',N'RESOURCE_MANAGER',N'RESOURCE_MANAGER',N'SENIOR',NULL),
  (N'RM-002',N'Vũ Văn Vũ',N'rm2@prms.local',N'rm2',N'RESOURCE_MANAGER',N'RESOURCE_MANAGER',N'SENIOR',NULL),
  (N'RM-003',N'Hồ Xuân Hùng',N'rm3@prms.local',N'rm3',N'RESOURCE_MANAGER',N'RESOURCE_MANAGER',N'SENIOR',NULL);
INSERT INTO @staff VALUES
  (N'HR-001',N'Mai Quốc Long',N'hr1@prms.local',N'hr1',N'HR',N'HR_SPECIALIST',N'MIDDLE',NULL),
  (N'HR-002',N'Tô Mỹ Huệ',N'hr2@prms.local',N'hr2',N'HR',N'HR_SPECIALIST',N'MIDDLE',NULL),
  (N'ADM-001',N'Quản Trị Hệ Thống',N'admin@prms.local',N'admin',N'ADMIN',N'SYSTEM_ADMIN',N'SENIOR',NULL),
  (N'DIR-001',N'Giám Đốc Điều Hành',N'director@prms.local',N'director',N'DIRECTOR',N'DIRECTOR',N'PRINCIPAL',NULL);

INSERT INTO [dbo].[staff](employee_code,full_name,email,phone,department_id,job_position_id,job_level_id,contract_type,active_from,active_to,status,is_deleted,core_employee,created_at,updated_at,department)
SELECT s.emp,s.fullname,s.email,NULL,d.department_id,jp.job_position_id,jl.job_level_id,N'FULL_TIME',CAST(@now AS DATE),NULL,N'ACTIVE',0,0,@now,NULL,dk.team_name
FROM @staff s
LEFT JOIN [dbo].[job_position] jp ON jp.code=s.pos_code
LEFT JOIN [dbo].[job_level] jl ON jl.code=s.lvl_code
LEFT JOIN @dept dk ON dk.dept_key = s.dept_key
LEFT JOIN [dbo].[department] d ON d.code = dk.dept_code
WHERE NOT EXISTS(SELECT 1 FROM [dbo].[staff] x WHERE x.employee_code=s.emp);

INSERT INTO [dbo].[account](staff_id,role_id,username,email,password_hash,auth_method,status,failed_login_count,last_login_at,is_deleted,created_at,updated_at)
SELECT st.staff_id,r.role_id,s.username,s.email,@pwd,N'LOCAL',N'ACTIVE',0,NULL,0,@now,NULL
FROM @staff s
JOIN [dbo].[staff] st ON st.employee_code=s.emp
JOIN [dbo].[role] r ON r.code=s.role_code
WHERE NOT EXISTS(SELECT 1 FROM [dbo].[account] a WHERE a.username=s.username);

/* GAN TEAM LEAD lam truong phong dung department (theo username tl.<prefix>) */
UPDATE d SET leader_staff_id = st.staff_id
FROM [dbo].[department] d
JOIN [dbo].[account] a
  ON a.username = N'tl.' + LOWER(REPLACE(d.code, N'DEP-', N''))
     COLLATE Latin1_General_CI_AI
JOIN [dbo].[staff] st ON st.staff_id = a.staff_id;

/* GAN KY NANG cho tung nhan su - moi nguoi 3-5 ky nang (skill chinh theo vi tri
   + 2 skill "bonus" xoay vong khac nhau), de trong cung team van co the
   khac skillset voi nhau, dung yeu cau nghiep vu moi. */
DECLARE @ss TABLE(username NVARCHAR(100), skill_code NVARCHAR(50));
INSERT INTO @ss VALUES
  (N'tl.be',N'JAVA_SPRING'),
  (N'tl.be',N'REST_API'),
  (N'tl.be',N'SQL_DATABASE'),
  (N'tl.be',N'AGILE_SCRUM'),
  (N'tl.be',N'AWS_CLOUD'),
  (N'tl.fe',N'REACT'),
  (N'tl.fe',N'TYPESCRIPT'),
  (N'tl.fe',N'HTML_CSS'),
  (N'tl.fe',N'AWS_CLOUD'),
  (N'tl.fe',N'DOCKER'),
  (N'tl.fs',N'JAVA_SPRING'),
  (N'tl.fs',N'REACT'),
  (N'tl.fs',N'REST_API'),
  (N'tl.fs',N'AZURE_CLOUD'),
  (N'tl.fs',N'CICD_JENKINS'),
  (N'tl.mob',N'ANDROID_KOTLIN'),
  (N'tl.mob',N'FLUTTER'),
  (N'tl.mob',N'REACT_NATIVE'),
  (N'tl.mob',N'GIT_VERSION_CONTROL'),
  (N'tl.mob',N'AGILE_SCRUM'),
  (N'tl.qa',N'MANUAL_TESTING'),
  (N'tl.qa',N'AUTOMATION_SELENIUM'),
  (N'tl.qa',N'API_TESTING_POSTMAN'),
  (N'tl.qa',N'DOCKER'),
  (N'tl.qa',N'GIT_VERSION_CONTROL'),
  (N'tl.devops',N'DOCKER'),
  (N'tl.devops',N'KUBERNETES'),
  (N'tl.devops',N'CICD_JENKINS'),
  (N'tl.devops',N'TYPESCRIPT'),
  (N'tl.devops',N'SQL_DATABASE'),
  (N'tl.data',N'DATA_ENGINEERING'),
  (N'tl.data',N'SQL_DATABASE'),
  (N'tl.data',N'PYTHON_DJANGO'),
  (N'tl.data',N'MENTORING'),
  (N'tl.ba',N'BUSINESS_ANALYSIS'),
  (N'tl.ba',N'REQUIREMENT_ANALYSIS'),
  (N'tl.ba',N'UML_MODELING'),
  (N'tl.ba',N'CICD_JENKINS'),
  (N'tl.ba',N'AZURE_CLOUD'),
  (N'tl.uiux',N'UI_DESIGN');
INSERT INTO @ss VALUES
  (N'tl.uiux',N'UX_RESEARCH'),
  (N'tl.uiux',N'PROTOTYPING'),
  (N'tl.uiux',N'TECHNICAL_WRITING'),
  (N'tl.uiux',N'TYPESCRIPT'),
  (N'be1',N'DOTNET_CORE'),
  (N'be1',N'JAVA_SPRING'),
  (N'be1',N'REST_API'),
  (N'be1',N'SQL_DATABASE'),
  (N'be1',N'MENTORING'),
  (N'be1',N'TECHNICAL_WRITING'),
  (N'be2',N'JAVA_SPRING'),
  (N'be2',N'REST_API'),
  (N'be2',N'SQL_DATABASE'),
  (N'be2',N'AGILE_SCRUM'),
  (N'be2',N'AWS_CLOUD'),
  (N'be3',N'DOTNET_CORE'),
  (N'be3',N'JAVA_SPRING'),
  (N'be3',N'REST_API'),
  (N'be3',N'SQL_DATABASE'),
  (N'be3',N'AWS_CLOUD'),
  (N'be3',N'DOCKER'),
  (N'be4',N'JAVA_SPRING'),
  (N'be4',N'REST_API'),
  (N'be4',N'SQL_DATABASE'),
  (N'be4',N'AZURE_CLOUD'),
  (N'be4',N'CICD_JENKINS'),
  (N'be5',N'DOTNET_CORE'),
  (N'be5',N'JAVA_SPRING'),
  (N'be5',N'REST_API'),
  (N'be5',N'SQL_DATABASE'),
  (N'be5',N'GIT_VERSION_CONTROL'),
  (N'be5',N'AGILE_SCRUM'),
  (N'be6',N'JAVA_SPRING'),
  (N'be6',N'REST_API'),
  (N'be6',N'SQL_DATABASE'),
  (N'be6',N'DOCKER'),
  (N'be6',N'GIT_VERSION_CONTROL'),
  (N'be7',N'DOTNET_CORE'),
  (N'be7',N'JAVA_SPRING'),
  (N'be7',N'REST_API');
INSERT INTO @ss VALUES
  (N'be7',N'SQL_DATABASE'),
  (N'be7',N'TYPESCRIPT'),
  (N'be8',N'JAVA_SPRING'),
  (N'be8',N'REST_API'),
  (N'be8',N'SQL_DATABASE'),
  (N'be8',N'MENTORING'),
  (N'be9',N'DOTNET_CORE'),
  (N'be9',N'JAVA_SPRING'),
  (N'be9',N'REST_API'),
  (N'be9',N'SQL_DATABASE'),
  (N'be9',N'CICD_JENKINS'),
  (N'be9',N'AZURE_CLOUD'),
  (N'be10',N'JAVA_SPRING'),
  (N'be10',N'REST_API'),
  (N'be10',N'SQL_DATABASE'),
  (N'be10',N'TECHNICAL_WRITING'),
  (N'be10',N'TYPESCRIPT'),
  (N'be11',N'DOTNET_CORE'),
  (N'be11',N'JAVA_SPRING'),
  (N'be11',N'REST_API'),
  (N'be11',N'SQL_DATABASE'),
  (N'be11',N'MENTORING'),
  (N'be11',N'TECHNICAL_WRITING'),
  (N'be12',N'JAVA_SPRING'),
  (N'be12',N'REST_API'),
  (N'be12',N'SQL_DATABASE'),
  (N'be12',N'AGILE_SCRUM'),
  (N'be12',N'AWS_CLOUD'),
  (N'fe1',N'REACT'),
  (N'fe1',N'TYPESCRIPT'),
  (N'fe1',N'HTML_CSS'),
  (N'fe1',N'AWS_CLOUD'),
  (N'fe1',N'DOCKER'),
  (N'fe2',N'REACT'),
  (N'fe2',N'TYPESCRIPT'),
  (N'fe2',N'HTML_CSS'),
  (N'fe2',N'AZURE_CLOUD'),
  (N'fe2',N'CICD_JENKINS'),
  (N'fe3',N'REACT'),
  (N'fe3',N'TYPESCRIPT');
INSERT INTO @ss VALUES
  (N'fe3',N'HTML_CSS'),
  (N'fe3',N'GIT_VERSION_CONTROL'),
  (N'fe3',N'AGILE_SCRUM'),
  (N'fe4',N'REACT'),
  (N'fe4',N'TYPESCRIPT'),
  (N'fe4',N'HTML_CSS'),
  (N'fe4',N'DOCKER'),
  (N'fe4',N'GIT_VERSION_CONTROL'),
  (N'fe5',N'REACT'),
  (N'fe5',N'TYPESCRIPT'),
  (N'fe5',N'HTML_CSS'),
  (N'fe5',N'SQL_DATABASE'),
  (N'fe6',N'REACT'),
  (N'fe6',N'TYPESCRIPT'),
  (N'fe6',N'HTML_CSS'),
  (N'fe6',N'SQL_DATABASE'),
  (N'fe6',N'MENTORING'),
  (N'fe7',N'REACT'),
  (N'fe7',N'TYPESCRIPT'),
  (N'fe7',N'HTML_CSS'),
  (N'fe7',N'CICD_JENKINS'),
  (N'fe7',N'AZURE_CLOUD'),
  (N'fe8',N'REACT'),
  (N'fe8',N'TYPESCRIPT'),
  (N'fe8',N'HTML_CSS'),
  (N'fe8',N'TECHNICAL_WRITING'),
  (N'fe9',N'REACT'),
  (N'fe9',N'TYPESCRIPT'),
  (N'fe9',N'HTML_CSS'),
  (N'fe9',N'MENTORING'),
  (N'fe9',N'TECHNICAL_WRITING'),
  (N'fe10',N'REACT'),
  (N'fe10',N'TYPESCRIPT'),
  (N'fe10',N'HTML_CSS'),
  (N'fe10',N'AGILE_SCRUM'),
  (N'fe10',N'AWS_CLOUD'),
  (N'fe11',N'REACT'),
  (N'fe11',N'TYPESCRIPT'),
  (N'fe11',N'HTML_CSS'),
  (N'fe11',N'AWS_CLOUD');
INSERT INTO @ss VALUES
  (N'fe11',N'DOCKER'),
  (N'fs1',N'JAVA_SPRING'),
  (N'fs1',N'REACT'),
  (N'fs1',N'REST_API'),
  (N'fs1',N'AZURE_CLOUD'),
  (N'fs1',N'CICD_JENKINS'),
  (N'fs2',N'JAVA_SPRING'),
  (N'fs2',N'REACT'),
  (N'fs2',N'REST_API'),
  (N'fs2',N'GIT_VERSION_CONTROL'),
  (N'fs2',N'AGILE_SCRUM'),
  (N'fs3',N'JAVA_SPRING'),
  (N'fs3',N'REACT'),
  (N'fs3',N'REST_API'),
  (N'fs3',N'DOCKER'),
  (N'fs3',N'GIT_VERSION_CONTROL'),
  (N'fs4',N'JAVA_SPRING'),
  (N'fs4',N'REACT'),
  (N'fs4',N'REST_API'),
  (N'fs4',N'TYPESCRIPT'),
  (N'fs4',N'SQL_DATABASE'),
  (N'fs5',N'JAVA_SPRING'),
  (N'fs5',N'REACT'),
  (N'fs5',N'REST_API'),
  (N'fs5',N'SQL_DATABASE'),
  (N'fs5',N'MENTORING'),
  (N'fs6',N'JAVA_SPRING'),
  (N'fs6',N'REACT'),
  (N'fs6',N'REST_API'),
  (N'fs6',N'CICD_JENKINS'),
  (N'fs6',N'AZURE_CLOUD'),
  (N'fs7',N'JAVA_SPRING'),
  (N'fs7',N'REACT'),
  (N'fs7',N'REST_API'),
  (N'fs7',N'TECHNICAL_WRITING'),
  (N'fs7',N'TYPESCRIPT'),
  (N'fs8',N'JAVA_SPRING'),
  (N'fs8',N'REACT'),
  (N'fs8',N'REST_API'),
  (N'fs8',N'MENTORING');
INSERT INTO @ss VALUES
  (N'fs8',N'TECHNICAL_WRITING'),
  (N'mob1',N'ANDROID_KOTLIN'),
  (N'mob1',N'FLUTTER'),
  (N'mob1',N'REACT_NATIVE'),
  (N'mob1',N'AGILE_SCRUM'),
  (N'mob1',N'AWS_CLOUD'),
  (N'mob2',N'ANDROID_KOTLIN'),
  (N'mob2',N'FLUTTER'),
  (N'mob2',N'REACT_NATIVE'),
  (N'mob2',N'AWS_CLOUD'),
  (N'mob2',N'DOCKER'),
  (N'mob3',N'ANDROID_KOTLIN'),
  (N'mob3',N'FLUTTER'),
  (N'mob3',N'REACT_NATIVE'),
  (N'mob3',N'AZURE_CLOUD'),
  (N'mob3',N'CICD_JENKINS'),
  (N'mob4',N'ANDROID_KOTLIN'),
  (N'mob4',N'FLUTTER'),
  (N'mob4',N'REACT_NATIVE'),
  (N'mob4',N'GIT_VERSION_CONTROL'),
  (N'mob4',N'AGILE_SCRUM'),
  (N'mob5',N'ANDROID_KOTLIN'),
  (N'mob5',N'FLUTTER'),
  (N'mob5',N'REACT_NATIVE'),
  (N'mob5',N'DOCKER'),
  (N'mob5',N'GIT_VERSION_CONTROL'),
  (N'mob6',N'ANDROID_KOTLIN'),
  (N'mob6',N'FLUTTER'),
  (N'mob6',N'REACT_NATIVE'),
  (N'mob6',N'TYPESCRIPT'),
  (N'mob6',N'SQL_DATABASE'),
  (N'mob7',N'ANDROID_KOTLIN'),
  (N'mob7',N'FLUTTER'),
  (N'mob7',N'REACT_NATIVE'),
  (N'mob7',N'SQL_DATABASE'),
  (N'mob7',N'MENTORING'),
  (N'mob8',N'ANDROID_KOTLIN'),
  (N'mob8',N'FLUTTER'),
  (N'mob8',N'REACT_NATIVE'),
  (N'mob8',N'CICD_JENKINS');
INSERT INTO @ss VALUES
  (N'mob8',N'AZURE_CLOUD'),
  (N'mob9',N'ANDROID_KOTLIN'),
  (N'mob9',N'FLUTTER'),
  (N'mob9',N'REACT_NATIVE'),
  (N'mob9',N'TECHNICAL_WRITING'),
  (N'mob9',N'TYPESCRIPT'),
  (N'qa1',N'MANUAL_TESTING'),
  (N'qa1',N'AUTOMATION_SELENIUM'),
  (N'qa1',N'API_TESTING_POSTMAN'),
  (N'qa1',N'MENTORING'),
  (N'qa1',N'TECHNICAL_WRITING'),
  (N'qa2',N'MANUAL_TESTING'),
  (N'qa2',N'AUTOMATION_SELENIUM'),
  (N'qa2',N'API_TESTING_POSTMAN'),
  (N'qa2',N'AGILE_SCRUM'),
  (N'qa2',N'AWS_CLOUD'),
  (N'qa3',N'MANUAL_TESTING'),
  (N'qa3',N'AUTOMATION_SELENIUM'),
  (N'qa3',N'API_TESTING_POSTMAN'),
  (N'qa3',N'AWS_CLOUD'),
  (N'qa3',N'DOCKER'),
  (N'qa4',N'MANUAL_TESTING'),
  (N'qa4',N'AUTOMATION_SELENIUM'),
  (N'qa4',N'API_TESTING_POSTMAN'),
  (N'qa4',N'AZURE_CLOUD'),
  (N'qa4',N'CICD_JENKINS'),
  (N'qa5',N'MANUAL_TESTING'),
  (N'qa5',N'AUTOMATION_SELENIUM'),
  (N'qa5',N'API_TESTING_POSTMAN'),
  (N'qa5',N'GIT_VERSION_CONTROL'),
  (N'qa5',N'AGILE_SCRUM'),
  (N'qa6',N'MANUAL_TESTING'),
  (N'qa6',N'AUTOMATION_SELENIUM'),
  (N'qa6',N'API_TESTING_POSTMAN'),
  (N'qa6',N'DOCKER'),
  (N'qa6',N'GIT_VERSION_CONTROL'),
  (N'qa7',N'MANUAL_TESTING'),
  (N'qa7',N'AUTOMATION_SELENIUM'),
  (N'qa7',N'API_TESTING_POSTMAN'),
  (N'qa7',N'TYPESCRIPT');
INSERT INTO @ss VALUES
  (N'qa7',N'SQL_DATABASE'),
  (N'qa8',N'MANUAL_TESTING'),
  (N'qa8',N'AUTOMATION_SELENIUM'),
  (N'qa8',N'API_TESTING_POSTMAN'),
  (N'qa8',N'SQL_DATABASE'),
  (N'qa8',N'MENTORING'),
  (N'qa9',N'MANUAL_TESTING'),
  (N'qa9',N'AUTOMATION_SELENIUM'),
  (N'qa9',N'API_TESTING_POSTMAN'),
  (N'qa9',N'CICD_JENKINS'),
  (N'qa9',N'AZURE_CLOUD'),
  (N'qa10',N'MANUAL_TESTING'),
  (N'qa10',N'AUTOMATION_SELENIUM'),
  (N'qa10',N'API_TESTING_POSTMAN'),
  (N'qa10',N'TECHNICAL_WRITING'),
  (N'qa10',N'TYPESCRIPT'),
  (N'qa11',N'MANUAL_TESTING'),
  (N'qa11',N'AUTOMATION_SELENIUM'),
  (N'qa11',N'API_TESTING_POSTMAN'),
  (N'qa11',N'MENTORING'),
  (N'qa11',N'TECHNICAL_WRITING'),
  (N'devops1',N'DOCKER'),
  (N'devops1',N'KUBERNETES'),
  (N'devops1',N'CICD_JENKINS'),
  (N'devops1',N'AGILE_SCRUM'),
  (N'devops1',N'AWS_CLOUD'),
  (N'devops2',N'DOCKER'),
  (N'devops2',N'KUBERNETES'),
  (N'devops2',N'CICD_JENKINS'),
  (N'devops2',N'AWS_CLOUD'),
  (N'devops3',N'DOCKER'),
  (N'devops3',N'KUBERNETES'),
  (N'devops3',N'CICD_JENKINS'),
  (N'devops3',N'AZURE_CLOUD'),
  (N'devops4',N'DOCKER'),
  (N'devops4',N'KUBERNETES'),
  (N'devops4',N'CICD_JENKINS'),
  (N'devops4',N'GIT_VERSION_CONTROL'),
  (N'devops4',N'AGILE_SCRUM'),
  (N'devops5',N'DOCKER');
INSERT INTO @ss VALUES
  (N'devops5',N'KUBERNETES'),
  (N'devops5',N'CICD_JENKINS'),
  (N'devops5',N'GIT_VERSION_CONTROL'),
  (N'devops6',N'DOCKER'),
  (N'devops6',N'KUBERNETES'),
  (N'devops6',N'CICD_JENKINS'),
  (N'devops6',N'TYPESCRIPT'),
  (N'devops6',N'SQL_DATABASE'),
  (N'devops7',N'DOCKER'),
  (N'devops7',N'KUBERNETES'),
  (N'devops7',N'CICD_JENKINS'),
  (N'devops7',N'SQL_DATABASE'),
  (N'devops7',N'MENTORING'),
  (N'devops8',N'DOCKER'),
  (N'devops8',N'KUBERNETES'),
  (N'devops8',N'CICD_JENKINS'),
  (N'devops8',N'AZURE_CLOUD'),
  (N'data1',N'DATA_ENGINEERING'),
  (N'data1',N'SQL_DATABASE'),
  (N'data1',N'PYTHON_DJANGO'),
  (N'data1',N'TECHNICAL_WRITING'),
  (N'data1',N'TYPESCRIPT'),
  (N'data2',N'DATA_ENGINEERING'),
  (N'data2',N'SQL_DATABASE'),
  (N'data2',N'PYTHON_DJANGO'),
  (N'data2',N'MENTORING'),
  (N'data2',N'TECHNICAL_WRITING'),
  (N'data3',N'DATA_ENGINEERING'),
  (N'data3',N'SQL_DATABASE'),
  (N'data3',N'PYTHON_DJANGO'),
  (N'data3',N'AGILE_SCRUM'),
  (N'data3',N'AWS_CLOUD'),
  (N'data4',N'DATA_ENGINEERING'),
  (N'data4',N'SQL_DATABASE'),
  (N'data4',N'PYTHON_DJANGO'),
  (N'data4',N'AWS_CLOUD'),
  (N'data4',N'DOCKER'),
  (N'data5',N'DATA_ENGINEERING'),
  (N'data5',N'SQL_DATABASE'),
  (N'data5',N'PYTHON_DJANGO');
INSERT INTO @ss VALUES
  (N'data5',N'AZURE_CLOUD'),
  (N'data5',N'CICD_JENKINS'),
  (N'data6',N'DATA_ENGINEERING'),
  (N'data6',N'SQL_DATABASE'),
  (N'data6',N'PYTHON_DJANGO'),
  (N'data6',N'GIT_VERSION_CONTROL'),
  (N'data6',N'AGILE_SCRUM'),
  (N'data7',N'DATA_ENGINEERING'),
  (N'data7',N'SQL_DATABASE'),
  (N'data7',N'PYTHON_DJANGO'),
  (N'data7',N'DOCKER'),
  (N'data7',N'GIT_VERSION_CONTROL'),
  (N'ba1',N'BUSINESS_ANALYSIS'),
  (N'ba1',N'REQUIREMENT_ANALYSIS'),
  (N'ba1',N'UML_MODELING'),
  (N'ba1',N'TYPESCRIPT'),
  (N'ba1',N'SQL_DATABASE'),
  (N'ba2',N'BUSINESS_ANALYSIS'),
  (N'ba2',N'REQUIREMENT_ANALYSIS'),
  (N'ba2',N'UML_MODELING'),
  (N'ba2',N'SQL_DATABASE'),
  (N'ba2',N'MENTORING'),
  (N'ba3',N'BUSINESS_ANALYSIS'),
  (N'ba3',N'REQUIREMENT_ANALYSIS'),
  (N'ba3',N'UML_MODELING'),
  (N'ba3',N'CICD_JENKINS'),
  (N'ba3',N'AZURE_CLOUD'),
  (N'ba4',N'BUSINESS_ANALYSIS'),
  (N'ba4',N'REQUIREMENT_ANALYSIS'),
  (N'ba4',N'UML_MODELING'),
  (N'ba4',N'TECHNICAL_WRITING'),
  (N'ba4',N'TYPESCRIPT'),
  (N'ba5',N'BUSINESS_ANALYSIS'),
  (N'ba5',N'REQUIREMENT_ANALYSIS'),
  (N'ba5',N'UML_MODELING'),
  (N'ba5',N'MENTORING'),
  (N'ba5',N'TECHNICAL_WRITING'),
  (N'ba6',N'BUSINESS_ANALYSIS'),
  (N'ba6',N'REQUIREMENT_ANALYSIS'),
  (N'ba6',N'UML_MODELING');
INSERT INTO @ss VALUES
  (N'ba6',N'AGILE_SCRUM'),
  (N'ba6',N'AWS_CLOUD'),
  (N'ba7',N'BUSINESS_ANALYSIS'),
  (N'ba7',N'REQUIREMENT_ANALYSIS'),
  (N'ba7',N'UML_MODELING'),
  (N'ba7',N'AWS_CLOUD'),
  (N'ba7',N'DOCKER'),
  (N'ba8',N'BUSINESS_ANALYSIS'),
  (N'ba8',N'REQUIREMENT_ANALYSIS'),
  (N'ba8',N'UML_MODELING'),
  (N'ba8',N'AZURE_CLOUD'),
  (N'ba8',N'CICD_JENKINS'),
  (N'uiux1',N'UI_DESIGN'),
  (N'uiux1',N'UX_RESEARCH'),
  (N'uiux1',N'PROTOTYPING'),
  (N'uiux1',N'GIT_VERSION_CONTROL'),
  (N'uiux1',N'AGILE_SCRUM'),
  (N'uiux2',N'UI_DESIGN'),
  (N'uiux2',N'UX_RESEARCH'),
  (N'uiux2',N'PROTOTYPING'),
  (N'uiux2',N'DOCKER'),
  (N'uiux2',N'GIT_VERSION_CONTROL'),
  (N'uiux3',N'UI_DESIGN'),
  (N'uiux3',N'UX_RESEARCH'),
  (N'uiux3',N'PROTOTYPING'),
  (N'uiux3',N'TYPESCRIPT'),
  (N'uiux3',N'SQL_DATABASE'),
  (N'uiux4',N'UI_DESIGN'),
  (N'uiux4',N'UX_RESEARCH'),
  (N'uiux4',N'PROTOTYPING'),
  (N'uiux4',N'SQL_DATABASE'),
  (N'uiux4',N'MENTORING'),
  (N'uiux5',N'UI_DESIGN'),
  (N'uiux5',N'UX_RESEARCH'),
  (N'uiux5',N'PROTOTYPING'),
  (N'uiux5',N'CICD_JENKINS'),
  (N'uiux5',N'AZURE_CLOUD'),
  (N'uiux6',N'UI_DESIGN'),
  (N'uiux6',N'UX_RESEARCH'),
  (N'uiux6',N'PROTOTYPING');
INSERT INTO @ss VALUES
  (N'uiux6',N'TECHNICAL_WRITING'),
  (N'uiux6',N'TYPESCRIPT'),
  (N'pm1',N'MENTORING'),
  (N'pm1',N'TECHNICAL_WRITING'),
  (N'pm2',N'AGILE_SCRUM'),
  (N'pm2',N'AWS_CLOUD'),
  (N'pm3',N'AWS_CLOUD'),
  (N'pm3',N'DOCKER'),
  (N'pm4',N'AZURE_CLOUD'),
  (N'pm4',N'CICD_JENKINS'),
  (N'rm1',N'GIT_VERSION_CONTROL'),
  (N'rm1',N'AGILE_SCRUM'),
  (N'rm2',N'DOCKER'),
  (N'rm2',N'GIT_VERSION_CONTROL'),
  (N'rm3',N'TYPESCRIPT'),
  (N'rm3',N'SQL_DATABASE'),
  (N'hr1',N'SQL_DATABASE'),
  (N'hr1',N'MENTORING'),
  (N'hr2',N'CICD_JENKINS'),
  (N'hr2',N'AZURE_CLOUD'),
  (N'admin',N'TECHNICAL_WRITING'),
  (N'admin',N'TYPESCRIPT'),
  (N'director',N'MENTORING'),
  (N'director',N'TECHNICAL_WRITING');
INSERT INTO [dbo].[staff_member_skillset](staff_id,skill_id)
SELECT DISTINCT st.staff_id, sk.skill_id
FROM @ss x
JOIN [dbo].[account] a ON a.username = x.username
JOIN [dbo].[staff] st ON st.staff_id = a.staff_id
JOIN [dbo].[skill_set] sk ON sk.code = x.skill_code
WHERE NOT EXISTS(SELECT 1 FROM [dbo].[staff_member_skillset] m WHERE m.staff_id=st.staff_id AND m.skill_id=sk.skill_id);
GO

PRINT '=== Seed 100 nhan vien xong ===';
SELECT 'role' t, COUNT(*) n FROM [dbo].[role]
UNION ALL SELECT 'job_level',COUNT(*) FROM [dbo].[job_level]
UNION ALL SELECT 'job_position',COUNT(*) FROM [dbo].[job_position]
UNION ALL SELECT 'skill_set',COUNT(*) FROM [dbo].[skill_set]
UNION ALL SELECT 'project_type',COUNT(*) FROM [dbo].[project_type]
UNION ALL SELECT 'report_type',COUNT(*) FROM [dbo].[report_type]
UNION ALL SELECT 'department',COUNT(*) FROM [dbo].[department]
UNION ALL SELECT 'staff',COUNT(*) FROM [dbo].[staff]
UNION ALL SELECT 'account',COUNT(*) FROM [dbo].[account]
UNION ALL SELECT 'staff_member_skillset',COUNT(*) FROM [dbo].[staff_member_skillset];
GO