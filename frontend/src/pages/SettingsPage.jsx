import { useCallback, useEffect, useState } from 'react';
import {
  Save, Trash2, KeyRound, Database, CheckCircle2, XCircle, RefreshCw, AlertCircle,
  UserX, Pencil, X, CalendarClock, Bell, ShieldCheck, Plus, Mail, Send, Users, Building2,
} from 'lucide-react';
import { apiFetch } from '../api/client';
import { useTheme } from '../context/ThemeContext';
import { useToast } from '../context/ToastContext';

const DAYS = ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT', 'SUN'];
const TIMEZONES = [
  'Asia/Kolkata', 'UTC', 'America/New_York', 'America/Chicago', 'America/Los_Angeles',
  'Europe/London', 'Europe/Berlin', 'Asia/Dubai', 'Asia/Singapore', 'Asia/Tokyo', 'Australia/Sydney',
];

export default function SettingsPage({ user, onSettingsSaved }) {
  const isPlatformOwner = user?.role === 'super_admin' || user?.role === 'platform_owner';
  const [activeTab, setActiveTab] = useState('company'); // company | shifts | notifications | security

  const defaultBefore = (() => {
    const d = new Date();
    d.setFullYear(d.getFullYear() - 10);
    return d.toISOString().slice(0, 10);
  })();

  const [form, setForm] = useState({
    companyName: 'OTMS', companyTagline: '', address: '', phone: '', email: '',
    workStartTime: '09:30', workEndTime: '18:30', developedBy: '', appVersion: 'v2.0.0',
    kioskPin: '', clearKioskPin: false, kioskPinConfigured: false, tenantId: user?.tenantId || '',
  });
  const [beforeDate, setBeforeDate] = useState(defaultBefore);
  const [logs, setLogs] = useState([]);
  const [saving, setSaving] = useState(false);
  const [editing, setEditing] = useState(false);
  const [savedForm, setSavedForm] = useState(null);

  // Shift Schedule state
  const [shifts, setShifts] = useState([]);
  const [assignments, setAssignments] = useState([]);
  const [employees, setEmployees] = useState([]);
  const [shiftConfig, setShiftConfig] = useState({
    timezone: 'Asia/Kolkata', workingDays: ['MON', 'TUE', 'WED', 'THU', 'FRI', 'SAT'],
    weeklyOffs: ['SUN'], holidays: [], lateGraceMinutes: 15, overtimeGraceMinutes: 30,
  });
  const [holidaysText, setHolidaysText] = useState('');
  const [shiftForm, setShiftForm] = useState({ id: null, name: '', startTime: '09:00', endTime: '18:00', graceMinutes: 15, active: true });
  const [assignForm, setAssignForm] = useState({ employeeCode: '', shiftId: '' });

  // Notification & Email Settings state
  const [notifForm, setNotifForm] = useState({
    emailEnabled: true, remindersEnabled: true, beforeStartMinutes: 15, beforeEndMinutes: 15,
    leaveEmailsEnabled: true, attendanceEmailsEnabled: true, registrationEmailsEnabled: true,
    providerPreset: 'GMAIL', smtpHost: 'smtp.gmail.com', smtpPort: 587, smtpUsername: '',
    smtpPassword: '', clearSmtpPassword: false, smtpPasswordConfigured: false,
    fromEmail: '', fromName: '', useTls: true, useSsl: false,
  });
  const [testEmailTo, setTestEmailTo] = useState('');
  const [deliveryLogs, setDeliveryLogs] = useState([]);

  // Security & OTP Settings state
  const [secForm, setSecForm] = useState({
    emailOtpRequiredForReset: true, emailOtpRequiredForChange: true,
    otpExpirySeconds: 300, otpResendCooldownSeconds: 60, otpMaxAttempts: 5,
    otpRateLimitPerHour: 10, qrLoginExpirySeconds: 120, qrAttendanceRefreshSeconds: 60,
  });

  // DB health state
  const [dbStatus, setDbStatus] = useState(null);
  const [dbChecking, setDbChecking] = useState(false);

  // Change password (with OTP) state
  const [pwForm, setPwForm] = useState({ currentPassword: '', newPassword: '', confirmPassword: '', otp: '', verificationToken: '' });
  const [pwOtpStep, setPwOtpStep] = useState('idle'); // idle | sent | verified
  const [pwMaskedEmail, setPwMaskedEmail] = useState('');
  const [pwCooldown, setPwCooldown] = useState(0);
  const [pwSaving, setPwSaving] = useState(false);

  const [actionModal, setActionModal] = useState(null);
  const [actionReason, setActionReason] = useState('');
  const [actionSubmitting, setActionSubmitting] = useState(false);

  const { dark } = useTheme();
  const { showToast } = useToast();

  useEffect(() => {
    if (pwCooldown <= 0) return;
    const t = setInterval(() => setPwCooldown((c) => Math.max(0, c - 1)), 1000);
    return () => clearInterval(t);
  }, [pwCooldown]);

  const loadAll = useCallback(async () => {
    try {
      const [s, h, shiftData, empData, notifData, secData, delLogs] = await Promise.all([
        apiFetch('/api/settings'),
        apiFetch('/api/cleanup/history?limit=50').catch(() => []),
        apiFetch('/api/admin/emp-mgmt/shifts', { skipAuthRedirect: true }).catch(() => null),
        apiFetch('/api/admin/emp-mgmt/employees', { skipAuthRedirect: true }).catch(() => []),
        apiFetch('/api/admin/emp-mgmt/settings/notifications', { skipAuthRedirect: true }).catch(() => null),
        apiFetch('/api/admin/emp-mgmt/settings/security', { skipAuthRedirect: true }).catch(() => null),
        apiFetch('/api/admin/emp-mgmt/notifications/delivery-logs', { skipAuthRedirect: true }).catch(() => []),
      ]);
      setForm({
        companyName: s.companyName || 'OTMS',
        companyTagline: s.companyTagline || '',
        address: s.address || '',
        phone: s.phone || '',
        email: s.email || '',
        workStartTime: (s.workStartTime || '09:30').slice(0, 5),
        workEndTime: (s.workEndTime || '18:30').slice(0, 5),
        developedBy: s.developedBy || '',
        appVersion: s.appVersion || 'v2.0.0',
        kioskPin: '',
        clearKioskPin: false,
        kioskPinConfigured: Boolean(s.kioskPinConfigured),
        tenantId: s.tenantId || user?.tenantId || '',
      });
      setLogs(Array.isArray(h) ? h : []);
      if (shiftData) {
        setShifts(shiftData.shifts || []);
        setAssignments(shiftData.assignments || []);
        if (shiftData.config) {
          setShiftConfig(shiftData.config);
          setHolidaysText((shiftData.config.holidays || []).join(', '));
        }
        if ((shiftData.shifts || []).length > 0 && !assignForm.shiftId) {
          setAssignForm((a) => ({ ...a, shiftId: String(shiftData.shifts[0].id) }));
        }
      }
      setEmployees(Array.isArray(empData) ? empData.filter((e) => e.hasPortalAccount) : []);
      if (notifData) {
        setNotifForm((prev) => ({
          ...prev,
          ...notifData,
          smtpPassword: '',
          clearSmtpPassword: false,
        }));
      }
      if (secData) setSecForm(secData);
      setDeliveryLogs(Array.isArray(delLogs) ? delLogs : []);
    } catch (err) {
      showToast(err.message, 'error');
    }
  }, [showToast, user?.tenantId]); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => { loadAll(); }, [loadAll]);

  const checkDbHealth = async () => {
    if (!isPlatformOwner) return;
    setDbChecking(true);
    setDbStatus(null);
    try {
      const data = await apiFetch('/api/platform/system-health', { skipAuthRedirect: true });
      setDbStatus(data?.dbStatus === 'connected' ? 'connected' : 'disconnected');
    } catch {
      setDbStatus('disconnected');
    } finally {
      setDbChecking(false);
    }
  };

  const requestAdminPwOtp = async () => {
    setPwSaving(true);
    try {
      const res = await apiFetch('/api/auth/change-password/request-otp', { method: 'POST', skipAuthRedirect: true });
      setPwMaskedEmail(res.maskedEmail || '');
      setPwCooldown(res.resendCooldownSeconds || 60);
      setPwOtpStep('sent');
      showToast(res.message || 'OTP sent to your registered admin email.');
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setPwSaving(false);
    }
  };

  const verifyAdminPwOtp = async () => {
    setPwSaving(true);
    try {
      const res = await apiFetch('/api/auth/change-password/verify-otp', {
        method: 'POST',
        body: JSON.stringify({ otp: pwForm.otp }),
        skipAuthRedirect: true,
      });
      setPwForm((f) => ({ ...f, verificationToken: res.verificationToken || '' }));
      setPwOtpStep('verified');
      showToast('OTP verified! You can now update your password.');
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setPwSaving(false);
    }
  };

  const handleChangePassword = async (e) => {
    e.preventDefault();
    if (pwForm.newPassword !== pwForm.confirmPassword) {
      showToast('New passwords do not match.', 'error');
      return;
    }
    if (pwForm.newPassword.length < 8) {
      showToast('New password must be at least 8 characters with uppercase, lowercase, digit, and special character.', 'error');
      return;
    }
    setPwSaving(true);
    try {
      await apiFetch('/api/auth/change-password', {
        method: 'POST',
        body: JSON.stringify({
          currentPassword: pwForm.currentPassword,
          newPassword: pwForm.newPassword,
          otp: pwForm.otp || null,
          verificationToken: pwForm.verificationToken || null,
        }),
        skipAuthRedirect: true,
      });
      showToast('Password changed successfully.');
      setPwForm({ currentPassword: '', newPassword: '', confirmPassword: '', otp: '', verificationToken: '' });
      setPwOtpStep('idle');
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setPwSaving(false);
    }
  };

  const handleSaveSettings = async (e) => {
    e.preventDefault();
    setSaving(true);
    try {
      const updated = await apiFetch('/api/settings', { method: 'PUT', body: JSON.stringify(form) });
      showToast('Company settings updated successfully');
      setForm((f) => ({ ...f, kioskPin: '', clearKioskPin: false, kioskPinConfigured: Boolean(updated?.kioskPinConfigured) }));
      setEditing(false);
      setSavedForm(null);
      if (onSettingsSaved) onSettingsSaved(updated);
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setSaving(false);
    }
  };

  const handleSaveShiftConfig = async (e) => {
    e.preventDefault();
    try {
      const holidays = holidaysText.split(',').map((s) => s.trim()).filter(Boolean);
      const updated = await apiFetch('/api/admin/emp-mgmt/shift-config', {
        method: 'PUT',
        body: JSON.stringify({ ...shiftConfig, holidays }),
      });
      setShiftConfig(updated);
      showToast('Timezone, working days & weekly offs saved.');
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const toggleDay = (field, day) => {
    setShiftConfig((cfg) => {
      const list = cfg[field] || [];
      const exists = list.includes(day);
      const next = exists ? list.filter((d) => d !== day) : [...list, day];
      const otherField = field === 'workingDays' ? 'weeklyOffs' : 'workingDays';
      const otherNext = (cfg[otherField] || []).filter((d) => d !== day);
      return { ...cfg, [field]: next, [otherField]: exists ? cfg[otherField] : otherNext };
    });
  };

  const handleSaveShift = async (e) => {
    e.preventDefault();
    try {
      if (shiftForm.id) {
        await apiFetch(`/api/admin/emp-mgmt/shifts/${shiftForm.id}`, {
          method: 'PUT',
          body: JSON.stringify(shiftForm),
        });
        showToast('Shift updated.');
      } else {
        await apiFetch('/api/admin/emp-mgmt/shifts', {
          method: 'POST',
          body: JSON.stringify(shiftForm),
        });
        showToast('Shift created.');
      }
      setShiftForm({ id: null, name: '', startTime: '09:00', endTime: '18:00', graceMinutes: 15, active: true });
      await loadAll();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const handleDeleteShift = async (id) => {
    if (!window.confirm('Delete this shift and clear its assignments?')) return;
    try {
      await apiFetch(`/api/admin/emp-mgmt/shifts/${id}`, { method: 'DELETE' });
      showToast('Shift deleted.');
      await loadAll();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const handleAssignShift = async (e) => {
    e.preventDefault();
    if (!assignForm.employeeCode || !assignForm.shiftId) return;
    try {
      const res = await apiFetch('/api/admin/emp-mgmt/shifts/assign', {
        method: 'POST',
        body: JSON.stringify({ employeeCode: assignForm.employeeCode, shiftId: Number(assignForm.shiftId) }),
      });
      showToast(res.message || 'Shift assigned.');
      await loadAll();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const handleSaveNotifSettings = async (e) => {
    e.preventDefault();
    try {
      const [res] = await Promise.all([
        apiFetch('/api/admin/emp-mgmt/settings/notifications', { method: 'PUT', body: JSON.stringify(notifForm) }),
        apiFetch('/api/settings/email-security', { method: 'PUT', body: JSON.stringify(notifForm) }).catch(() => null),
      ]);
      setNotifForm((prev) => ({ ...prev, ...res, smtpPassword: '', clearSmtpPassword: false }));
      showToast('Notification & email settings saved.');
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const handleSendTestEmail = async () => {
    if (!testEmailTo.trim()) { showToast('Enter recipient email.', 'error'); return; }
    try {
      const res = await apiFetch('/api/admin/emp-mgmt/settings/notifications/test-email', {
        method: 'POST',
        body: JSON.stringify({ toEmail: testEmailTo.trim() }),
      });
      showToast(res.message, res.sent ? 'success' : 'error');
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const handleSaveSecuritySettings = async (e) => {
    e.preventDefault();
    try {
      const [res] = await Promise.all([
        apiFetch('/api/admin/emp-mgmt/settings/security', { method: 'PUT', body: JSON.stringify(secForm) }),
        apiFetch('/api/settings/email-security', { method: 'PUT', body: JSON.stringify(secForm) }).catch(() => null),
      ]);
      setSecForm(res);
      showToast('Security & OTP policies saved.');
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const handleCleanup = async (e) => {
    e.preventDefault();
    if (!window.confirm(`Permanently delete attendance records BEFORE ${beforeDate}? This cannot be undone.`)) return;
    try {
      const res = await apiFetch('/api/cleanup', { method: 'POST', body: JSON.stringify({ beforeDate }) });
      showToast(`Cleanup complete: deleted ${res.deletedRows} record(s) before ${beforeDate}`);
      await loadAll();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const submitActionRequest = async () => {
    if (!actionReason.trim()) { showToast('Please provide a reason.', 'error'); return; }
    setActionSubmitting(true);
    try {
      await apiFetch('/api/platform/deletion-requests', {
        method: 'POST',
        body: JSON.stringify({ type: actionModal, reason: actionReason.trim() }),
      });
      showToast('Request submitted. The Platform Owner will review it shortly.');
      setActionModal(null);
      setActionReason('');
    } catch (err) {
      showToast(err.message || 'Failed to submit request.', 'error');
    } finally {
      setActionSubmitting(false);
    }
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  const inputCls = `mt-1 w-full px-3 py-2 rounded-xl border text-sm outline-none focus:ring-2 focus:ring-cyan-500/30 ${
    dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'
  }`;

  const tabs = [
    { id: 'company', label: 'Company & Cleanup', icon: Building2 },
    { id: 'shifts', label: 'Shift Management', icon: CalendarClock },
    { id: 'notifications', label: 'Notification & Email', icon: Bell },
    { id: 'security', label: 'Security & Password', icon: ShieldCheck },
  ];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <h1 className="text-2xl font-bold">Settings</h1>
        <div className="flex flex-wrap gap-2">
          {tabs.map((t) => {
            const Icon = t.icon;
            return (
              <button
                key={t.id}
                onClick={() => setActiveTab(t.id)}
                className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border text-xs font-semibold cursor-pointer transition ${
                  activeTab === t.id
                    ? 'border-cyan-500 bg-cyan-500/15 text-cyan-300'
                    : dark ? 'border-slate-700 text-slate-300 hover:bg-white/5' : 'border-slate-300 text-slate-700 hover:bg-slate-100'
                }`}
              >
                <Icon className="w-3.5 h-3.5" /> {t.label}
              </button>
            );
          })}
        </div>
      </div>

      {/* TAB 1: COMPANY & CLEANUP */}
      {activeTab === 'company' && (
        <>
          <div className={`rounded-2xl border p-6 ${cardBase}`}>
            <div className="flex items-center justify-between mb-4">
              <h3 className="text-base font-semibold">Company &amp; Shift Defaults</h3>
              {!editing && (
                <button
                  onClick={() => { setSavedForm({ ...form }); setEditing(true); }}
                  className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold cursor-pointer"
                >
                  <Pencil className="w-3.5 h-3.5" /> Edit
                </button>
              )}
            </div>

            {!editing ? (
              <div className="grid grid-cols-1 md:grid-cols-2 gap-x-8 gap-y-3 text-sm">
                {[
                  { label: 'Company Name', value: form.companyName },
                  { label: 'Tagline', value: form.companyTagline },
                  { label: 'Phone', value: form.phone },
                  { label: 'Email', value: form.email },
                  { label: 'Work Start', value: form.workStartTime },
                  { label: 'Work End', value: form.workEndTime },
                  { label: 'Developed By', value: form.developedBy },
                  { label: 'App Version', value: form.appVersion },
                ].map(({ label, value }) => (
                  <div key={label}>
                    <p className="text-[11px] opacity-50 uppercase tracking-wide mb-0.5">{label}</p>
                    <p className="font-medium">{value || <span className="opacity-40">—</span>}</p>
                  </div>
                ))}
                <div className="md:col-span-2">
                  <p className="text-[11px] opacity-50 uppercase tracking-wide mb-0.5">Address</p>
                  <p className="font-medium whitespace-pre-line">{form.address || <span className="opacity-40">—</span>}</p>
                </div>
                <div>
                  <p className="text-[11px] opacity-50 uppercase tracking-wide mb-0.5">Tenant ID</p>
                  <p className="font-mono font-medium text-cyan-400">{form.tenantId || user?.tenantId || '—'}</p>
                </div>
                <div>
                  <p className="text-[11px] opacity-50 uppercase tracking-wide mb-0.5">Kiosk PIN</p>
                  <p className="font-medium">{form.kioskPinConfigured ? '●●●● (configured)' : <span className="opacity-40">Not set</span>}</p>
                </div>
              </div>
            ) : (
              <form onSubmit={handleSaveSettings} className="grid grid-cols-1 md:grid-cols-2 gap-4">
                <div>
                  <label className="text-xs font-medium opacity-80">Company Name</label>
                  <input required value={form.companyName} onChange={(e) => setForm({ ...form, companyName: e.target.value })} className={inputCls} />
                </div>
                <div>
                  <label className="text-xs font-medium opacity-80">Tagline</label>
                  <input value={form.companyTagline} onChange={(e) => setForm({ ...form, companyTagline: e.target.value })} className={inputCls} />
                </div>
                <div className="md:col-span-2">
                  <label className="text-xs font-medium opacity-80">Address</label>
                  <textarea rows={2} value={form.address} onChange={(e) => setForm({ ...form, address: e.target.value })} className={inputCls} />
                </div>
                <div>
                  <label className="text-xs font-medium opacity-80">Phone</label>
                  <input value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} className={inputCls} />
                </div>
                <div>
                  <label className="text-xs font-medium opacity-80">Email</label>
                  <input type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} className={inputCls} />
                </div>
                <div>
                  <label className="text-xs font-medium opacity-80">Work Start Time</label>
                  <input type="time" value={form.workStartTime} onChange={(e) => setForm({ ...form, workStartTime: e.target.value })} className={inputCls} />
                </div>
                <div>
                  <label className="text-xs font-medium opacity-80">Work End Time</label>
                  <input type="time" value={form.workEndTime} onChange={(e) => setForm({ ...form, workEndTime: e.target.value })} className={inputCls} />
                </div>
                <div>
                  <label className="text-xs font-medium opacity-80">Kiosk PIN</label>
                  <input
                    type="password"
                    value={form.kioskPin}
                    onChange={(e) => setForm({ ...form, kioskPin: e.target.value, clearKioskPin: false })}
                    placeholder={form.kioskPinConfigured ? '•••• (leave blank to keep)' : 'Set 4-12 char PIN'}
                    maxLength={12}
                    className={inputCls}
                  />
                  {form.kioskPinConfigured && (
                    <label className="mt-1.5 inline-flex items-center gap-1.5 text-[11px] opacity-80 cursor-pointer">
                      <input type="checkbox" checked={form.clearKioskPin} onChange={(e) => setForm({ ...form, clearKioskPin: e.target.checked, kioskPin: '' })} />
                      Remove Kiosk PIN protection
                    </label>
                  )}
                </div>
                <div>
                  <label className="text-xs font-medium opacity-80">App Version</label>
                  <input value={form.appVersion} onChange={(e) => setForm({ ...form, appVersion: e.target.value })} className={inputCls} />
                </div>
                <div className="md:col-span-2 pt-2 flex gap-3">
                  <button type="button" onClick={() => { setForm(savedForm); setEditing(false); setSavedForm(null); }} className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-slate-700 hover:bg-slate-600 text-white text-xs font-semibold cursor-pointer">
                    <X className="w-4 h-4" /> Cancel
                  </button>
                  <button type="submit" disabled={saving} className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-blue-600 hover:bg-blue-500 text-white text-xs font-semibold cursor-pointer disabled:opacity-60">
                    <Save className="w-4 h-4" /> {saving ? 'Saving...' : 'Save Settings'}
                  </button>
                </div>
              </form>
            )}
          </div>

          <div className={`rounded-2xl border p-6 ${cardBase}`}>
            <h3 className="text-base font-semibold mb-1">Attendance Data Cleanup</h3>
            <p className="text-xs opacity-70 mb-4">Permanently delete attendance records <strong>before</strong> the selected date.</p>
            <form onSubmit={handleCleanup} className="flex flex-wrap gap-3 items-end">
              <div className="flex-1 min-w-[200px]">
                <label className="text-xs font-medium opacity-80">Delete records before date</label>
                <input type="date" value={beforeDate} onChange={(e) => setBeforeDate(e.target.value)} className={inputCls} />
              </div>
              <button type="submit" className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-rose-600 hover:bg-rose-500 text-white text-xs font-semibold cursor-pointer">
                <Trash2 className="w-4 h-4" /> Delete Older Records
              </button>
            </form>
            <div className="mt-6 overflow-x-auto">
              <table className="w-full text-xs">
                <thead>
                  <tr className={dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-700'}>
                    <th className="text-left px-3 py-2.5">Date / Time</th>
                    <th className="text-left px-3 py-2.5">Admin</th>
                    <th className="text-left px-3 py-2.5">Mode</th>
                    <th className="text-left px-3 py-2.5">Deleted Before</th>
                    <th className="text-right px-3 py-2.5">Rows Deleted</th>
                  </tr>
                </thead>
                <tbody>
                  {logs.length === 0 ? (
                    <tr><td colSpan={5} className="py-6 text-center opacity-50">No cleanup actions recorded yet.</td></tr>
                  ) : (
                    logs.map((l) => (
                      <tr key={l.id} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                        <td className="px-3 py-2 font-mono">{new Date(l.createdAt).toLocaleString()}</td>
                        <td className="px-3 py-2">{l.adminFullName || l.adminUsername}</td>
                        <td className="px-3 py-2"><span className="px-2 py-0.5 rounded-full bg-cyan-500/15 text-cyan-400">{l.deleteMode}</span></td>
                        <td className="px-3 py-2 font-mono">{l.deletedToDate}</td>
                        <td className="px-3 py-2 text-right font-semibold">{l.deletedRows}</td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>

          {isPlatformOwner && (
            <div className={`rounded-2xl border p-6 ${cardBase}`}>
              <div className="flex items-center gap-2 mb-4">
                <Database className="w-5 h-5 text-cyan-500" />
                <h3 className="text-base font-semibold">Platform Infrastructure Health (Owner Only)</h3>
              </div>
              <div className="flex items-center gap-4 flex-wrap">
                <button onClick={checkDbHealth} disabled={dbChecking} className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold cursor-pointer disabled:opacity-60">
                  <RefreshCw className={`w-4 h-4 ${dbChecking ? 'animate-spin' : ''}`} />
                  {dbChecking ? 'Checking...' : 'Check System Connection'}
                </button>
                {dbStatus === 'connected' && <span className="inline-flex items-center gap-1.5 text-sm font-semibold text-emerald-500"><CheckCircle2 className="w-5 h-5" /> System Datastore Connected</span>}
                {dbStatus === 'disconnected' && <span className="inline-flex items-center gap-1.5 text-sm font-semibold text-rose-500"><XCircle className="w-5 h-5" /> System Datastore Unreachable</span>}
              </div>
            </div>
          )}

          {!isPlatformOwner && (
            <div className={`rounded-2xl border p-6 ${cardBase}`}>
              <h2 className="text-base font-semibold mb-1 text-rose-400 flex items-center gap-2"><AlertCircle className="w-5 h-5" /> Account Actions</h2>
              <p className="text-xs opacity-60 mb-4">Submit a request to the Platform Owner for workspace deactivation or deletion.</p>
              <div className="flex flex-wrap gap-3">
                <button onClick={() => setActionModal('ACCOUNT_DEACTIVATE')} className="flex items-center gap-2 px-4 py-2.5 rounded-xl border border-amber-500/40 bg-amber-500/10 text-amber-300 text-sm font-semibold cursor-pointer">
                  <UserX className="w-4 h-4" /> Request Account Deactivation
                </button>
                <button onClick={() => setActionModal('ACCOUNT_DELETE')} className="flex items-center gap-2 px-4 py-2.5 rounded-xl border border-rose-500/40 bg-rose-500/10 text-rose-300 text-sm font-semibold cursor-pointer">
                  <Trash2 className="w-4 h-4" /> Request Workspace Deletion
                </button>
              </div>
              {actionModal && (
                <div className="mt-4 p-4 rounded-xl border border-rose-500/30 bg-rose-500/10 space-y-3">
                  <textarea value={actionReason} onChange={(e) => setActionReason(e.target.value)} placeholder="Reason..." rows={3} className={inputCls} />
                  <div className="flex gap-2">
                    <button onClick={() => { setActionModal(null); setActionReason(''); }} className="px-4 py-2 rounded-xl bg-slate-700 text-sm cursor-pointer">Cancel</button>
                    <button disabled={actionSubmitting} onClick={submitActionRequest} className="px-4 py-2 rounded-xl bg-rose-600 text-white text-sm font-semibold cursor-pointer">Send Request</button>
                  </div>
                </div>
              )}
            </div>
          )}
        </>
      )}

      {/* TAB 2: SHIFT MANAGEMENT */}
      {activeTab === 'shifts' && (
        <div className="space-y-6">
          {/* Timezone, Working Days, Weekly Offs, Holidays, Late/OT Rules */}
          <form onSubmit={handleSaveShiftConfig} className={`rounded-2xl border p-6 space-y-4 ${cardBase}`}>
            <h3 className="text-base font-semibold flex items-center gap-2">
              <CalendarClock className="w-5 h-5 text-cyan-400" /> Company Timezone, Working Days &amp; Rules
            </h3>
            <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
              <div>
                <label className="text-xs opacity-75">Company Timezone</label>
                <select value={shiftConfig.timezone} onChange={(e) => setShiftConfig({ ...shiftConfig, timezone: e.target.value })} className={inputCls}>
                  {TIMEZONES.map((tz) => <option key={tz} value={tz}>{tz}</option>)}
                </select>
              </div>
              <div>
                <label className="text-xs opacity-75">Late Arrival Grace (minutes)</label>
                <input type="number" min={0} max={180} value={shiftConfig.lateGraceMinutes} onChange={(e) => setShiftConfig({ ...shiftConfig, lateGraceMinutes: Number(e.target.value) })} className={inputCls} />
              </div>
              <div>
                <label className="text-xs opacity-75">Overtime Threshold Grace (minutes)</label>
                <input type="number" min={0} max={240} value={shiftConfig.overtimeGraceMinutes} onChange={(e) => setShiftConfig({ ...shiftConfig, overtimeGraceMinutes: Number(e.target.value) })} className={inputCls} />
              </div>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-2 gap-4">
              <div>
                <label className="text-xs opacity-75 block mb-2">Working Days</label>
                <div className="flex flex-wrap gap-2">
                  {DAYS.map((d) => {
                    const active = (shiftConfig.workingDays || []).includes(d);
                    return (
                      <button
                        key={d}
                        type="button"
                        onClick={() => toggleDay('workingDays', d)}
                        className={`px-3 py-1.5 rounded-lg text-xs font-semibold border cursor-pointer ${
                          active ? 'bg-emerald-500/20 border-emerald-500/40 text-emerald-300' : 'border-slate-600 opacity-60'
                        }`}
                      >
                        {d}
                      </button>
                    );
                  })}
                </div>
              </div>
              <div>
                <label className="text-xs opacity-75 block mb-2">Weekly Offs</label>
                <div className="flex flex-wrap gap-2">
                  {DAYS.map((d) => {
                    const active = (shiftConfig.weeklyOffs || []).includes(d);
                    return (
                      <button
                        key={d}
                        type="button"
                        onClick={() => toggleDay('weeklyOffs', d)}
                        className={`px-3 py-1.5 rounded-lg text-xs font-semibold border cursor-pointer ${
                          active ? 'bg-amber-500/20 border-amber-500/40 text-amber-300' : 'border-slate-600 opacity-60'
                        }`}
                      >
                        {d}
                      </button>
                    );
                  })}
                </div>
              </div>
            </div>

            <div>
              <label className="text-xs opacity-75">Company Holidays (comma-separated YYYY-MM-DD)</label>
              <input value={holidaysText} onChange={(e) => setHolidaysText(e.target.value)} placeholder="2026-01-26, 2026-08-15, 2026-10-02" className={inputCls} />
            </div>
            <button type="submit" className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold cursor-pointer">
              <Save className="w-4 h-4" /> Save Schedule Configuration
            </button>
          </form>

          {/* Create / Edit Shifts & List */}
          <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
            <form onSubmit={handleSaveShift} className={`rounded-2xl border p-6 space-y-3 ${cardBase}`}>
              <h3 className="text-base font-semibold flex items-center gap-2">
                <Plus className="w-4 h-4 text-emerald-400" /> {shiftForm.id ? 'Edit Shift' : 'Create Shift'}
              </h3>
              <div>
                <label className="text-xs opacity-75">Shift Name *</label>
                <input required value={shiftForm.name} onChange={(e) => setShiftForm({ ...shiftForm, name: e.target.value })} placeholder="Morning / Afternoon / Night" className={inputCls} />
              </div>
              <div className="grid grid-cols-3 gap-3">
                <div>
                  <label className="text-xs opacity-75">Start Time *</label>
                  <input required type="time" value={shiftForm.startTime} onChange={(e) => setShiftForm({ ...shiftForm, startTime: e.target.value })} className={inputCls} />
                </div>
                <div>
                  <label className="text-xs opacity-75">End Time *</label>
                  <input required type="time" value={shiftForm.endTime} onChange={(e) => setShiftForm({ ...shiftForm, endTime: e.target.value })} className={inputCls} />
                </div>
                <div>
                  <label className="text-xs opacity-75">Grace (mins)</label>
                  <input type="number" min={0} max={120} value={shiftForm.graceMinutes} onChange={(e) => setShiftForm({ ...shiftForm, graceMinutes: Number(e.target.value) })} className={inputCls} />
                </div>
              </div>
              <div className="flex gap-2 pt-1">
                {shiftForm.id && (
                  <button type="button" onClick={() => setShiftForm({ id: null, name: '', startTime: '09:00', endTime: '18:00', graceMinutes: 15, active: true })} className="px-4 py-2 rounded-xl bg-slate-700 text-xs cursor-pointer">
                    Cancel
                  </button>
                )}
                <button type="submit" className="px-5 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold cursor-pointer">
                  {shiftForm.id ? 'Update Shift' : 'Add Shift'}
                </button>
              </div>
            </form>

            <div className={`rounded-2xl border p-6 space-y-3 ${cardBase}`}>
              <h3 className="text-base font-semibold">Configured Shifts ({shifts.length})</h3>
              <div className="space-y-2">
                {shifts.map((s) => (
                  <div key={s.id} className={`rounded-xl border p-3 flex items-center justify-between text-xs ${dark ? 'border-slate-800 bg-slate-950/50' : 'border-slate-200 bg-slate-50'}`}>
                    <div>
                      <div className="font-semibold flex items-center gap-2">
                        {s.name}
                        {s.overnight && <span className="px-2 py-0.5 rounded-full bg-indigo-500/20 text-indigo-300 text-[10px]">Overnight</span>}
                      </div>
                      <div className="font-mono opacity-75">{s.startTime} — {s.endTime} (Grace {s.graceMinutes}m)</div>
                    </div>
                    <div className="flex gap-1.5">
                      <button
                        type="button"
                        onClick={() => setShiftForm({ id: s.id, name: s.name, startTime: s.startTime, endTime: s.endTime, graceMinutes: s.graceMinutes, active: s.active })}
                        className="px-2.5 py-1 rounded-lg border border-cyan-500/30 text-cyan-400 cursor-pointer"
                      >
                        Edit
                      </button>
                      <button
                        type="button"
                        onClick={() => handleDeleteShift(s.id)}
                        className="px-2.5 py-1 rounded-lg border border-rose-500/30 text-rose-400 cursor-pointer"
                      >
                        Delete
                      </button>
                    </div>
                  </div>
                ))}
              </div>
            </div>
          </div>

          {/* Assign Employee to Shift */}
          <div className={`rounded-2xl border p-6 space-y-4 ${cardBase}`}>
            <h3 className="text-base font-semibold flex items-center gap-2">
              <Users className="w-5 h-5 text-emerald-400" /> Employee Shift Assignments
            </h3>
            <form onSubmit={handleAssignShift} className="grid grid-cols-1 sm:grid-cols-3 gap-3 items-end">
              <div>
                <label className="text-xs opacity-75">Employee *</label>
                <select required value={assignForm.employeeCode} onChange={(e) => setAssignForm({ ...assignForm, employeeCode: e.target.value })} className={inputCls}>
                  <option value="">— Select Employee —</option>
                  {employees.map((e) => (
                    <option key={e.portalEmployeeId} value={e.portalEmployeeId}>{e.portalEmployeeId} · {e.name}</option>
                  ))}
                </select>
              </div>
              <div>
                <label className="text-xs opacity-75">Shift *</label>
                <select required value={assignForm.shiftId} onChange={(e) => setAssignForm({ ...assignForm, shiftId: e.target.value })} className={inputCls}>
                  <option value="">— Select Shift —</option>
                  {shifts.map((s) => (
                    <option key={s.id} value={s.id}>{s.name} ({s.startTime} - {s.endTime})</option>
                  ))}
                </select>
              </div>
              <button type="submit" className="px-5 py-2.5 rounded-xl bg-blue-600 hover:bg-blue-500 text-white text-xs font-semibold cursor-pointer">
                Assign / Update Shift
              </button>
            </form>

            <div className="overflow-x-auto">
              <table className="w-full text-xs">
                <thead>
                  <tr className={dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-700'}>
                    <th className="text-left px-3 py-2.5">Employee ID</th>
                    <th className="text-left px-3 py-2.5">Assigned Shift</th>
                    <th className="text-left px-3 py-2.5">Timing</th>
                    <th className="text-left px-3 py-2.5">Assigned By</th>
                  </tr>
                </thead>
                <tbody>
                  {assignments.length === 0 ? (
                    <tr><td colSpan={4} className="py-6 text-center opacity-50">No employees assigned to shifts yet.</td></tr>
                  ) : (
                    assignments.map((a) => (
                      <tr key={a.employeeCode} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                        <td className="px-3 py-2 font-mono font-semibold text-cyan-400">{a.employeeCode}</td>
                        <td className="px-3 py-2 font-medium">{a.shiftName} {a.overnight ? '(Overnight)' : ''}</td>
                        <td className="px-3 py-2 font-mono">{a.startTime} — {a.endTime}</td>
                        <td className="px-3 py-2 opacity-70">{a.assignedByAdmin || 'Admin'}</td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {/* TAB 3: NOTIFICATION & EMAIL SETTINGS */}
      {activeTab === 'notifications' && (
        <div className="space-y-6">
          <form onSubmit={handleSaveNotifSettings} className={`rounded-2xl border p-6 space-y-4 ${cardBase}`}>
            <h3 className="text-base font-semibold flex items-center gap-2">
              <Mail className="w-5 h-5 text-cyan-400" /> Email Provider &amp; Automated Shift Reminder Settings
            </h3>

            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4 text-xs">
              <label className="inline-flex items-center gap-2 cursor-pointer">
                <input type="checkbox" checked={notifForm.emailEnabled} onChange={(e) => setNotifForm({ ...notifForm, emailEnabled: e.target.checked })} className="accent-cyan-500" />
                Enable Email Notifications
              </label>
              <label className="inline-flex items-center gap-2 cursor-pointer">
                <input type="checkbox" checked={notifForm.remindersEnabled} onChange={(e) => setNotifForm({ ...notifForm, remindersEnabled: e.target.checked })} className="accent-cyan-500" />
                Enable Automated Shift Reminders
              </label>
              <label className="inline-flex items-center gap-2 cursor-pointer">
                <input type="checkbox" checked={notifForm.leaveEmailsEnabled} onChange={(e) => setNotifForm({ ...notifForm, leaveEmailsEnabled: e.target.checked })} className="accent-cyan-500" />
                Leave Approval / Rejection Emails
              </label>
              <label className="inline-flex items-center gap-2 cursor-pointer">
                <input type="checkbox" checked={notifForm.attendanceEmailsEnabled} onChange={(e) => setNotifForm({ ...notifForm, attendanceEmailsEnabled: e.target.checked })} className="accent-cyan-500" />
                Attendance Check-In / Out Emails
              </label>
              <label className="inline-flex items-center gap-2 cursor-pointer">
                <input type="checkbox" checked={notifForm.registrationEmailsEnabled} onChange={(e) => setNotifForm({ ...notifForm, registrationEmailsEnabled: e.target.checked })} className="accent-cyan-500" />
                Employee Registration Verification Email
              </label>
            </div>

            <div className="grid grid-cols-1 md:grid-cols-4 gap-4">
              <div>
                <label className="text-xs opacity-75">Remind Before Shift Start (mins)</label>
                <input type="number" min={1} max={180} value={notifForm.beforeStartMinutes} onChange={(e) => setNotifForm({ ...notifForm, beforeStartMinutes: Number(e.target.value) })} className={inputCls} />
              </div>
              <div>
                <label className="text-xs opacity-75">Remind Before Shift End (mins)</label>
                <input type="number" min={1} max={180} value={notifForm.beforeEndMinutes} onChange={(e) => setNotifForm({ ...notifForm, beforeEndMinutes: Number(e.target.value) })} className={inputCls} />
              </div>
              <div>
                <label className="text-xs opacity-75">Email Provider Preset</label>
                <select
                  value={notifForm.providerPreset}
                  onChange={(e) => {
                    const p = e.target.value;
                    if (p === 'GMAIL') setNotifForm({ ...notifForm, providerPreset: p, smtpHost: 'smtp.gmail.com', smtpPort: 587, useTls: true, useSsl: false });
                    else if (p === 'WORKMAIL') setNotifForm({ ...notifForm, providerPreset: p, smtpHost: 'smtp.mail.us-east-1.awsapps.com', smtpPort: 465, useTls: false, useSsl: true });
                    else if (p === 'MICROSOFT_365') setNotifForm({ ...notifForm, providerPreset: p, smtpHost: 'smtp.office365.com', smtpPort: 587, useTls: true, useSsl: false });
                    else setNotifForm({ ...notifForm, providerPreset: p });
                  }}
                  className={inputCls}
                >
                  <option value="GMAIL">Gmail (App Password)</option>
                  <option value="WORKMAIL">AWS WorkMail</option>
                  <option value="MICROSOFT_365">Microsoft 365 / Outlook</option>
                  <option value="CUSTOM_SMTP">Custom Company SMTP</option>
                </select>
              </div>
              <div>
                <label className="text-xs opacity-75">SMTP Port</label>
                <input type="number" value={notifForm.smtpPort} onChange={(e) => setNotifForm({ ...notifForm, smtpPort: Number(e.target.value) })} className={inputCls} />
              </div>
              <div>
                <label className="text-xs opacity-75">SMTP Host</label>
                <input value={notifForm.smtpHost} onChange={(e) => setNotifForm({ ...notifForm, smtpHost: e.target.value })} placeholder="smtp.gmail.com" className={inputCls} />
              </div>
              <div>
                <label className="text-xs opacity-75">SMTP Username</label>
                <input value={notifForm.smtpUsername} onChange={(e) => setNotifForm({ ...notifForm, smtpUsername: e.target.value })} placeholder="notifications@company.com" className={inputCls} />
              </div>
              <div>
                <label className="text-xs opacity-75">SMTP Password {notifForm.smtpPasswordConfigured ? '(Configured)' : ''}</label>
                <input type="password" value={notifForm.smtpPassword} onChange={(e) => setNotifForm({ ...notifForm, smtpPassword: e.target.value, clearSmtpPassword: false })} placeholder={notifForm.smtpPasswordConfigured ? '•••• (leave blank to keep)' : 'App password / SMTP secret'} className={inputCls} />
              </div>
              <div>
                <label className="text-xs opacity-75">From Email Address</label>
                <input type="email" value={notifForm.fromEmail} onChange={(e) => setNotifForm({ ...notifForm, fromEmail: e.target.value })} placeholder="hr@company.com" className={inputCls} />
              </div>
            </div>

            <div className="flex flex-wrap items-center gap-3 pt-1">
              <button type="submit" className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-blue-600 hover:bg-blue-500 text-white text-xs font-semibold cursor-pointer">
                <Save className="w-4 h-4" /> Save Notification Settings
              </button>
              <div className="flex items-center gap-2 ml-auto">
                <input type="email" value={testEmailTo} onChange={(e) => setTestEmailTo(e.target.value)} placeholder="Test recipient email..." className="px-3 py-2 rounded-xl border border-slate-600 bg-slate-950 text-xs text-white" />
                <button type="button" onClick={handleSendTestEmail} className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold cursor-pointer">
                  <Send className="w-3.5 h-3.5" /> Test Email
                </button>
              </div>
            </div>
          </form>

          {/* Notification Delivery History */}
          <div className={`rounded-2xl border p-6 ${cardBase}`}>
            <div className="flex items-center justify-between mb-4">
              <h3 className="text-base font-semibold">Reminder &amp; Notification Delivery History</h3>
              <button onClick={loadAll} className="text-xs text-cyan-400 hover:underline cursor-pointer">Refresh</button>
            </div>
            <div className="overflow-x-auto max-h-80">
              <table className="w-full text-xs">
                <thead>
                  <tr className={dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-700'}>
                    <th className="text-left px-3 py-2">Time</th>
                    <th className="text-left px-3 py-2">Employee</th>
                    <th className="text-left px-3 py-2">Type</th>
                    <th className="text-left px-3 py-2">Channel</th>
                    <th className="text-left px-3 py-2">Status</th>
                    <th className="text-left px-3 py-2">Details</th>
                  </tr>
                </thead>
                <tbody>
                  {deliveryLogs.length === 0 ? (
                    <tr><td colSpan={6} className="py-6 text-center opacity-50">No reminder deliveries logged yet.</td></tr>
                  ) : (
                    deliveryLogs.map((d) => (
                      <tr key={d.id} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                        <td className="px-3 py-2 font-mono">{new Date(d.sentAt).toLocaleString()}</td>
                        <td className="px-3 py-2 font-mono">{d.employeeCode}</td>
                        <td className="px-3 py-2">{d.reminderType} ({d.shiftDate})</td>
                        <td className="px-3 py-2">{d.channel}</td>
                        <td className="px-3 py-2">
                          <span className={`px-2 py-0.5 rounded-full text-[10px] font-semibold ${
                            d.status === 'SENT' ? 'bg-emerald-500/20 text-emerald-400'
                              : d.status === 'FAILED' ? 'bg-rose-500/20 text-rose-400'
                              : 'bg-amber-500/20 text-amber-400'
                          }`}>{d.status}</span>
                        </td>
                        <td className="px-3 py-2 opacity-75">{d.errorMessage || d.recipientEmail || '—'}</td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </div>
      )}

      {/* TAB 4: SECURITY & PASSWORD */}
      {activeTab === 'security' && (
        <div className="space-y-6">
          <form onSubmit={handleSaveSecuritySettings} className={`rounded-2xl border p-6 space-y-4 ${cardBase}`}>
            <h3 className="text-base font-semibold flex items-center gap-2">
              <ShieldCheck className="w-5 h-5 text-emerald-400" /> Email OTP &amp; QR Security Policies
            </h3>
            <div className="flex flex-wrap gap-6 text-xs">
              <label className="inline-flex items-center gap-2 cursor-pointer">
                <input type="checkbox" checked={secForm.emailOtpRequiredForReset} onChange={(e) => setSecForm({ ...secForm, emailOtpRequiredForReset: e.target.checked })} className="accent-emerald-500" />
                Require Email OTP for Password Reset
              </label>
              <label className="inline-flex items-center gap-2 cursor-pointer">
                <input type="checkbox" checked={secForm.emailOtpRequiredForChange} onChange={(e) => setSecForm({ ...secForm, emailOtpRequiredForChange: e.target.checked })} className="accent-emerald-500" />
                Require Email OTP for Password Change
              </label>
            </div>
            <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
              <div>
                <label className="text-xs opacity-75">OTP Expiry (seconds)</label>
                <input type="number" min={60} max={1800} value={secForm.otpExpirySeconds} onChange={(e) => setSecForm({ ...secForm, otpExpirySeconds: Number(e.target.value) })} className={inputCls} />
              </div>
              <div>
                <label className="text-xs opacity-75">OTP Resend Cooldown (seconds)</label>
                <input type="number" min={15} max={300} value={secForm.otpResendCooldownSeconds} onChange={(e) => setSecForm({ ...secForm, otpResendCooldownSeconds: Number(e.target.value) })} className={inputCls} />
              </div>
              <div>
                <label className="text-xs opacity-75">Max Incorrect OTP Attempts</label>
                <input type="number" min={3} max={10} value={secForm.otpMaxAttempts} onChange={(e) => setSecForm({ ...secForm, otpMaxAttempts: Number(e.target.value) })} className={inputCls} />
              </div>
              <div>
                <label className="text-xs opacity-75">OTP Rate Limit / Hour</label>
                <input type="number" min={3} max={60} value={secForm.otpRateLimitPerHour} onChange={(e) => setSecForm({ ...secForm, otpRateLimitPerHour: Number(e.target.value) })} className={inputCls} />
              </div>
              <div>
                <label className="text-xs opacity-75">Web QR Login Expiry (seconds)</label>
                <input type="number" min={30} max={600} value={secForm.qrLoginExpirySeconds} onChange={(e) => setSecForm({ ...secForm, qrLoginExpirySeconds: Number(e.target.value) })} className={inputCls} />
              </div>
              <div>
                <label className="text-xs opacity-75">Attendance QR Refresh Interval (seconds)</label>
                <input type="number" min={15} max={300} value={secForm.qrAttendanceRefreshSeconds} onChange={(e) => setSecForm({ ...secForm, qrAttendanceRefreshSeconds: Number(e.target.value) })} className={inputCls} />
              </div>
            </div>
            <button type="submit" className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold cursor-pointer">
              <Save className="w-4 h-4" /> Save Security Policy
            </button>
          </form>

          {/* Admin Change Password with Email OTP */}
          <div className={`rounded-2xl border p-6 ${cardBase}`}>
            <div className="flex flex-wrap items-center justify-between gap-2 mb-4">
              <div className="flex items-center gap-2">
                <KeyRound className="w-5 h-5 text-amber-500" />
                <h3 className="text-base font-semibold">Change Admin Password (Email OTP Verified)</h3>
              </div>
              <button
                type="button"
                disabled={pwSaving || pwCooldown > 0}
                onClick={requestAdminPwOtp}
                className="px-3.5 py-1.5 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold cursor-pointer disabled:opacity-50"
              >
                {pwCooldown > 0 ? `Resend OTP (${pwCooldown}s)` : pwOtpStep === 'idle' ? '1. Request Email OTP' : 'Resend Email OTP'}
              </button>
            </div>

            {pwOtpStep !== 'idle' && (
              <div className="mb-4 p-3 rounded-xl border border-cyan-500/30 bg-cyan-500/10 flex flex-wrap items-center gap-3">
                <span className="text-xs flex-1 min-w-[200px]">
                  Enter 6-digit OTP sent to <strong>{pwMaskedEmail || 'your admin email'}</strong>:
                </span>
                <input
                  maxLength={6}
                  value={pwForm.otp}
                  onChange={(e) => setPwForm({ ...pwForm, otp: e.target.value.replace(/\D/g, '').slice(0, 6) })}
                  placeholder="6-digit OTP"
                  className="w-32 px-3 py-1.5 rounded-lg border border-slate-600 bg-slate-950 text-white font-mono text-center tracking-widest text-xs"
                />
                <button
                  type="button"
                  disabled={pwSaving || pwForm.otp.length !== 6 || pwOtpStep === 'verified'}
                  onClick={verifyAdminPwOtp}
                  className="px-3 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold cursor-pointer disabled:opacity-50"
                >
                  {pwOtpStep === 'verified' ? 'Verified ✓' : '2. Verify OTP'}
                </button>
              </div>
            )}

            <form onSubmit={handleChangePassword} className="grid grid-cols-1 md:grid-cols-2 gap-4 max-w-xl">
              <div className="md:col-span-2">
                <label className="text-xs font-medium opacity-80">Current Password</label>
                <input type="password" required value={pwForm.currentPassword} onChange={(e) => setPwForm({ ...pwForm, currentPassword: e.target.value })} className={inputCls} placeholder="Enter current password" />
              </div>
              <div>
                <label className="text-xs font-medium opacity-80">New Password</label>
                <input type="password" required value={pwForm.newPassword} onChange={(e) => setPwForm({ ...pwForm, newPassword: e.target.value })} className={inputCls} placeholder="Min. 8 chars (strong policy)" />
              </div>
              <div>
                <label className="text-xs font-medium opacity-80">Confirm New Password</label>
                <input type="password" required value={pwForm.confirmPassword} onChange={(e) => setPwForm({ ...pwForm, confirmPassword: e.target.value })} className={inputCls} placeholder="Repeat new password" />
              </div>
              <div className="md:col-span-2 pt-1">
                <button type="submit" disabled={pwSaving} className="inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-amber-600 hover:bg-amber-500 text-white text-xs font-semibold cursor-pointer">
                  <KeyRound className="w-4 h-4" /> {pwSaving ? 'Updating...' : 'Update Password'}
                </button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
