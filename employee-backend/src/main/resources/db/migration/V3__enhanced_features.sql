-- Enhanced OTMS Features: Dynamic QR Attendance, Shift Scheduling, Automated Reminders, Email OTP, QR Web Login

ALTER TABLE attendance_records
    ADD COLUMN IF NOT EXISTS qr_token_id VARCHAR(120),
    ADD COLUMN IF NOT EXISTS shift_id BIGINT,
    ADD COLUMN IF NOT EXISTS shift_name VARCHAR(80),
    ADD COLUMN IF NOT EXISTS late_minutes INT DEFAULT 0,
    ADD COLUMN IF NOT EXISTS overtime_minutes INT DEFAULT 0;

CREATE TABLE IF NOT EXISTS attendance_qr_tokens (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(60) NOT NULL,
    token_id VARCHAR(120) NOT NULL UNIQUE,
    token_hash VARCHAR(255) NOT NULL UNIQUE,
    location_id BIGINT REFERENCES workplace_locations(id) ON DELETE SET NULL,
    created_by_admin VARCHAR(120),
    refresh_interval_seconds INT NOT NULL DEFAULT 60,
    expires_at TIMESTAMPTZ NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    used_count INT NOT NULL DEFAULT 0,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_qr_tokens_tenant ON attendance_qr_tokens(tenant_id, created_at DESC);

CREATE TABLE IF NOT EXISTS attendance_qr_redemptions (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(60) NOT NULL,
    token_id VARCHAR(120) NOT NULL,
    employee_code VARCHAR(40) NOT NULL,
    redeemed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_qr_token_employee UNIQUE (token_id, employee_code)
);

CREATE TABLE IF NOT EXISTS company_shift_configs (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(60) NOT NULL UNIQUE,
    timezone VARCHAR(80) NOT NULL DEFAULT 'Asia/Kolkata',
    working_days VARCHAR(100) NOT NULL DEFAULT 'MON,TUE,WED,THU,FRI,SAT',
    weekly_offs VARCHAR(100) NOT NULL DEFAULT 'SUN',
    holidays TEXT NOT NULL DEFAULT '',
    late_grace_minutes INT NOT NULL DEFAULT 15,
    overtime_grace_minutes INT NOT NULL DEFAULT 30,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS work_shifts (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(60) NOT NULL,
    name VARCHAR(80) NOT NULL,
    start_time TIME NOT NULL,
    end_time TIME NOT NULL,
    overnight BOOLEAN NOT NULL DEFAULT FALSE,
    grace_minutes INT NOT NULL DEFAULT 15,
    active BOOLEAN NOT NULL DEFAULT TRUE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_tenant_shift_name UNIQUE (tenant_id, name)
);
CREATE INDEX IF NOT EXISTS idx_work_shifts_tenant ON work_shifts(tenant_id);

CREATE TABLE IF NOT EXISTS employee_shift_assignments (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(60) NOT NULL,
    account_id BIGINT NOT NULL UNIQUE REFERENCES employee_accounts(id) ON DELETE CASCADE,
    employee_code VARCHAR(40) NOT NULL,
    shift_id BIGINT NOT NULL REFERENCES work_shifts(id) ON DELETE CASCADE,
    assigned_by_admin VARCHAR(120),
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_emp_shift_tenant ON employee_shift_assignments(tenant_id, shift_id);

CREATE TABLE IF NOT EXISTS company_notification_settings (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(60) NOT NULL UNIQUE,
    email_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    reminders_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    before_start_minutes INT NOT NULL DEFAULT 15,
    before_end_minutes INT NOT NULL DEFAULT 15,
    leave_emails_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    attendance_emails_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    registration_emails_enabled BOOLEAN NOT NULL DEFAULT TRUE,
    provider_preset VARCHAR(40) NOT NULL DEFAULT 'GMAIL',
    smtp_host VARCHAR(160),
    smtp_port INT DEFAULT 587,
    smtp_username VARCHAR(160),
    smtp_password_enc VARCHAR(500),
    from_email VARCHAR(160),
    from_name VARCHAR(160),
    use_tls BOOLEAN NOT NULL DEFAULT TRUE,
    use_ssl BOOLEAN NOT NULL DEFAULT FALSE,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS company_security_settings (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(60) NOT NULL UNIQUE,
    email_otp_required_for_reset BOOLEAN NOT NULL DEFAULT TRUE,
    email_otp_required_for_change BOOLEAN NOT NULL DEFAULT TRUE,
    otp_expiry_seconds INT NOT NULL DEFAULT 300,
    otp_resend_cooldown_seconds INT NOT NULL DEFAULT 60,
    otp_max_attempts INT NOT NULL DEFAULT 5,
    otp_rate_limit_per_hour INT NOT NULL DEFAULT 10,
    qr_login_expiry_seconds INT NOT NULL DEFAULT 120,
    qr_attendance_refresh_seconds INT NOT NULL DEFAULT 60,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE TABLE IF NOT EXISTS shift_reminder_logs (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(60) NOT NULL,
    account_id BIGINT NOT NULL,
    employee_code VARCHAR(40) NOT NULL,
    shift_id BIGINT NOT NULL,
    shift_date DATE NOT NULL,
    reminder_type VARCHAR(30) NOT NULL,
    scheduled_time VARCHAR(20) NOT NULL,
    channel VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL,
    recipient_email VARCHAR(160),
    error_message VARCHAR(500),
    sent_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_shift_reminder_dedup UNIQUE (tenant_id, account_id, shift_id, shift_date, reminder_type, scheduled_time, channel)
);
CREATE INDEX IF NOT EXISTS idx_reminder_logs_tenant ON shift_reminder_logs(tenant_id, sent_at DESC);

CREATE TABLE IF NOT EXISTS otp_verifications (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(60) NOT NULL,
    subject_type VARCHAR(20) NOT NULL,
    subject_id VARCHAR(120) NOT NULL,
    email VARCHAR(160) NOT NULL,
    purpose VARCHAR(40) NOT NULL,
    otp_hash VARCHAR(255) NOT NULL,
    verify_token_hash VARCHAR(255),
    attempts INT NOT NULL DEFAULT 0,
    max_attempts INT NOT NULL DEFAULT 5,
    verified BOOLEAN NOT NULL DEFAULT FALSE,
    used BOOLEAN NOT NULL DEFAULT FALSE,
    expires_at TIMESTAMPTZ NOT NULL,
    resend_available_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_otp_subject ON otp_verifications(tenant_id, subject_type, subject_id, purpose, created_at DESC);

CREATE TABLE IF NOT EXISTS qr_login_challenges (
    id BIGSERIAL PRIMARY KEY,
    challenge_id VARCHAR(100) NOT NULL UNIQUE,
    poll_secret_hash VARCHAR(255) NOT NULL,
    qr_token_hash VARCHAR(255) NOT NULL UNIQUE,
    portal_type VARCHAR(20) NOT NULL,
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
    approved_tenant_id VARCHAR(60),
    approved_subject_id VARCHAR(120),
    approved_role VARCHAR(40),
    issued_payload_json TEXT,
    requester_ip VARCHAR(80),
    requester_ua VARCHAR(400),
    expires_at TIMESTAMPTZ NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
CREATE INDEX IF NOT EXISTS idx_qr_login_challenge ON qr_login_challenges(challenge_id);

-- Seed default shifts for TNT-DEFAULT
INSERT INTO company_shift_configs (tenant_id, timezone, working_days, weekly_offs)
VALUES ('TNT-DEFAULT', 'Asia/Kolkata', 'MON,TUE,WED,THU,FRI,SAT', 'SUN')
ON CONFLICT (tenant_id) DO NOTHING;

INSERT INTO work_shifts (tenant_id, name, start_time, end_time, overnight, grace_minutes, active)
VALUES
    ('TNT-DEFAULT', 'Morning', '09:00:00', '18:00:00', FALSE, 15, TRUE),
    ('TNT-DEFAULT', 'Afternoon', '14:00:00', '23:00:00', FALSE, 15, TRUE),
    ('TNT-DEFAULT', 'Night', '22:00:00', '07:00:00', TRUE, 15, TRUE)
ON CONFLICT (tenant_id, name) DO NOTHING;
