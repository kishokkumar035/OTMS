-- Attendance Correction Requests
CREATE TABLE IF NOT EXISTS attendance_correction_requests (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(60) NOT NULL,
    account_id BIGINT NOT NULL REFERENCES employee_accounts(id) ON DELETE CASCADE,
    employee_code VARCHAR(40) NOT NULL,
    external_employee_id VARCHAR(120),
    attendance_date DATE NOT NULL,

    -- What the employee is reporting
    reason TEXT NOT NULL,
    requested_check_in VARCHAR(20),   -- HH:mm or null
    requested_check_out VARCHAR(20),  -- HH:mm or null

    -- Supporting document
    document_name VARCHAR(255),
    document_content_type VARCHAR(120),
    document_data BYTEA,

    -- Current attendance snapshot at time of request
    current_status VARCHAR(30),
    current_check_in TIMESTAMPTZ,
    current_check_out TIMESTAMPTZ,

    -- Workflow
    status VARCHAR(20) NOT NULL DEFAULT 'PENDING',  -- PENDING, APPROVED, REJECTED
    admin_remarks VARCHAR(1000),
    reviewed_by_admin_id VARCHAR(120),
    reviewed_at TIMESTAMPTZ,

    -- After approval: what was set
    approved_check_in TIMESTAMPTZ,
    approved_check_out TIMESTAMPTZ,
    approved_status VARCHAR(30),

    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

    -- One pending request per employee per date
    CONSTRAINT uq_correction_pending UNIQUE (tenant_id, employee_code, attendance_date)
);

CREATE INDEX IF NOT EXISTS idx_correction_tenant_status ON attendance_correction_requests(tenant_id, status, created_at DESC);
CREATE INDEX IF NOT EXISTS idx_correction_account ON attendance_correction_requests(account_id, attendance_date DESC);

-- Auto-absent job tracking (prevents duplicate runs)
CREATE TABLE IF NOT EXISTS absent_job_runs (
    id BIGSERIAL PRIMARY KEY,
    tenant_id VARCHAR(60) NOT NULL,
    run_date DATE NOT NULL,
    processed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    employees_processed INT NOT NULL DEFAULT 0,
    absent_marked INT NOT NULL DEFAULT 0,
    CONSTRAINT uq_absent_job_run UNIQUE (tenant_id, run_date)
);

-- Add source tracking to correction requests reference on attendance_records
ALTER TABLE attendance_records
    ADD COLUMN IF NOT EXISTS correction_request_id BIGINT;
