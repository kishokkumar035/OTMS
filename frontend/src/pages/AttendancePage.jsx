import { useCallback, useEffect, useMemo, useState } from 'react';
import { motion } from 'framer-motion';
import { Calendar, CheckCheck, Lock, Save, Loader2, ShieldCheck, AlertTriangle } from 'lucide-react';
import { apiFetch } from '../api/client';
import { useTheme } from '../context/ThemeContext';
import { useToast } from '../context/ToastContext';

const STATUS_OPTIONS = [
  { key: 'present',    label: 'Present',    dark: 'bg-emerald-500/20 border-emerald-400 text-emerald-300', light: 'bg-emerald-50 border-emerald-400 text-emerald-700' },
  { key: 'absent',     label: 'Absent',     dark: 'bg-rose-500/20 border-rose-400 text-rose-300',         light: 'bg-rose-50 border-rose-400 text-rose-700' },
  { key: 'permission', label: 'Permission', dark: 'bg-amber-500/20 border-amber-400 text-amber-300',      light: 'bg-amber-50 border-amber-400 text-amber-700' },
  { key: 'halfday',    label: 'Half Day',   dark: 'bg-indigo-500/20 border-indigo-400 text-indigo-300',   light: 'bg-indigo-50 border-indigo-400 text-indigo-700' },
  { key: 'late',       label: 'Late',       dark: 'bg-purple-500/20 border-purple-400 text-purple-300',   light: 'bg-purple-50 border-purple-400 text-purple-700' },
];

const getTodayLocal = () => {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
};

export default function AttendancePage() {
  const [selectedDate, setSelectedDate] = useState(() => getTodayLocal());
  const [payload, setPayload]           = useState(null);
  const [rows, setRows]                 = useState([]);
  const [loading, setLoading]           = useState(true);
  const [saving, setSaving]             = useState(false);
  const { dark } = useTheme();
  const { showToast } = useToast();

  const loadDate = useCallback(async (dateStr) => {
    setLoading(true);
    try {
      const data = await apiFetch(`/api/attendance?date=${encodeURIComponent(dateStr)}`);
      setPayload(data);
      setRows(data.records || []);
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  }, [showToast]);

  useEffect(() => { loadDate(selectedDate); }, [selectedDate, loadDate]);

  const isPastDate = payload?.pastDate ?? false;
  const isToday    = payload?.date === payload?.today;

  const liveSummary = useMemo(() => {
    const c = { totalEmployees: rows.length, present: 0, absent: 0, permission: 0, halfday: 0, late: 0, notMarked: 0 };
    rows.forEach((r) => {
      if (r.status && c[r.status] !== undefined) c[r.status]++;
      else c.notMarked++;
    });
    return c;
  }, [rows]);

  const setRowStatus = (empId, status) => {
    if (isPastDate) return;
    setRows((prev) => prev.map((r) => r.employeeId === empId ? { ...r, status } : r));
  };

  const setRowRemark = (empId, remarks) => {
    if (isPastDate) return;
    setRows((prev) => prev.map((r) => r.employeeId === empId ? { ...r, remarks } : r));
  };

  const markAllPresent = () => {
    if (isPastDate) return;
    setRows((prev) => prev.map((r) => ({ ...r, status: 'present' })));
  };

  const handleSave = async () => {
    if (isPastDate || saving) return;
    setSaving(true);
    try {
      const items = rows
        .filter((r) => r.status)
        .map((r) => ({ employeeId: r.employeeId, status: r.status, remarks: r.remarks || '' }));
      await apiFetch('/api/attendance/bulk', {
        method: 'POST',
        body: JSON.stringify({ date: selectedDate, items }),
      });
      showToast('Attendance saved successfully');
      await loadDate(selectedDate);
    } catch (err) {
      showToast(err.message || 'Failed to save attendance', 'error');
    } finally {
      setSaving(false);
    }
  };

  const card = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  const summaryItems = [
    { label: 'Total Active', val: liveSummary.totalEmployees, color: dark ? 'text-slate-100' : 'text-slate-800',   border: '' },
    { label: 'Present',      val: liveSummary.present,        color: 'text-emerald-400',                           border: 'border-emerald-500/30' },
    { label: 'Absent',       val: liveSummary.absent,         color: 'text-rose-400',                              border: 'border-rose-500/30' },
    { label: 'Permission',   val: liveSummary.permission,     color: 'text-amber-400',                             border: 'border-amber-500/30' },
    { label: 'Half Day',     val: liveSummary.halfday,        color: 'text-indigo-400',                            border: 'border-indigo-500/30' },
    { label: 'Not Marked',   val: liveSummary.notMarked,      color: dark ? 'text-slate-400' : 'text-slate-500',   border: '' },
  ];

  return (
    <div className="space-y-5">

      {/* ── Page header ───────────────────────────────────────────────────── */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold">Attendance Table</h1>
          <p className="text-xs opacity-60 mt-0.5">Active employees · daily attendance register</p>
        </div>
        {isPastDate ? (
          <span className="inline-flex items-center gap-1.5 px-3 py-1.5 rounded-full text-xs font-medium bg-rose-500/15 border border-rose-500/30 text-rose-400">
            <Lock className="w-3.5 h-3.5" /> Locked — Past Date
          </span>
        ) : isToday ? (
          <span className="px-3 py-1.5 rounded-full text-xs font-medium bg-emerald-500/15 border border-emerald-500/30 text-emerald-400">
            Today
          </span>
        ) : (
          <span className="px-3 py-1.5 rounded-full text-xs font-medium bg-cyan-500/15 border border-cyan-500/30 text-cyan-400">
            Future Date
          </span>
        )}
      </div>

      {/* ── Date picker ───────────────────────────────────────────────────── */}
      <div className={`rounded-2xl border p-4 ${card}`}>
        <div className="flex flex-wrap items-center gap-3">
          <div className="flex items-center gap-2 text-sm font-medium shrink-0">
            <Calendar className="w-4 h-4 text-cyan-400" />
            <span>Select Date</span>
          </div>
          <input
            type="date"
            value={selectedDate}
            onChange={(e) => setSelectedDate(e.target.value)}
            className={`px-3 py-2 rounded-xl border text-sm outline-none focus:ring-2 focus:ring-cyan-500/30 transition ${
              dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-slate-50 border-slate-300 text-slate-900'
            }`}
          />
          <span className="text-xs opacity-55 ml-auto">
            Showing <strong>{selectedDate}</strong>
          </span>
        </div>
      </div>

      {/* ── Summary cards ─────────────────────────────────────────────────── */}
      <div className="grid grid-cols-3 sm:grid-cols-6 gap-3">
        {summaryItems.map((s) => (
          <div key={s.label} className={`rounded-2xl border p-3.5 ${card} ${s.border}`}>
            <p className="text-[11px] opacity-60 leading-none">{s.label}</p>
            <p className={`text-2xl font-bold mt-1.5 leading-none ${s.color}`}>{s.val}</p>
          </div>
        ))}
      </div>

      {/* ── Attendance table ──────────────────────────────────────────────── */}
      <div className={`rounded-2xl border ${card}`}>

        {/* Table toolbar */}
        <div className="flex flex-wrap items-center justify-between gap-3 px-5 py-4 border-b border-inherit">
          <h3 className="text-base font-semibold">Mark Attendance</h3>
          <div className="flex items-center gap-2.5">
            <button
              type="button"
              disabled={isPastDate}
              onClick={markAllPresent}
              className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border text-xs font-medium transition cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed ${
                dark ? 'border-slate-700 bg-slate-800 hover:bg-slate-700' : 'border-slate-300 bg-slate-50 hover:bg-slate-100'
              }`}
            >
              <CheckCheck className="w-4 h-4 text-emerald-400" />
              Mark All Present
            </button>
            <motion.button
              whileTap={{ scale: 0.97 }}
              type="button"
              disabled={isPastDate || saving}
              onClick={handleSave}
              className="inline-flex items-center gap-2 px-5 py-2 rounded-xl bg-gradient-to-r from-cyan-500 to-blue-600 hover:from-cyan-400 hover:to-blue-500 text-white text-xs font-semibold shadow-lg shadow-cyan-500/20 transition cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed"
            >
              {saving ? <Loader2 className="w-4 h-4 animate-spin" /> : <Save className="w-4 h-4" />}
              {saving ? 'Saving…' : 'Save Attendance'}
            </motion.button>
          </div>
        </div>

        {isPastDate && (
          <div className="mx-5 mt-4 px-3.5 py-2.5 rounded-xl bg-rose-500/10 border border-rose-500/20 text-rose-400 text-xs flex items-center gap-2">
            <Lock className="w-3.5 h-3.5 shrink-0" />
            Attendance for past dates is locked. You can view records but cannot modify them.
          </div>
        )}

        <div className="overflow-x-auto px-5 pb-5 pt-4">
          <table className="w-full border-separate border-spacing-y-0 text-sm">

            {/* ── Column widths ──────────────────────────────────────────── */}
            <colgroup>
              <col style={{ width: '8%' }}  />  {/* Code        */}
              <col style={{ width: '14%' }} />  {/* Name        */}
              <col style={{ width: '13%' }} />  {/* Department  */}
              <col style={{ width: '10%' }} />  {/* Role        */}
              <col style={{ width: '12%' }} />  {/* Check-In/Out */}
              <col style={{ width: '43%' }} />  {/* Status & Remarks */}
            </colgroup>

            <thead>
              <tr className={`text-xs ${dark ? 'text-slate-400' : 'text-slate-500'}`}>
                <th className={`text-left px-3 py-2.5 font-semibold uppercase tracking-wide rounded-l-xl ${dark ? 'bg-slate-800/60' : 'bg-slate-100'}`}>Code</th>
                <th className={`text-left px-3 py-2.5 font-semibold uppercase tracking-wide ${dark ? 'bg-slate-800/60' : 'bg-slate-100'}`}>Name</th>
                <th className={`text-left px-3 py-2.5 font-semibold uppercase tracking-wide ${dark ? 'bg-slate-800/60' : 'bg-slate-100'}`}>Department</th>
                <th className={`text-left px-3 py-2.5 font-semibold uppercase tracking-wide ${dark ? 'bg-slate-800/60' : 'bg-slate-100'}`}>Role</th>
                <th className={`text-left px-3 py-2.5 font-semibold uppercase tracking-wide ${dark ? 'bg-slate-800/60' : 'bg-slate-100'}`}>Check-In / Out</th>
                <th className={`text-left px-3 py-2.5 font-semibold uppercase tracking-wide rounded-r-xl ${dark ? 'bg-slate-800/60' : 'bg-slate-100'}`}>Status &amp; Remarks</th>
              </tr>
            </thead>

            <tbody>
              {loading ? (
                <tr>
                  <td colSpan={6} className="py-14 text-center text-sm opacity-50">
                    <Loader2 className="w-5 h-5 animate-spin mx-auto mb-2 opacity-50" />
                    Loading employees…
                  </td>
                </tr>
              ) : rows.length === 0 ? (
                <tr>
                  <td colSpan={6} className="py-14 text-center text-sm opacity-50">
                    No active employees found.
                  </td>
                </tr>
              ) : (
                rows.map((emp, idx) => {
                  const isLast = idx === rows.length - 1;
                  const rowBorder = isLast ? '' : dark ? 'border-b border-slate-800/70' : 'border-b border-slate-100';
                  return (
                    <tr key={emp.employeeId} className={`align-top ${rowBorder}`}>

                      {/* Code */}
                      <td className="px-3 py-3.5 font-mono text-xs opacity-70 whitespace-nowrap">
                        {emp.empCode}
                      </td>

                      {/* Name */}
                      <td className="px-3 py-3.5 font-semibold text-sm">
                        {emp.name}
                      </td>

                      {/* Department */}
                      <td className="px-3 py-3.5 text-xs opacity-75 max-w-[120px]">
                        <span className="line-clamp-2">{emp.department || '—'}</span>
                      </td>

                      {/* Role */}
                      <td className="px-3 py-3.5 text-xs opacity-75 max-w-[100px]">
                        <span className="line-clamp-2">{emp.role || '—'}</span>
                      </td>

                      {/* Check-In / Out */}
                      <td className="px-3 py-3.5">
                        {emp.checkInTime ? (
                          <div className="flex flex-col gap-1 font-mono text-xs">
                            <span className="inline-flex items-center gap-1 text-emerald-400">
                              <span className="font-bold">↑</span>
                              {emp.checkInTime.slice(0, 5)}
                            </span>
                            {emp.checkOutTime ? (
                              <span className="inline-flex items-center gap-1 text-cyan-400">
                                <span className="font-bold">↓</span>
                                {emp.checkOutTime.slice(0, 5)}
                              </span>
                            ) : (
                              <span className="text-[10px] opacity-40 italic">no checkout</span>
                            )}
                            {emp.gpsVerified && (
                              <span className="inline-flex items-center gap-0.5 text-[10px] text-emerald-500/70">
                                <ShieldCheck className="w-3 h-3" /> GPS
                              </span>
                            )}
                            {emp.source && emp.source !== 'ADMIN_TABLE' && emp.source !== 'GPS' && (
                              <span className="text-[10px] opacity-40">{emp.source}</span>
                            )}
                          </div>
                        ) : (
                          <span className="text-xs opacity-30">—</span>
                        )}
                      </td>

                      {/* Status & Remarks — fixed layout: buttons row + input below */}
                      <td className="px-3 py-3">
                        <div className="flex flex-col gap-2">

                          {/* Status pill buttons — fixed row, no wrap overflow */}
                          <div className="flex items-center gap-1.5 flex-wrap">
                            {STATUS_OPTIONS.map((opt) => {
                              const selected = emp.status === opt.key;
                              const activeClass  = dark ? opt.dark : opt.light;
                              const inactiveClass = dark
                                ? 'border-slate-700 bg-slate-900/50 text-slate-400 hover:border-slate-500 hover:text-slate-200'
                                : 'border-slate-200 bg-slate-50 text-slate-500 hover:bg-slate-100 hover:border-slate-300';
                              return (
                                <motion.button
                                  key={opt.key}
                                  whileTap={!isPastDate ? { scale: 0.93 } : undefined}
                                  type="button"
                                  disabled={isPastDate}
                                  onClick={() => setRowStatus(emp.employeeId, opt.key)}
                                  className={`px-2.5 py-1 rounded-full text-[11px] font-semibold border transition cursor-pointer disabled:cursor-not-allowed whitespace-nowrap ${
                                    selected ? activeClass : inactiveClass
                                  }`}
                                >
                                  {opt.label}
                                </motion.button>
                              );
                            })}
                          </div>

                          {/* Remark input — full width, below buttons */}
                          <input
                            type="text"
                            disabled={isPastDate}
                            value={emp.remarks || ''}
                            onChange={(e) => setRowRemark(emp.employeeId, e.target.value)}
                            placeholder="Add a remark (optional)…"
                            className={`w-full max-w-xs px-2.5 py-1.5 rounded-lg border text-xs outline-none focus:ring-1 focus:ring-cyan-500/40 transition disabled:opacity-40 disabled:cursor-not-allowed ${
                              dark
                                ? 'bg-slate-950 border-slate-700 text-slate-200 placeholder:text-slate-600'
                                : 'bg-white border-slate-300 text-slate-800 placeholder:text-slate-400'
                            }`}
                          />
                        </div>
                      </td>

                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
