-- Multi-Tenant & Brute-Force Lockout Schema Extension

ALTER TABLE employee_accounts
    ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(60) NOT NULL DEFAULT 'TNT-DEFAULT',
    ADD COLUMN IF NOT EXISTS locked_until TIMESTAMPTZ;

ALTER TABLE employee_accounts DROP CONSTRAINT IF EXISTS employee_accounts_employee_code_key;
ALTER TABLE employee_accounts ADD CONSTRAINT uq_tenant_employee_code UNIQUE (tenant_id, employee_code);
CREATE INDEX IF NOT EXISTS idx_emp_accounts_tenant ON employee_accounts(tenant_id);

ALTER TABLE workplace_locations
    ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(60) NOT NULL DEFAULT 'TNT-DEFAULT';

ALTER TABLE workplace_locations DROP CONSTRAINT IF EXISTS workplace_locations_location_code_key;
ALTER TABLE workplace_locations ADD CONSTRAINT uq_tenant_location_code UNIQUE (tenant_id, location_code);
CREATE INDEX IF NOT EXISTS idx_locations_tenant ON workplace_locations(tenant_id);

ALTER TABLE employee_workplace_assignments
    ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(60) NOT NULL DEFAULT 'TNT-DEFAULT';

ALTER TABLE employee_workplace_assignments DROP CONSTRAINT IF EXISTS uq_active_subject_assignment;
ALTER TABLE employee_workplace_assignments ADD CONSTRAINT uq_tenant_subject_assignment UNIQUE (tenant_id, subject_type, subject_id);

ALTER TABLE attendance_records
    ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(60) NOT NULL DEFAULT 'TNT-DEFAULT';

ALTER TABLE attendance_records DROP CONSTRAINT IF EXISTS uq_attendance_subject_date;
ALTER TABLE attendance_records ADD CONSTRAINT uq_tenant_attendance_subject_date UNIQUE (tenant_id, subject_type, subject_id, attendance_date);
CREATE INDEX IF NOT EXISTS idx_attendance_tenant_date ON attendance_records(tenant_id, attendance_date);

ALTER TABLE leave_applications
    ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(60) NOT NULL DEFAULT 'TNT-DEFAULT';
CREATE INDEX IF NOT EXISTS idx_leave_tenant ON leave_applications(tenant_id, status);

ALTER TABLE admin_notifications
    ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(60) NOT NULL DEFAULT 'TNT-DEFAULT';
CREATE INDEX IF NOT EXISTS idx_admin_notif_tenant ON admin_notifications(tenant_id, is_read, created_at DESC);

ALTER TABLE attendance_audit_logs
    ADD COLUMN IF NOT EXISTS tenant_id VARCHAR(60) NOT NULL DEFAULT 'TNT-DEFAULT';
CREATE INDEX IF NOT EXISTS idx_audit_tenant ON attendance_audit_logs(tenant_id, created_at DESC);
