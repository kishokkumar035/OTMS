import { useCallback, useEffect, useState } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import { QRCodeSVG } from 'qrcode.react';
import {
  ClipboardCheck, ShieldCheck, AlertTriangle, Edit3, History, X, Search,
  QrCode, RefreshCw, Ban, Clock, CheckCircle2,
} from 'lucide-react';
import { getTodayLocal } from '../../api/dateUtils';
import { apiFetch } from '../../api/client';
import { useTheme } from '../../context/ThemeContext';
import { useToast } from '../../context/ToastContext';

export default function AttendanceManagementPage() {
  const today = getTodayLocal();
  const [startDate, setStartDate] = useState(today);
  const [endDate, setEndDate] = useState(today);
  const [employeeCode, setEmployeeCode] = useState('');
  const [department, setDepartment] = useState('');
  const [statusFilter, setStatusFilter] = useState('');
  const [records, setRecords] = useState([]);
  const [auditLogs, setAuditLogs] = useState([]);
  const [employees, setEmployees] = useState([]);
  const [locations, setLocations] = useState([]);
  const [tab, setTab] = useState('records'); // records | qr | audit
  const [qrData, setQrData] = useState(null);
  const [qrActivity, setQrActivity] = useState({ tokens: [], redemptions: [] });
  const [qrInterval, setQrInterval] = useState(60);
  const [qrAutoRefresh, setQrAutoRefresh] = useState(true);
  const [qrLocationId, setQrLocationId] = useState('');
  const [qrSecondsLeft, setQrSecondsLeft] = useState(0);
  const [qrBusy, setQrBusy] = useState(false);
  const [loading, setLoading] = useState(true);
  const [manualModal, setManualModal] = useState(false);
  const [manualForm, setManualForm] = useState({
    employeeCode: '',
    attendanceDate: today,
    checkInTimeLocal: '09:30',
    checkOutTimeLocal: '18:30',
    status: 'present',
    reason: '',
    confirmOverrideGps: false,
    needsConfirm: false,
  });

  const { dark } = useTheme();
  const { showToast } = useToast();

  const loadData = useCallback(async () => {
    setLoading(true);
    try {
      const qs = new URLSearchParams({ startDate, endDate });
      if (employeeCode) qs.set('employeeCode', employeeCode);
      if (department) qs.set('department', department);
      if (statusFilter) qs.set('status', statusFilter);

      const [recs, logs, emps, locs] = await Promise.all([
        apiFetch(`/api/admin/emp-mgmt/attendance?${qs.toString()}`),
        apiFetch('/api/admin/emp-mgmt/attendance/audit-logs'),
        apiFetch('/api/admin/emp-mgmt/employees'),
        apiFetch('/api/admin/emp-mgmt/locations', { skipAuthRedirect: true }).catch(() => []),
      ]);
      setRecords(Array.isArray(recs) ? recs : []);
      setAuditLogs(Array.isArray(logs) ? logs : []);
      setEmployees(Array.isArray(emps) ? emps : []);
      setLocations(Array.isArray(locs) ? locs : []);
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  }, [startDate, endDate, employeeCode, department, statusFilter, showToast]);

  const loadQrActivity = useCallback(async () => {
    try {
      const act = await apiFetch('/api/admin/emp-mgmt/attendance-qr/activity');
      setQrActivity(act || { tokens: [], redemptions: [] });
    } catch {
      // ignore
    }
  }, []);

  const generateFreshQr = useCallback(async (customInterval) => {
    setQrBusy(true);
    try {
      const interval = customInterval ?? qrInterval;
      const res = await apiFetch('/api/admin/emp-mgmt/attendance-qr/generate', {
        method: 'POST',
        body: JSON.stringify({
          locationId: qrLocationId ? Number(qrLocationId) : null,
          intervalSeconds: Number(interval),
        }),
      });
      setQrData(res);
      setQrSecondsLeft(res.refreshIntervalSeconds || interval);
      await loadQrActivity();
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setQrBusy(false);
    }
  }, [qrInterval, qrLocationId, loadQrActivity, showToast]);

  const revokeActiveQr = async () => {
    try {
      await apiFetch('/api/admin/emp-mgmt/attendance-qr/revoke', { method: 'POST' });
      setQrData(null);
      setQrSecondsLeft(0);
      showToast('Active QR codes revoked.');
      await loadQrActivity();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  // Generate a fresh QR every time Admin opens the Dynamic QR tab
  useEffect(() => {
    if (tab !== 'qr') return;
    generateFreshQr();
  }, [tab, generateFreshQr]);

  // Countdown + optional auto-refresh for Dynamic QR
  useEffect(() => {
    if (tab !== 'qr' || !qrData) return;
    const t = setInterval(() => {
      const left = Math.max(0, Math.floor((new Date(qrData.expiresAt).getTime() - Date.now()) / 1000));
      setQrSecondsLeft(left);
      if (left <= 0 && qrAutoRefresh && !qrBusy) {
        generateFreshQr();
      }
    }, 1000);
    return () => clearInterval(t);
  }, [tab, qrData, qrAutoRefresh, qrBusy, generateFreshQr]);

  // Refresh QR attendance activity periodically while QR tab is open
  useEffect(() => {
    if (tab !== 'qr') return;
    const actTimer = setInterval(loadQrActivity, 5000);
    return () => clearInterval(actTimer);
  }, [tab, loadQrActivity]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  // Auto-refresh attendance records every 30 seconds
  useEffect(() => {
    const interval = setInterval(() => loadData(), 30000);
    return () => clearInterval(interval);
  }, [loadData]);

  const departments = Array.from(new Set(employees.map((e) => e.department).filter(Boolean)));
  const provisioned = employees.filter((e) => e.hasPortalAccount);

  const openManualForRecord = (rec) => {
    setManualForm({
      employeeCode: rec ? rec.subjectId : (provisioned[0]?.portalEmployeeId || ''),
      attendanceDate: rec ? rec.attendanceDate : today,
      checkInTimeLocal: rec?.checkInTime ? new Date(rec.checkInTime).toTimeString().slice(0, 5) : '09:30',
      checkOutTimeLocal: rec?.checkOutTime ? new Date(rec.checkOutTime).toTimeString().slice(0, 5) : '',
      status: rec ? rec.status : 'present',
      reason: '',
      confirmOverrideGps: false,
      needsConfirm: Boolean(rec?.gpsVerified),
    });
    setManualModal(true);
  };

  const toUtcIso = (dateStr, hhmm) => {
    if (!hhmm) return null;
    return new Date(`${dateStr}T${hhmm}:00`).toISOString();
  };

  const submitManual = async (e) => {
    e.preventDefault();
    try {
      await apiFetch('/api/admin/emp-mgmt/attendance/manual', {
        method: 'POST',
        body: JSON.stringify({
          employeeCode: manualForm.employeeCode,
          attendanceDate: manualForm.attendanceDate,
          checkInTimeIso: toUtcIso(manualForm.attendanceDate, manualForm.checkInTimeLocal),
          checkOutTimeIso: toUtcIso(manualForm.attendanceDate, manualForm.checkOutTimeLocal),
          status: manualForm.status,
          reason: manualForm.reason,
          confirmOverrideGps: manualForm.confirmOverrideGps,
        }),
      });
      showToast('Manual attendance recorded with audit log.');
      setManualModal(false);
      await loadData();
    } catch (err) {
      if (err.code === 'GPS_OVERRIDE_CONFIRMATION_REQUIRED') {
        setManualForm((f) => ({ ...f, needsConfirm: true }));
      }
      showToast(err.message, 'error');
    }
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  const inputCls = `mt-1 w-full px-3 py-2 rounded-xl border text-xs outline-none focus:ring-2 focus:ring-cyan-500/30 ${
    dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'
  }`;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold flex items-center gap-2">
            <ClipboardCheck className="w-6 h-6 text-cyan-400" />
            Attendance Management (GPS &amp; Audit)
          </h1>
          <p className="text-xs opacity-65 mt-0.5">
            Monitor GPS-verified check-ins/check-outs, distance from workplace, and perform audited manual corrections.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            onClick={() => setTab('records')}
            className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border text-xs font-medium cursor-pointer ${
              tab === 'records' ? 'border-cyan-500 bg-cyan-500/15 text-cyan-300' : 'border-slate-500/30 hover:bg-white/5'
            }`}
          >
            <ClipboardCheck className="w-4 h-4 text-cyan-400" /> Records
          </button>
          <button
            onClick={() => setTab('qr')}
            className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border text-xs font-medium cursor-pointer ${
              tab === 'qr' ? 'border-emerald-500 bg-emerald-500/15 text-emerald-300' : 'border-slate-500/30 hover:bg-white/5'
            }`}
          >
            <QrCode className="w-4 h-4 text-emerald-400" /> Dynamic QR Attendance
          </button>
          <button
            onClick={() => setTab('audit')}
            className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border text-xs font-medium cursor-pointer ${
              tab === 'audit' ? 'border-indigo-500 bg-indigo-500/15 text-indigo-300' : 'border-slate-500/30 hover:bg-white/5'
            }`}
          >
            <History className="w-4 h-4 text-indigo-400" /> Audit Logs ({auditLogs.length})
          </button>
          <button
            onClick={() => openManualForRecord(null)}
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-gradient-to-r from-cyan-500 to-blue-600 text-white text-xs font-semibold shadow-lg shadow-cyan-500/20 cursor-pointer"
          >
            <Edit3 className="w-4 h-4" />
            Manual Attendance
          </button>
        </div>
      </div>

      {tab === 'qr' ? (
        /* Dynamic Company QR Attendance Tab */
        <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
          <div className={`rounded-2xl border p-6 flex flex-col items-center text-center space-y-4 ${cardBase}`}>
            <div className="w-full flex flex-wrap items-center justify-between gap-2">
              <div className="text-left">
                <h3 className="text-base font-semibold flex items-center gap-2">
                  <QrCode className="w-5 h-5 text-emerald-400" /> Dynamic Company QR Check-In
                </h3>
                <p className="text-xs opacity-65">Employees scan this live QR using the OTMS Mobile App.</p>
              </div>
              <span className={`px-2.5 py-1 rounded-full text-[11px] font-mono font-semibold ${
                qrData && qrSecondsLeft > 0
                  ? 'bg-emerald-500/15 text-emerald-400 border border-emerald-500/30'
                  : 'bg-rose-500/15 text-rose-400 border border-rose-500/30'
              }`}>
                {qrData && qrSecondsLeft > 0 ? `ACTIVE • ${qrSecondsLeft}s` : 'EXPIRED / REVOKED'}
              </span>
            </div>

            {/* Config Controls */}
            <div className="w-full grid grid-cols-1 sm:grid-cols-2 gap-3 text-left">
              <div>
                <label className="text-[11px] opacity-70">Workplace Location (Optional)</label>
                <select
                  value={qrLocationId}
                  onChange={(e) => setQrLocationId(e.target.value)}
                  className={inputCls}
                >
                  <option value="">All Company Locations</option>
                  {locations.map((l) => (
                    <option key={l.id} value={l.id}>{l.name}</option>
                  ))}
                </select>
              </div>
              <div>
                <label className="text-[11px] opacity-70">Refresh Interval</label>
                <select
                  value={qrInterval}
                  onChange={(e) => {
                    const val = Number(e.target.value);
                    setQrInterval(val);
                    generateFreshQr(val);
                  }}
                  className={inputCls}
                >
                  <option value={30}>Every 30 seconds</option>
                  <option value={60}>Every 60 seconds</option>
                  <option value={120}>Every 2 minutes</option>
                  <option value={180}>Every 3 minutes</option>
                </select>
              </div>
            </div>

            <label className="inline-flex items-center gap-2 text-xs cursor-pointer self-start">
              <input
                type="checkbox"
                checked={qrAutoRefresh}
                onChange={(e) => setQrAutoRefresh(e.target.checked)}
                className="accent-emerald-500"
              />
              Auto-refresh QR code when timer expires
            </label>

            {qrData?.qrToken ? (
              <div className="p-5 rounded-2xl bg-white shadow-xl border-4 border-emerald-500/20">
                <QRCodeSVG value={qrData.qrToken} size={230} level="M" includeMargin={false} />
              </div>
            ) : (
              <div className="h-[260px] w-full flex items-center justify-center text-xs opacity-60">
                No active QR code. Click Generate Fresh QR below.
              </div>
            )}

            {qrData && (
              <div className="text-[11px] opacity-75 font-mono space-y-0.5">
                <div>Tenant: <strong>{qrData.tenantId}</strong> • Location: <strong>{qrData.locationName}</strong></div>
                <div className="flex items-center justify-center gap-1">
                  <Clock className="w-3 h-3 text-cyan-400" />
                  Expires at {new Date(qrData.expiresAt).toLocaleTimeString()}
                </div>
              </div>
            )}

            <div className="flex flex-wrap gap-2.5 pt-1">
              <button
                type="button"
                disabled={qrBusy}
                onClick={() => generateFreshQr()}
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold cursor-pointer disabled:opacity-50"
              >
                <RefreshCw className={`w-3.5 h-3.5 ${qrBusy ? 'animate-spin' : ''}`} />
                Generate Fresh QR
              </button>
              <button
                type="button"
                onClick={revokeActiveQr}
                className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl border border-rose-500/40 text-rose-400 hover:bg-rose-500/10 text-xs font-semibold cursor-pointer"
              >
                <Ban className="w-3.5 h-3.5" />
                Revoke Active QR
              </button>
            </div>
          </div>

          {/* QR Activity Feed */}
          <div className={`rounded-2xl border p-5 space-y-4 ${cardBase}`}>
            <div className="flex items-center justify-between">
              <h3 className="text-base font-semibold">QR Attendance Activity</h3>
              <button onClick={loadQrActivity} className="text-xs text-cyan-400 hover:underline cursor-pointer">
                Refresh
              </button>
            </div>
            <div className="space-y-2 max-h-[340px] overflow-y-auto">
              {(qrActivity.redemptions || []).length === 0 ? (
                <div className="py-8 text-center text-xs opacity-60">No QR check-ins recorded yet.</div>
              ) : (
                qrActivity.redemptions.map((r, idx) => (
                  <div
                    key={`${r.tokenId}-${r.employeeCode}-${idx}`}
                    className={`rounded-xl border p-3 text-xs flex items-center justify-between ${
                      dark ? 'border-slate-800 bg-slate-950/50' : 'border-slate-200 bg-slate-50'
                    }`}
                  >
                    <div className="flex items-center gap-2">
                      <CheckCircle2 className="w-4 h-4 text-emerald-400 shrink-0" />
                      <div>
                        <div className="font-semibold font-mono">{r.employeeCode}</div>
                        <div className="text-[10px] opacity-60 font-mono">Token: {r.tokenId.slice(0, 12)}…</div>
                      </div>
                    </div>
                    <span className="font-mono text-[11px] opacity-75">
                      {new Date(r.redeemedAt).toLocaleTimeString()}
                    </span>
                  </div>
                ))
              )}
            </div>
            <div className="pt-2 border-t border-slate-500/20">
              <div className="text-xs font-semibold mb-2 opacity-80">Recent Generated QR Tokens</div>
              <div className="space-y-1.5 max-h-40 overflow-y-auto text-[11px]">
                {(qrActivity.tokens || []).slice(0, 8).map((t) => (
                  <div key={t.tokenId} className="flex items-center justify-between font-mono opacity-80">
                    <span>{t.tokenId.slice(0, 12)}… ({t.usedCount} scan{t.usedCount === 1 ? '' : 's'})</span>
                    <span className={t.revoked ? 'text-amber-400' : t.expired ? 'text-rose-400' : 'text-emerald-400'}>
                      {t.revoked ? 'REVOKED' : t.expired ? 'EXPIRED' : 'ACTIVE'}
                    </span>
                  </div>
                ))}
              </div>
            </div>
          </div>
        </div>
      ) : tab === 'records' ? (
        <>
          {/* Filters */}
          <div className={`rounded-2xl border p-4 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3 ${cardBase}`}>
            <div>
              <label className="text-[11px] opacity-70">From Date</label>
              <input type="date" value={startDate} onChange={(e) => setStartDate(e.target.value)} className={inputCls} />
            </div>
            <div>
              <label className="text-[11px] opacity-70">To Date</label>
              <input type="date" value={endDate} onChange={(e) => setEndDate(e.target.value)} className={inputCls} />
            </div>
            <div>
              <label className="text-[11px] opacity-70">Employee ID / Name</label>
              <div className="relative">
                <Search className="w-3.5 h-3.5 opacity-50 absolute left-3 top-4" />
                <input
                  value={employeeCode}
                  onChange={(e) => setEmployeeCode(e.target.value)}
                  placeholder="EMP-00001 or name"
                  className={`${inputCls} pl-8`}
                />
              </div>
            </div>
            <div>
              <label className="text-[11px] opacity-70">Department</label>
              <select value={department} onChange={(e) => setDepartment(e.target.value)} className={inputCls}>
                <option value="">All Departments</option>
                {departments.map((d) => <option key={d} value={d}>{d}</option>)}
              </select>
            </div>
            <div>
              <label className="text-[11px] opacity-70">Status</label>
              <select value={statusFilter} onChange={(e) => setStatusFilter(e.target.value)} className={inputCls}>
                <option value="">All Statuses</option>
                <option value="present">Present</option>
                <option value="late">Late</option>
                <option value="halfday">Half Day</option>
                <option value="permission">Permission</option>
                <option value="absent">Absent</option>
              </select>
            </div>
          </div>

          {/* Records Table */}
          <div className={`rounded-2xl border p-5 ${cardBase}`}>
            <div className="overflow-x-auto">
              <table className="w-full text-xs">
                <thead>
                  <tr className={dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-700'}>
                    <th className="text-left px-3 py-3 rounded-l-xl">Date</th>
                    <th className="text-left px-3 py-3">Employee</th>
                    <th className="text-left px-3 py-3">Check-In</th>
                    <th className="text-left px-3 py-3">Check-Out</th>
                    <th className="text-left px-3 py-3">Hours</th>
                    <th className="text-left px-3 py-3">Status</th>
                    <th className="text-left px-3 py-3">GPS &amp; Distance</th>
                    <th className="text-right px-3 py-3 rounded-r-xl">Action</th>
                  </tr>
                </thead>
                <tbody>
                  {loading ? (
                    <tr><td colSpan={8} className="py-8 text-center opacity-60">Loading attendance...</td></tr>
                  ) : records.length === 0 ? (
                    <tr><td colSpan={8} className="py-8 text-center opacity-60">No attendance records found for this filter.</td></tr>
                  ) : (
                    records.map((r) => (
                      <tr key={r.id} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                        <td className="px-3 py-3 font-mono">{r.attendanceDate}</td>
                        <td className="px-3 py-3">
                          <div className="font-semibold">{r.employeeName}</div>
                          <div className="font-mono text-[11px] opacity-65">{r.subjectId} • {r.department}</div>
                        </td>
                        <td className="px-3 py-3 font-mono">{r.checkInTime ? new Date(r.checkInTime).toLocaleTimeString() : '—'}</td>
                        <td className="px-3 py-3 font-mono">{r.checkOutTime ? new Date(r.checkOutTime).toLocaleTimeString() : '—'}</td>
                        <td className="px-3 py-3 font-mono">
                          {r.totalWorkingMinutes ? `${Math.floor(r.totalWorkingMinutes / 60)}h ${r.totalWorkingMinutes % 60}m` : '—'}
                        </td>
                        <td className="px-3 py-3">
                          <span className="px-2.5 py-0.5 rounded-full capitalize border border-cyan-500/30 bg-cyan-500/15 text-cyan-400">
                            {r.status}
                          </span>
                          {r.shiftName && <div className="text-[10px] opacity-65 mt-0.5">{r.shiftName}</div>}
                        </td>
                        <td className="px-3 py-3">
                          {r.gpsVerified ? (
                            <span className="inline-flex items-center gap-1 text-emerald-400">
                              <ShieldCheck className="w-3.5 h-3.5" />
                              GPS {r.checkInDistanceMeters != null ? `${r.checkInDistanceMeters.toFixed(1)}m` : 'Verified'}
                              {r.workplaceName ? ` • ${r.workplaceName}` : ''}
                            </span>
                          ) : r.source === 'QR' ? (
                            <span className="inline-flex items-center gap-1 text-cyan-400">
                              <QrCode className="w-3.5 h-3.5" />
                              Company QR {r.workplaceName ? `• ${r.workplaceName}` : ''}
                            </span>
                          ) : (
                            <span className="inline-flex items-center gap-1 text-amber-400">
                              <AlertTriangle className="w-3.5 h-3.5" /> {r.verificationStatus}
                            </span>
                          )}
                          {r.manualReason && (
                            <div className="text-[11px] opacity-65 mt-0.5">Note: {r.manualReason}</div>
                          )}
                        </td>
                        <td className="px-3 py-3 text-right">
                          <button
                            onClick={() => openManualForRecord(r)}
                            className="px-2.5 py-1 rounded-lg border border-blue-500/30 text-blue-400 hover:bg-blue-500/15 cursor-pointer"
                          >
                            Correct
                          </button>
                        </td>
                      </tr>
                    ))
                  )}
                </tbody>
              </table>
            </div>
          </div>
        </>
      ) : (
        /* Audit Logs Tab */
        <div className={`rounded-2xl border p-5 ${cardBase}`}>
          <h3 className="text-base font-semibold mb-4">Attendance Audit Logs</h3>
          <div className="overflow-x-auto">
            <table className="w-full text-xs">
              <thead>
                <tr className={dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-700'}>
                  <th className="text-left px-3 py-2.5">Timestamp</th>
                  <th className="text-left px-3 py-2.5">Subject</th>
                  <th className="text-left px-3 py-2.5">Action</th>
                  <th className="text-left px-3 py-2.5">Actor</th>
                  <th className="text-left px-3 py-2.5">Change / Distance</th>
                  <th className="text-left px-3 py-2.5">Reason</th>
                </tr>
              </thead>
              <tbody>
                {auditLogs.map((l) => (
                  <tr key={l.id} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                    <td className="px-3 py-2.5 font-mono">{new Date(l.createdAt).toLocaleString()}</td>
                    <td className="px-3 py-2.5 font-mono">{l.subjectId} ({l.attendanceDate || '—'})</td>
                    <td className="px-3 py-2.5">
                      <span className={`px-2 py-0.5 rounded-full text-[11px] ${
                        l.actionType.includes('FAILED') || l.actionType.includes('OUTSIDE') || l.actionType.includes('LOW')
                          ? 'bg-rose-500/15 text-rose-400'
                          : 'bg-cyan-500/15 text-cyan-400'
                      }`}>
                        {l.actionType}
                      </span>
                    </td>
                    <td className="px-3 py-2.5">{l.actorId} ({l.actorRole})</td>
                    <td className="px-3 py-2.5">
                      {l.previousStatus || '—'} → {l.newStatus || '—'}
                      {l.distanceM != null ? ` (${l.distanceM.toFixed(1)}m)` : ''}
                    </td>
                    <td className="px-3 py-2.5 opacity-80">{l.reason || '—'}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}

      {/* Manual Attendance Modal */}
      <AnimatePresence>
        {manualModal && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={() => setManualModal(false)}
            className="fixed inset-0 z-50 bg-slate-950/70 backdrop-blur-sm flex items-center justify-center p-4"
          >
            <motion.div
              initial={{ opacity: 0, scale: 0.94 }}
              animate={{ opacity: 1, scale: 1 }}
              exit={{ opacity: 0, scale: 0.94 }}
              onClick={(e) => e.stopPropagation()}
              className={`w-full max-w-lg rounded-2xl border p-6 shadow-2xl ${cardBase}`}
            >
              <div className="flex items-center justify-between mb-4">
                <h3 className="text-base font-semibold">Manual Attendance Marking / Correction</h3>
                <button onClick={() => setManualModal(false)} className="opacity-70 hover:opacity-100 cursor-pointer">
                  <X className="w-5 h-5" />
                </button>
              </div>
              <form onSubmit={submitManual} className="space-y-4">
                <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
                  <div>
                    <label className="text-xs font-medium opacity-80">Employee ID *</label>
                    <select
                      required
                      value={manualForm.employeeCode}
                      onChange={(e) => setManualForm({ ...manualForm, employeeCode: e.target.value })}
                      className={inputCls}
                    >
                      <option value="">Select Provisioned Employee</option>
                      {provisioned.map((e) => (
                        <option key={e.portalEmployeeId} value={e.portalEmployeeId}>
                          {e.portalEmployeeId} — {e.name}
                        </option>
                      ))}
                    </select>
                  </div>
                  <div>
                    <label className="text-xs font-medium opacity-80">Attendance Date *</label>
                    <input
                      type="date"
                      required
                      value={manualForm.attendanceDate}
                      onChange={(e) => setManualForm({ ...manualForm, attendanceDate: e.target.value })}
                      className={inputCls}
                    />
                  </div>
                  <div>
                    <label className="text-xs font-medium opacity-80">Check-In Time</label>
                    <input
                      type="time"
                      value={manualForm.checkInTimeLocal}
                      onChange={(e) => setManualForm({ ...manualForm, checkInTimeLocal: e.target.value })}
                      className={inputCls}
                    />
                  </div>
                  <div>
                    <label className="text-xs font-medium opacity-80">Check-Out Time</label>
                    <input
                      type="time"
                      value={manualForm.checkOutTimeLocal}
                      onChange={(e) => setManualForm({ ...manualForm, checkOutTimeLocal: e.target.value })}
                      className={inputCls}
                    />
                  </div>
                  <div className="sm:col-span-2">
                    <label className="text-xs font-medium opacity-80">Status *</label>
                    <select
                      value={manualForm.status}
                      onChange={(e) => setManualForm({ ...manualForm, status: e.target.value })}
                      className={inputCls}
                    >
                      <option value="present">Present</option>
                      <option value="late">Late</option>
                      <option value="halfday">Half Day</option>
                      <option value="permission">Permission</option>
                      <option value="absent">Absent</option>
                    </select>
                  </div>
                </div>
                <div>
                  <label className="text-xs font-medium opacity-80">Reason for Manual Correction *</label>
                  <textarea
                    required
                    rows={3}
                    value={manualForm.reason}
                    onChange={(e) => setManualForm({ ...manualForm, reason: e.target.value })}
                    placeholder="Explain why this manual entry/correction is required (logged permanently in audit trail)..."
                    className={inputCls}
                  />
                </div>
                {manualForm.needsConfirm && (
                  <label className="flex items-start gap-2 p-3 rounded-xl bg-amber-500/15 border border-amber-500/30 text-amber-300 text-xs cursor-pointer">
                    <input
                      type="checkbox"
                      checked={manualForm.confirmOverrideGps}
                      onChange={(e) => setManualForm({ ...manualForm, confirmOverrideGps: e.target.checked })}
                      className="mt-0.5 accent-amber-500"
                    />
                    <span>
                      This record is GPS-verified. Confirm explicit override (original GPS verification metadata stays preserved in audit logs).
                    </span>
                  </label>
                )}
                <div className="flex justify-end gap-2 pt-2">
                  <button type="button" onClick={() => setManualModal(false)} className="px-4 py-2 rounded-xl border border-slate-500/30 text-xs cursor-pointer">
                    Cancel
                  </button>
                  <button type="submit" className="px-5 py-2 rounded-xl bg-blue-600 hover:bg-blue-500 text-white text-xs font-semibold cursor-pointer">
                    Save Audited Correction
                  </button>
                </div>
              </form>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}
