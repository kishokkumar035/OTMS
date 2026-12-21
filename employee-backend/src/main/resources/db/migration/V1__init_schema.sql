-- OTMS Employee Management Database Schema (otms_employee_db)

CREATE TABLE IF NOT EXISTS employee_accounts (
    id BIGSERIAL PRIMARY KEY,
    external_employee_id VARCHAR(120) NOT NULL UNIQUE,
    employee_code VARCHAR(40) NOT NULL UNIQUE,
    password_hash VARCHAR(255) NOT NULL,
    role VARCHAR(30) NOT NULL DEFAULT 'EMPLOYEE',
    account_status VARCHAR(20) NOT NULL DEFAULT 'ACTIVE',
    must_change_password BOOLEAN NOT NULL DEFAULT FALSE,
    failed_login_attempts INT NOT NULL DEFAULT 0,
    last_login_at TIMESTAMPTZ,
    created_by_admin VARCHAR(120),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_employee_accounts_code ON employee_accounts(employee_code);
CREATE INDEX idx_employee_accounts_ext_id ON employee_accounts(external_employee_id);

CREATE TABLE IF NOT EXISTS employee_profiles (
    id BIGSERIAL PRIMARY KEY,
    account_id BIGINT NOT NULL UNIQUE REFERENCES employee_accounts(id) ON DELETE CASCADE,
    personal_email VARCHAR(160),
    personal_phone VARCHAR(40),
    emergency_contact_name VARCHAR(120),
    emergency_contact_phone VARCHAR(40),
    address_line VARCHAR(500),
    bio VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS employee_preferences (
    id BIGSERIAL PRIMARY KEY,
    account_id BIGINT NOT NULL UNIQUE REFERENCES employee_accounts(id) ON DELETE CASCADE,
    theme VARCHAR(20) NOT NULL DEFAULT 'dark',
    email_notifications BOOLEAN NOT NULL DEFAULT TRUE,
    portal_notifications BOOLEAN NOT NULL DEFAULT TRUE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS workplace_locations (
    id BIGSERIAL PRIMARY KEY,
    location_code VARCHAR(40) NOT NULL UNIQUE,
    name VARCHAR(160) NOT NULL,
    address VARCHAR(500),
    latitude DOUBLE PRECISION NOT NULL,
    longitude DOUBLE PRECISION NOT NULL,
    radius_meters DOUBLE PRECISION NOT NULL DEFAULT 30.0,
    max_accuracy_meters DOUBLE PRECISION NOT NULL DEFAULT 100.0,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS employee_workplace_assignments (
    id BIGSERIAL PRIMARY KEY,
    subject_type VARCHAR(20) NOT NULL DEFAULT 'EMPLOYEE',
    subject_id VARCHAR(120) NOT NULL,
    external_employee_id VARCHAR(120),
    location_id BIGINT NOT NULL REFERENCES workplace_locations(id) ON DELETE RESTRICT,
    assigned_by_admin_id VARCHAR(120),
    active BOOLEAN NOT NULL DEFAULT TRUE,
    assigned_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_active_subject_assignment UNIQUE (subject_type, subject_id)
);

CREATE INDEX idx_workplace_assign_subject ON employee_workplace_assignments(subject_type, subject_id);
CREATE INDEX idx_workplace_assign_loc ON employee_workplace_assignments(location_id);

CREATE TABLE IF NOT EXISTS attendance_records (
    id BIGSERIAL PRIMARY KEY,
    subject_type VARCHAR(20) NOT NULL DEFAULT 'EMPLOYEE',
    subject_id VARCHAR(120) NOT NULL,
    external_employee_id VARCHAR(120),
    attendance_date DATE NOT NULL,
    check_in_time TIMESTAMPTZ,
    check_out_time TIMESTAMPTZ,
    total_working_minutes INT DEFAULT 0,
    status VARCHAR(30) NOT NULL,
    gps_verified BOOLEAN NOT NULL DEFAULT FALSE,
    verification_status VARCHAR(40) NOT NULL DEFAULT 'UNVERIFIED',
    check_in_lat DOUBLE PRECISION,
    check_in_lng DOUBLE PRECISION,
    check_in_accuracy_m DOUBLE PRECISION,
    check_in_distance_m DOUBLE PRECISION,
    check_out_lat DOUBLE PRECISION,
    check_out_lng DOUBLE PRECISION,
    check_out_accuracy_m DOUBLE PRECISION,
    check_out_distance_m DOUBLE PRECISION,
    location_id BIGINT REFERENCES workplace_locations(id) ON DELETE SET NULL,
    source VARCHAR(20) NOT NULL DEFAULT 'GPS',
    manual_reason VARCHAR(500),
    modified_by_admin_id VARCHAR(120),
    modified_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_attendance_subject_date UNIQUE (subject_type, subject_id, attendance_date)
);

CREATE INDEX idx_attendance_date ON attendance_records(attendance_date);
CREATE INDEX idx_attendance_subject_date ON attendance_records(subject_type, subject_id, attendance_date);

CREATE TABLE IF NOT EXISTS leave_applications (
    id BIGSERIAL PRIMARY KEY,
    account_id BIGINT NOT NULL REFERENCES employee_accounts(id) ON DELETE CASCADE,
    employee_code VARCHAR(40) NOT NULL,
    external_employee_id VARCHAR(120) NOT NULL,
    leave_type VARCHAR(40) NOT NULL,
    start_date DATE NOT NULL,
    end_date DATE NOT NULL,
    total_days INT NOT NULL,
    reason VARCHAR(1000) NOT NULL,
    document_name VARCHAR(255),
    document_content_type VARCHAR(120),
    document_data BYTEA,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    admin_remarks VARCHAR(1000),
    reviewed_by_admin_id VARCHAR(120),
    reviewed_at TIMESTAMPTZ,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_leave_account_status ON leave_applications(account_id, status);
CREATE INDEX idx_leave_dates ON leave_applications(start_date, end_date);

CREATE TABLE IF NOT EXISTS employee_notifications (
    id BIGSERIAL PRIMARY KEY,
    account_id BIGINT NOT NULL REFERENCES employee_accounts(id) ON DELETE CASCADE,
    title VARCHAR(200) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    category VARCHAR(40) NOT NULL DEFAULT 'SYSTEM',
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_emp_notif_account ON employee_notifications(account_id, is_read, created_at DESC);

CREATE TABLE IF NOT EXISTS admin_notifications (
    id BIGSERIAL PRIMARY KEY,
    title VARCHAR(200) NOT NULL,
    description VARCHAR(1000) NOT NULL,
    category VARCHAR(40) NOT NULL DEFAULT 'ATTENDANCE',
    employee_code VARCHAR(40),
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_admin_notif_read ON admin_notifications(is_read, created_at DESC);

CREATE TABLE IF NOT EXISTS attendance_audit_logs (
    id BIGSERIAL PRIMARY KEY,
    attendance_record_id BIGINT REFERENCES attendance_records(id) ON DELETE SET NULL,
    subject_type VARCHAR(20) NOT NULL DEFAULT 'EMPLOYEE',
    subject_id VARCHAR(120) NOT NULL,
    attendance_date DATE,
    action_type VARCHAR(50) NOT NULL,
    previous_status VARCHAR(30),
    new_status VARCHAR(30),
    previous_check_in TIMESTAMPTZ,
    new_check_in TIMESTAMPTZ,
    previous_check_out TIMESTAMPTZ,
    new_check_out TIMESTAMPTZ,
    reason VARCHAR(500),
    actor_id VARCHAR(120) NOT NULL,
    actor_role VARCHAR(30) NOT NULL,
    latitude DOUBLE PRECISION,
    longitude DOUBLE PRECISION,
    accuracy_m DOUBLE PRECISION,
    distance_m DOUBLE PRECISION,
    ip_address VARCHAR(80),
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_audit_subject_date ON attendance_audit_logs(subject_id, attendance_date);
CREATE INDEX idx_audit_created ON attendance_audit_logs(created_at DESC);

CREATE TABLE IF NOT EXISTS employee_sessions (
    id BIGSERIAL PRIMARY KEY,
    account_id BIGINT NOT NULL REFERENCES employee_accounts(id) ON DELETE CASCADE,
    refresh_token_hash VARCHAR(255) NOT NULL UNIQUE,
    user_agent VARCHAR(400),
    ip_address VARCHAR(80),
    expires_at TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_sessions_account ON employee_sessions(account_id, revoked);

CREATE TABLE IF NOT EXISTS password_reset_tokens (
    id BIGSERIAL PRIMARY KEY,
    account_id BIGINT NOT NULL REFERENCES employee_accounts(id) ON DELETE CASCADE,
    token_hash VARCHAR(255) NOT NULL UNIQUE,
    expires_at TIMESTAMPTZ NOT NULL,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

-- Seed default workplace location (matches OTMS Tech Park, Bengaluru default)
INSERT INTO workplace_locations (location_code, name, address, latitude, longitude, radius_meters, max_accuracy_meters, active)
VALUES ('HQ-BLR', 'OTMS Tech Park HQ', 'OTMS Tech Park, Innovation Avenue, Bengaluru', 12.9715987, 77.5945627, 30.0, 500.0, TRUE)
ON CONFLICT (location_code) DO NOTHING;
