-- =============================================
-- V1: Create users table + 7 role accounts
-- =============================================

CREATE TABLE users (
    id          BIGINT IDENTITY(1,1) PRIMARY KEY,
    username    NVARCHAR(100)  NOT NULL UNIQUE,
    password    NVARCHAR(255)  NOT NULL,
    full_name   NVARCHAR(255)  NOT NULL,
    email       NVARCHAR(255)  NOT NULL UNIQUE,
    role        NVARCHAR(50)   NOT NULL,
    is_active   BIT            NOT NULL DEFAULT 1,
    created_at  DATETIME2      NOT NULL DEFAULT GETDATE(),
    updated_at  DATETIME2      NOT NULL DEFAULT GETDATE()
);

-- 7 tài khoản test (password đã hash bằng BCrypt, plain: "Password@123")
INSERT INTO users (username, password, full_name, email, role) VALUES
('admin',     '$2a$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2uheWG/igi.', 'Nguyen Van Admin',    'admin@prms.com',    'ADMIN'),
('director',  '$2a$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2uheWG/igi.', 'Tran Thi Director',   'director@prms.com',  'DIRECTOR'),
('hr',        '$2a$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2uheWG/igi.', 'Le Van HR',           'hr@prms.com',        'HR'),
('rm',        '$2a$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2uheWG/igi.', 'Pham Thi Resource',   'rm@prms.com',        'RESOURCE_MANAGER'),
('pm',        '$2a$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2uheWG/igi.', 'Hoang Van Project',   'pm@prms.com',        'PROJECT_MANAGER'),
('tl',        '$2a$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2uheWG/igi.', 'Vu Thi TeamLead',     'tl@prms.com',        'TEAM_LEAD'),
('staff',     '$2a$10$92IXUNpkjO0rOQ5byMi.Ye4oKoEa3Ro9llC/.og/at2uheWG/igi.', 'Dang Van Staff',      'staff@prms.com',     'STAFF');