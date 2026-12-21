import { useCallback, useEffect, useState } from 'react';
import { FileSpreadsheet, Download, RotateCcw } from 'lucide-react';
import { apiFetch, getToken } from '../../api/client';
import { useTheme } from '../../context/ThemeContext';
import { useToast } from '../../context/ToastContext';

import { getTodayLocal } from '../../api/dateUtils';

export default function AdminAttendanceReportsPage() {
  const today = getTodayLocal();
  const firstOfMonth = `${today.slice(0, 8)}01`;

  const [startDate, setStartDate] = useState(firstOfMonth);
  const [endDate, setEndDate] = useState(today);
  const [employeeCode, setEmployeeCode] = useState('');
  const [department, setDepartment] = useState('');
  const [status, setStatus] = useState('');
  const [employees, setEmployees] = useState([]);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(true);
  const { dark } = useTheme();
  const { showToast } = useToast();

  useEffect(() => {
    apiFetch('/api/admin/emp-mgmt/employees').then((d) => setEmployees(Array.isArray(d) ? d : [])).catch(() => {});
  }, []);

  const departments = Array.from(new Set(employees.map((e) => e.department).filter(Boolean)));

  const loadReport = useCallback(async () => {
    setLoading(true);
    try {
      const qs = new URLSearchParams({ startDate, endDate });
      if (employeeCode) qs.set('employeeCode', employeeCode);
      if (department) qs.set('department', department);
      if (status) qs.set('status', status);
      const data = await apiFetch(`/api/admin/emp-mgmt/attendance?${qs.toString()}`);
      setRows(Array.isArray(data) ? data : []);
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  }, [startDate, endDate, employeeCode, department, status, showToast]);

  useEffect(() => {
    loadReport();
  }, [loadReport]);

  const downloadExport = async (path, filename) => {
    try {
      const res = await fetch(path, { headers: { Authorization: `Bearer ${getToken()}` } });
      if (!res.ok) throw new Error('Export failed');
      const blob = await res.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = filename;
      a.click();
      URL.revokeObjectURL(url);
      showToast(`Exported ${filename}`);
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const exportCsv = () => {
    const qs = new URLSearchParams({ startDate, endDate });
    if (employeeCode) qs.set('employeeCode', employeeCode);
    if (department) qs.set('department', department);
    if (status) qs.set('status', status);
    downloadExport(`/api/admin/emp-mgmt/reports/export-csv?${qs.toString()}`, `otms_gps_attendance_${startDate}_to_${endDate}.csv`);
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  const inputCls = `mt-1 w-full px-3 py-2 rounded-xl border text-xs outline-none ${
    dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'
  }`;

  const totalMinutes = rows.reduce((sum, r) => sum + (r.totalWorkingMinutes || 0), 0);
  const gpsVerifiedCount = rows.filter((r) => r.gpsVerified).length;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold flex items-center gap-2">
            <FileSpreadsheet className="w-6 h-6 text-cyan-400" />
            Portal Attendance &amp; GPS Reports
          </h1>
          <p className="text-xs opacity-65 mt-0.5">
            Detailed employee portal attendance report including GPS verification, workplace distance, and worked hours.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            onClick={exportCsv}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-emerald-500/40 text-emerald-400 text-xs font-semibold cursor-pointer"
          >
            <Download className="w-3.5 h-3.5" /> CSV
          </button>
          <button
            onClick={() => {
              const dt = new Date(startDate);
              downloadExport(
                `/api/admin/emp-mgmt/exports/monthly-attendance-excel?year=${dt.getFullYear()}&month=${dt.getMonth() + 1}`,
                `otms_monthly_attendance_${dt.getFullYear()}_${dt.getMonth() + 1}.xlsx`
              );
            }}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold cursor-pointer"
          >
            <Download className="w-3.5 h-3.5" /> Monthly Excel
          </button>
          <button
            onClick={() => downloadExport(`/api/admin/emp-mgmt/exports/late-overtime-excel?startDate=${startDate}&endDate=${endDate}`, `otms_late_overtime_${startDate}_to_${endDate}.xlsx`)}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-amber-600 hover:bg-amber-500 text-white text-xs font-semibold cursor-pointer"
          >
            <Download className="w-3.5 h-3.5" /> Late &amp; OT Excel
          </button>
          <button
            onClick={() => downloadExport(`/api/admin/emp-mgmt/exports/late-overtime-pdf?startDate=${startDate}&endDate=${endDate}`, `otms_late_overtime_${startDate}_to_${endDate}.pdf`)}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-amber-500/40 text-amber-400 text-xs font-semibold cursor-pointer"
          >
            <Download className="w-3.5 h-3.5" /> Late &amp; OT PDF
          </button>
          <button
            onClick={() => downloadExport(`/api/admin/emp-mgmt/exports/attendance-summary-pdf?startDate=${startDate}&endDate=${endDate}`, `otms_attendance_summary_${startDate}_to_${endDate}.pdf`)}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold cursor-pointer"
          >
            <Download className="w-3.5 h-3.5" /> Summary PDF
          </button>
          <button
            onClick={() => {
              const dt = new Date(startDate);
              downloadExport(
                `/api/admin/emp-mgmt/exports/salary-report-pdf?year=${dt.getFullYear()}&month=${dt.getMonth() + 1}`,
                `otms_salary_report_${dt.getFullYear()}_${dt.getMonth() + 1}.pdf`
              );
            }}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-indigo-600 hover:bg-indigo-500 text-white text-xs font-semibold cursor-pointer"
          >
            <Download className="w-3.5 h-3.5" /> Salary PDF
          </button>
        </div>
      </div>

      <div className={`rounded-2xl border p-5 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-6 gap-3 items-end ${cardBase}`}>
        <div>
          <label className="text-xs opacity-75">From Date</label>
          <input type="date" value={startDate} onChange={(e) => setStartDate(e.target.value)} className={inputCls} />
        </div>
        <div>
          <label className="text-xs opacity-75">To Date</label>
          <input type="date" value={endDate} onChange={(e) => setEndDate(e.target.value)} className={inputCls} />
        </div>
        <div>
          <label className="text-xs opacity-75">Employee ID</label>
          <input value={employeeCode} onChange={(e) => setEmployeeCode(e.target.value)} placeholder="EMP-00001" className={inputCls} />
        </div>
        <div>
          <label className="text-xs opacity-75">Department</label>
          <select value={department} onChange={(e) => setDepartment(e.target.value)} className={inputCls}>
            <option value="">All</option>
            {departments.map((d) => <option key={d} value={d}>{d}</option>)}
          </select>
        </div>
        <div>
          <label className="text-xs opacity-75">Status</label>
          <select value={status} onChange={(e) => setStatus(e.target.value)} className={inputCls}>
            <option value="">All</option>
            <option value="present">Present</option>
            <option value="late">Late</option>
            <option value="halfday">Half Day</option>
            <option value="absent">Absent</option>
          </select>
        </div>
        <button
          onClick={() => { setStartDate(firstOfMonth); setEndDate(today); setEmployeeCode(''); setDepartment(''); setStatus(''); }}
          className="inline-flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl border border-slate-500/30 text-xs cursor-pointer"
        >
          <RotateCcw className="w-3.5 h-3.5" /> Reset
        </button>
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
        <div className={`rounded-2xl border p-4 ${cardBase}`}>
          <div className="text-xs opacity-65">Total Records</div>
          <div className="text-2xl font-bold mt-1">{rows.length}</div>
        </div>
        <div className={`rounded-2xl border p-4 ${cardBase}`}>
          <div className="text-xs opacity-65">GPS Verified Entries</div>
          <div className="text-2xl font-bold mt-1 text-emerald-400">{gpsVerifiedCount}</div>
        </div>
        <div className={`rounded-2xl border p-4 ${cardBase}`}>
          <div className="text-xs opacity-65">Total Logged Working Time</div>
          <div className="text-2xl font-bold mt-1 text-cyan-400">
            {Math.floor(totalMinutes / 60)}h {totalMinutes % 60}m
          </div>
        </div>
      </div>

      <div className={`rounded-2xl border p-5 ${cardBase}`}>
        <div className="overflow-x-auto">
          <table className="w-full text-xs">
            <thead>
              <tr className={dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-700'}>
                <th className="text-left px-3 py-3 rounded-l-xl">Date</th>
                <th className="text-left px-3 py-3">Employee</th>
                <th className="text-left px-3 py-3">Workplace</th>
                <th className="text-left px-3 py-3">Check-In</th>
                <th className="text-left px-3 py-3">Check-Out</th>
                <th className="text-left px-3 py-3">Worked</th>
                <th className="text-left px-3 py-3">Status</th>
                <th className="text-left px-3 py-3 rounded-r-xl">Verification</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr><td colSpan={8} className="py-8 text-center opacity-60">Loading report...</td></tr>
              ) : rows.length === 0 ? (
                <tr><td colSpan={8} className="py-8 text-center opacity-60">No matching records.</td></tr>
              ) : (
                rows.map((r) => (
                  <tr key={r.id} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                    <td className="px-3 py-2.5 font-mono">{r.attendanceDate}</td>
                    <td className="px-3 py-2.5">
                      <span className="font-semibold">{r.employeeName}</span>
                      <span className="block font-mono text-[11px] opacity-65">{r.subjectId}</span>
                    </td>
                    <td className="px-3 py-2.5">{r.workplaceName || '—'}</td>
                    <td className="px-3 py-2.5 font-mono">{r.checkInTime ? new Date(r.checkInTime).toLocaleTimeString() : '—'}</td>
                    <td className="px-3 py-2.5 font-mono">{r.checkOutTime ? new Date(r.checkOutTime).toLocaleTimeString() : '—'}</td>
                    <td className="px-3 py-2.5 font-mono">
                      {r.totalWorkingMinutes ? `${Math.floor(r.totalWorkingMinutes / 60)}h ${r.totalWorkingMinutes % 60}m` : '—'}
                    </td>
                    <td className="px-3 py-2.5 capitalize">{r.status}</td>
                    <td className="px-3 py-2.5">{r.verificationStatus}</td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>
    </div>
  );
}
