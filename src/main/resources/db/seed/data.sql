-- PRMS seed (deploy) — role + danh muc + 45 tai khoan (mat khau: 123456).
-- Chay SAU khi backend da khoi dong (ddl-auto tao bang). Chay lai nhieu lan khong loi.
USE PRMS_DB;
GO
SET NOCOUNT ON;
DECLARE @now DATETIME2(0) = SYSDATETIME();

/* ROLE */
DECLARE @roles TABLE(code NVARCHAR(50), name NVARCHAR(100));
INSERT INTO @roles VALUES (N'ADMIN',N'Admin'), (N'DIRECTOR',N'Director'), (N'HR',N'Human Resource'), (N'RESOURCE_MANAGER',N'Resource Manager'), (N'PROJECT_MANAGER',N'Project Manager'), (N'TEAM_LEAD',N'Team Lead'), (N'STAFF',N'Staff');
INSERT INTO [dbo].[role](code,name,description,is_active,created_at,updated_at)
SELECT r.code,r.name,r.name,1,@now,NULL FROM @roles r WHERE NOT EXISTS(SELECT 1 FROM [dbo].[role] x WHERE x.code=r.code);

/* JOB LEVEL */
DECLARE @lv TABLE(code NVARCHAR(50), name NVARCHAR(100), sort_order INT);
INSERT INTO @lv VALUES (N'INTERN',N'Thực tập sinh',1), (N'FRESHER',N'Fresher',2), (N'JUNIOR',N'Junior',3), (N'MIDDLE',N'Middle',4), (N'SENIOR',N'Senior',5), (N'LEAD',N'Lead',6), (N'PRINCIPAL',N'Principal / Expert',7);
INSERT INTO [dbo].[job_level](code,name,description,sort_order,is_active,created_at,updated_at)
SELECT l.code,l.name,N'Cấp bậc '+l.name,l.sort_order,1,@now,NULL FROM @lv l WHERE NOT EXISTS(SELECT 1 FROM [dbo].[job_level] x WHERE x.code=l.code);

/* JOB POSITION */
DECLARE @pos TABLE(code NVARCHAR(50), name NVARCHAR(150));
INSERT INTO @pos VALUES (N'BACKEND_DEV',N'Backend Developer'), (N'FRONTEND_DEV',N'Frontend Developer'), (N'FULLSTACK_DEV',N'Fullstack Developer'), (N'MOBILE_DEV',N'Mobile Developer'), (N'QA_ENGINEER',N'QA / Test Engineer'), (N'DEVOPS_ENGINEER',N'DevOps Engineer'), (N'DATA_ENGINEER',N'Data Engineer'), (N'BUSINESS_ANALYST',N'Business Analyst'), (N'UIUX_DESIGNER',N'UI/UX Designer'), (N'SCRUM_MASTER',N'Scrum Master'), (N'TEAM_LEAD',N'Team Lead'), (N'PROJECT_MANAGER',N'Project Manager'), (N'RESOURCE_MANAGER',N'Resource Manager'), (N'HR_SPECIALIST',N'HR Specialist'), (N'SYSTEM_ADMIN',N'System Administrator'), (N'DIRECTOR',N'Director');
INSERT INTO [dbo].[job_position](code,name,description,is_active,created_at,updated_at)
SELECT p.code,p.name,p.name,1,@now,NULL FROM @pos p WHERE NOT EXISTS(SELECT 1 FROM [dbo].[job_position] x WHERE x.code=p.code);

/* SKILL SET */
DECLARE @sk TABLE(code NVARCHAR(50), name NVARCHAR(150), category NVARCHAR(100));
INSERT INTO @sk VALUES (N'JAVA_SPRING',N'Java / Spring Boot',N'Backend'), (N'DOTNET_CORE',N'.NET Core',N'Backend'), (N'NODEJS',N'Node.js',N'Backend'), (N'PYTHON_DJANGO',N'Python / Django',N'Backend'), (N'GOLANG',N'Golang',N'Backend'), (N'CSHARP_ASPNET',N'C# / ASP.NET',N'Backend'), (N'MICROSERVICES',N'Microservices',N'Backend'), (N'REST_API',N'REST API Design',N'Backend'), (N'GRAPHQL',N'GraphQL',N'Backend'), (N'SQL_DATABASE',N'SQL Database',N'Backend'), (N'REACT',N'React',N'Frontend'), (N'ANGULAR',N'Angular',N'Frontend');
INSERT INTO @sk VALUES (N'VUEJS',N'Vue.js',N'Frontend'), (N'NEXTJS',N'Next.js',N'Frontend'), (N'TYPESCRIPT',N'TypeScript',N'Frontend'), (N'HTML_CSS',N'HTML / CSS',N'Frontend'), (N'TAILWIND',N'Tailwind CSS',N'Frontend'), (N'REDUX',N'Redux / State Mgmt',N'Frontend'), (N'ANDROID_KOTLIN',N'Android (Kotlin)',N'Mobile'), (N'IOS_SWIFT',N'iOS (Swift)',N'Mobile'), (N'FLUTTER',N'Flutter',N'Mobile'), (N'REACT_NATIVE',N'React Native',N'Mobile'), (N'API_TESTING_POSTMAN',N'API Testing (Postman)',N'QA'), (N'AUTOMATION_SELENIUM',N'Automation (Selenium)',N'QA');
INSERT INTO @sk VALUES (N'MANUAL_TESTING',N'Manual Testing',N'QA'), (N'CYPRESS',N'Cypress',N'QA'), (N'JMETER_PERF',N'Performance (JMeter)',N'QA'), (N'TESTNG',N'TestNG / JUnit',N'QA'), (N'AWS_CLOUD',N'AWS Cloud',N'DevOps'), (N'AZURE_CLOUD',N'Azure Cloud',N'DevOps'), (N'DOCKER',N'Docker',N'DevOps'), (N'KUBERNETES',N'Kubernetes',N'DevOps'), (N'CICD_JENKINS',N'CI/CD (Jenkins/GitHub Actions)',N'DevOps'), (N'TERRAFORM',N'Terraform',N'DevOps'), (N'LINUX_ADMIN',N'Linux Administration',N'DevOps'), (N'BUSINESS_ANALYSIS',N'Business Analysis',N'BA');
INSERT INTO @sk VALUES (N'REQUIREMENT_ANALYSIS',N'Requirement Analysis',N'BA'), (N'UML_MODELING',N'UML Modeling',N'BA'), (N'AGILE_SCRUM',N'Agile / Scrum',N'BA'), (N'DATA_ENGINEERING',N'Data Engineering / ETL',N'Data');
INSERT INTO [dbo].[skill_set](code,name,category,description,is_active,created_at,updated_at)
SELECT s.code,s.name,s.category,N'Kỹ năng '+s.name,1,@now,NULL FROM @sk s WHERE NOT EXISTS(SELECT 1 FROM [dbo].[skill_set] x WHERE x.code=s.code);

/* PROJECT TYPE */
DECLARE @pt TABLE(code NVARCHAR(50), name NVARCHAR(100), descr NVARCHAR(500));
INSERT INTO @pt VALUES (N'NEW_DEVELOPMENT',N'Phát triển mới',N'Dự án xây dựng sản phẩm/hệ thống mới hoàn toàn'), (N'ENHANCEMENT',N'Nâng cấp / Mở rộng',N'Dự án bổ sung tính năng cho hệ thống hiện có'), (N'MAINTENANCE',N'Bảo trì',N'Dự án bảo trì, sửa lỗi hệ thống hiện có'), (N'MIGRATION',N'Di trú hệ thống',N'Dự án chuyển đổi nền tảng, di trú dữ liệu'), (N'RESEARCH_POC',N'Nghiên cứu / POC',N'Dự án nghiên cứu, chứng minh khái niệm');
INSERT INTO [dbo].[project_type](code,name,description,is_active,created_at,updated_at)
SELECT p.code,p.name,p.descr,1,@now,NULL FROM @pt p WHERE NOT EXISTS(SELECT 1 FROM [dbo].[project_type] x WHERE x.code=p.code);

/* REPORT TYPE */
DECLARE @rt TABLE(code NVARCHAR(50), name NVARCHAR(150));
INSERT INTO @rt VALUES (N'PROGRESS',N'Báo cáo tiến độ'), (N'RESOURCE_REQUEST',N'Báo cáo yêu cầu nhân sự'), (N'ISSUE',N'Báo cáo vấn đề / rủi ro');
INSERT INTO [dbo].[report_type](code,name,description,is_active,created_at,updated_at)
SELECT r.code,r.name,r.name,1,@now,NULL FROM @rt r WHERE NOT EXISTS(SELECT 1 FROM [dbo].[report_type] x WHERE x.code=r.code);

/* STAFF + ACCOUNT (45 tai khoan, password bcrypt('123456')) */
DECLARE @pwd NVARCHAR(512)=N'$2a$10$Tm7.V3xSlbC3X8kgcSXBxeLgX6PDOqTEhVzME767ppyO9fJMp6dTC';
DECLARE @staff TABLE(emp NVARCHAR(50),fullname NVARCHAR(200),email NVARCHAR(254),username NVARCHAR(100),role_code NVARCHAR(50),pos_code NVARCHAR(50),lvl_code NVARCHAR(50),track NVARCHAR(30));
INSERT INTO @staff VALUES (N'NV0001',N'Nguyễn Thị Thu Trang',N'tl.be@prms.local',N'tl.be',N'TEAM_LEAD',N'BACKEND_DEV',N'LEAD',N'backend'), (N'NV0002',N'Trần Văn Bắc',N'tl.fe@prms.local',N'tl.fe',N'TEAM_LEAD',N'FRONTEND_DEV',N'LEAD',N'frontend'), (N'NV0003',N'Phạm Thị Cúc',N'tl.qa@prms.local',N'tl.qa',N'TEAM_LEAD',N'QA_ENGINEER',N'LEAD',N'qa'), (N'NV0004',N'Lê Văn Đông',N'tl.devops@prms.local',N'tl.devops',N'TEAM_LEAD',N'DEVOPS_ENGINEER',N'LEAD',N'devops'), (N'NV0005',N'Hoàng Thị Hạnh',N'tl.mobile@prms.local',N'tl.mobile',N'TEAM_LEAD',N'MOBILE_DEV',N'LEAD',N'mobile'), (N'NV0006',N'Ngô Văn Khang',N'tl.ba@prms.local',N'tl.ba',N'TEAM_LEAD',N'BUSINESS_ANALYST',N'LEAD',N'ba'), (N'NV0007',N'Nguyễn Văn An',N'be1@prms.local',N'be1',N'STAFF',N'BACKEND_DEV',N'MIDDLE',N'backend'), (N'NV0008',N'Trần Thị Bình',N'be2@prms.local',N'be2',N'STAFF',N'BACKEND_DEV',N'MIDDLE',N'backend'), (N'NV0009',N'Lê Hoàng Cường',N'be3@prms.local',N'be3',N'STAFF',N'BACKEND_DEV',N'MIDDLE',N'backend'), (N'NV0010',N'Phạm Thị Dung',N'be4@prms.local',N'be4',N'STAFF',N'BACKEND_DEV',N'MIDDLE',N'backend');
INSERT INTO @staff VALUES (N'NV0011',N'Hoàng Văn Em',N'be5@prms.local',N'be5',N'STAFF',N'BACKEND_DEV',N'MIDDLE',N'backend'), (N'NV0012',N'Vũ Thị Hoa',N'fe1@prms.local',N'fe1',N'STAFF',N'FRONTEND_DEV',N'MIDDLE',N'frontend'), (N'NV0013',N'Đặng Văn Giang',N'fe2@prms.local',N'fe2',N'STAFF',N'FRONTEND_DEV',N'MIDDLE',N'frontend'), (N'NV0014',N'Bùi Thị Huệ',N'fe3@prms.local',N'fe3',N'STAFF',N'FRONTEND_DEV',N'MIDDLE',N'frontend'), (N'NV0015',N'Ngô Văn Khải',N'fe4@prms.local',N'fe4',N'STAFF',N'FRONTEND_DEV',N'MIDDLE',N'frontend'), (N'NV0016',N'Đỗ Thị Lan',N'fe5@prms.local',N'fe5',N'STAFF',N'FRONTEND_DEV',N'MIDDLE',N'frontend'), (N'NV0017',N'Phan Văn Minh',N'qa1@prms.local',N'qa1',N'STAFF',N'QA_ENGINEER',N'JUNIOR',N'qa'), (N'NV0018',N'Trịnh Thị Nga',N'qa2@prms.local',N'qa2',N'STAFF',N'QA_ENGINEER',N'JUNIOR',N'qa'), (N'NV0019',N'Lý Văn Phúc',N'qa3@prms.local',N'qa3',N'STAFF',N'QA_ENGINEER',N'JUNIOR',N'qa'), (N'NV0020',N'Mai Thị Quyên',N'qa4@prms.local',N'qa4',N'STAFF',N'QA_ENGINEER',N'JUNIOR',N'qa');
INSERT INTO @staff VALUES (N'NV0021',N'Chu Văn Sơn',N'qa5@prms.local',N'qa5',N'STAFF',N'QA_ENGINEER',N'JUNIOR',N'qa'), (N'NV0022',N'Đinh Văn Tài',N'devops1@prms.local',N'devops1',N'STAFF',N'DEVOPS_ENGINEER',N'SENIOR',N'devops'), (N'NV0023',N'Hồ Thị Uyên',N'devops2@prms.local',N'devops2',N'STAFF',N'DEVOPS_ENGINEER',N'SENIOR',N'devops'), (N'NV0024',N'Vương Văn Việt',N'devops3@prms.local',N'devops3',N'STAFF',N'DEVOPS_ENGINEER',N'SENIOR',N'devops'), (N'NV0025',N'Tô Thị Xuân',N'devops4@prms.local',N'devops4',N'STAFF',N'DEVOPS_ENGINEER',N'SENIOR',N'devops'), (N'NV0026',N'Cao Văn Yên',N'devops5@prms.local',N'devops5',N'STAFF',N'DEVOPS_ENGINEER',N'SENIOR',N'devops'), (N'NV0027',N'Lương Thị Ánh',N'mob1@prms.local',N'mob1',N'STAFF',N'MOBILE_DEV',N'MIDDLE',N'mobile'), (N'NV0028',N'Dương Văn Bảo',N'mob2@prms.local',N'mob2',N'STAFF',N'MOBILE_DEV',N'MIDDLE',N'mobile'), (N'NV0029',N'Đặng Thị Cẩm',N'mob3@prms.local',N'mob3',N'STAFF',N'MOBILE_DEV',N'MIDDLE',N'mobile'), (N'NV0030',N'Nguyễn Văn Duy',N'mob4@prms.local',N'mob4',N'STAFF',N'MOBILE_DEV',N'MIDDLE',N'mobile');
INSERT INTO @staff VALUES (N'NV0031',N'Trần Thị Diễm',N'mob5@prms.local',N'mob5',N'STAFF',N'MOBILE_DEV',N'MIDDLE',N'mobile'), (N'NV0032',N'Lê Thị Giang',N'ba1@prms.local',N'ba1',N'STAFF',N'BUSINESS_ANALYST',N'MIDDLE',N'ba'), (N'NV0033',N'Phạm Văn Hùng',N'ba2@prms.local',N'ba2',N'STAFF',N'BUSINESS_ANALYST',N'MIDDLE',N'ba'), (N'NV0034',N'Hoàng Thị Yến',N'ba3@prms.local',N'ba3',N'STAFF',N'BUSINESS_ANALYST',N'MIDDLE',N'ba'), (N'NV0035',N'Vũ Văn Khoa',N'ba4@prms.local',N'ba4',N'STAFF',N'BUSINESS_ANALYST',N'MIDDLE',N'ba'), (N'NV0036',N'Đỗ Thị Linh',N'ba5@prms.local',N'ba5',N'STAFF',N'BUSINESS_ANALYST',N'MIDDLE',N'ba'), (N'NV0037',N'RM1',N'rm1@prms.local',N'rm1',N'RESOURCE_MANAGER',N'RESOURCE_MANAGER',N'SENIOR',N''), (N'NV0038',N'Đặng Văn Long',N'rm2@prms.local',N'rm2',N'RESOURCE_MANAGER',N'RESOURCE_MANAGER',N'SENIOR',N''), (N'NV0039',N'PM1',N'pm1@prms.local',N'pm1',N'PROJECT_MANAGER',N'PROJECT_MANAGER',N'SENIOR',N''), (N'NV0040',N'Trịnh Văn Nam',N'pm2@prms.local',N'pm2',N'PROJECT_MANAGER',N'PROJECT_MANAGER',N'SENIOR',N'');
INSERT INTO @staff VALUES (N'NV0041',N'Lý Thị Oanh',N'pm3@prms.local',N'pm3',N'PROJECT_MANAGER',N'PROJECT_MANAGER',N'SENIOR',N''), (N'NV0042',N'HR1',N'hr1@prms.local',N'hr1',N'HR',N'HR_SPECIALIST',N'MIDDLE',N''), (N'NV0043',N'Chu Thị Quỳnh',N'hr2@prms.local',N'hr2',N'HR',N'HR_SPECIALIST',N'MIDDLE',N''), (N'NV0044',N'Admin',N'admin@prms.local',N'admin',N'ADMIN',N'SYSTEM_ADMIN',N'SENIOR',N''), (N'NV0045',N'Director',N'director@prms.local',N'director',N'DIRECTOR',N'DIRECTOR',N'PRINCIPAL',N'');

INSERT INTO [dbo].[staff](employee_code,full_name,email,phone,department_id,job_position_id,job_level_id,contract_type,active_from,active_to,status,is_deleted,core_employee,created_at,updated_at,department)
SELECT s.emp,s.fullname,s.email,NULL,NULL,jp.job_position_id,jl.job_level_id,N'FULL_TIME',CAST(@now AS DATE),NULL,N'ACTIVE',0,0,@now,NULL,NULL
FROM @staff s LEFT JOIN [dbo].[job_position] jp ON jp.code=s.pos_code LEFT JOIN [dbo].[job_level] jl ON jl.code=s.lvl_code
WHERE NOT EXISTS(SELECT 1 FROM [dbo].[staff] x WHERE x.employee_code=s.emp);

INSERT INTO [dbo].[account](staff_id,role_id,username,email,password_hash,auth_method,status,failed_login_count,last_login_at,is_deleted,created_at,updated_at)
SELECT st.staff_id,r.role_id,s.username,s.email,@pwd,N'LOCAL',N'ACTIVE',0,NULL,0,@now,NULL
FROM @staff s JOIN [dbo].[staff] st ON st.employee_code=s.emp JOIN [dbo].[role] r ON r.code=s.role_code
WHERE NOT EXISTS(SELECT 1 FROM [dbo].[account] a WHERE a.username=s.username);

/* GAN KY NANG cho tung nhan su theo track (staff_member_skillset) */
DECLARE @ts TABLE(track NVARCHAR(30), skill_code NVARCHAR(50));
INSERT INTO @ts VALUES (N'backend',N'JAVA_SPRING'), (N'backend',N'REST_API'), (N'backend',N'SQL_DATABASE'), (N'frontend',N'REACT'), (N'frontend',N'ANGULAR'), (N'frontend',N'TYPESCRIPT'), (N'qa',N'AUTOMATION_SELENIUM'), (N'qa',N'API_TESTING_POSTMAN'), (N'qa',N'MANUAL_TESTING'), (N'devops',N'DOCKER'), (N'devops',N'KUBERNETES'), (N'devops',N'AWS_CLOUD'), (N'mobile',N'ANDROID_KOTLIN'), (N'mobile',N'FLUTTER'), (N'mobile',N'REACT_NATIVE'), (N'ba',N'BUSINESS_ANALYSIS'), (N'ba',N'REQUIREMENT_ANALYSIS'), (N'ba',N'AGILE_SCRUM');
INSERT INTO [dbo].[staff_member_skillset](staff_id,skill_id)
SELECT st.staff_id, sk.skill_id
FROM @staff s JOIN [dbo].[staff] st ON st.employee_code=s.emp
JOIN @ts t ON t.track=s.track JOIN [dbo].[skill_set] sk ON sk.code=t.skill_code
WHERE s.track<>N'' AND NOT EXISTS(SELECT 1 FROM [dbo].[staff_member_skillset] m WHERE m.staff_id=st.staff_id AND m.skill_id=sk.skill_id);
GO

PRINT '=== Seed xong ===';
SELECT 'role' t, COUNT(*) n FROM [dbo].[role] UNION ALL SELECT 'job_level',COUNT(*) FROM [dbo].[job_level] UNION ALL SELECT 'job_position',COUNT(*) FROM [dbo].[job_position] UNION ALL SELECT 'skill_set',COUNT(*) FROM [dbo].[skill_set] UNION ALL SELECT 'project_type',COUNT(*) FROM [dbo].[project_type] UNION ALL SELECT 'report_type',COUNT(*) FROM [dbo].[report_type] UNION ALL SELECT 'staff',COUNT(*) FROM [dbo].[staff] UNION ALL SELECT 'account',COUNT(*) FROM [dbo].[account];
GO