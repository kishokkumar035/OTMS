import { useCallback, useEffect, useState } from 'react';
import { Download } from 'lucide-react';
import { apiFetch, getToken } from '../api/client';
import { useTheme } from '../context/ThemeContext';
import { useToast } from '../context/ToastContext';

const MONTHS = [
  'January', 'February', 'March', 'April', 'May', 'June',
  'July', 'August', 'September', 'October', 'November', 'December',
];

const BADGE = {
  present: 'bg-emerald-500/20 text-emerald-400 border-emerald-500/30',
  absent: 'bg-rose-500/20 text-rose-400 border-rose-500/30',
  permission: 'bg-amber-500/20 text-amber-400 border-amber-500/30',
  halfday: 'bg-indigo-500/20 text-indigo-400 border-indigo-500/30',
  late: 'bg-purple-500/20 text-purple-400 border-purple-500/30',
};

export default function TotalAttendancePage() {
  const now = new Date();
  const [year, setYear] = useState(now.getFullYear());
  const [month, setMonth] = useState(now.getMonth() + 1);
  const [employeeId, setEmployeeId] = useState('');
  const [employees, setEmployees] = useState([]);
  const [data, setData] = useState({ summary: [], details: [] });
  const [loading, setLoading] = useState(true);
  const { dark } = useTheme();
  const { showToast } = useToast();

  useEffect(() => {
    apiFetch('/api/employees').then(setEmployees).catch(() => {});
  }, []);

  const loadMonthly = useCallback(async () => {
    setLoading(true);
    try {
      const qs = new URLSearchParams({ year: String(year), month: String(month) });
      if (employeeId) qs.set('employeeId', employeeId);
      const res = await apiFetch(`/api/attendance/monthly?${qs.toString()}`);
      setData(res);
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  }, [year, month, employeeId, showToast]);

  useEffect(() => {
    loadMonthly();
  }, [loadMonthly]);

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  const selectCls = `mt-1 w-full px-3 py-2 rounded-xl border text-xs outline-none ${
    dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'
  }`;

  const years = [now.getFullYear(), now.getFullYear() - 1, now.getFullYear() - 2, now.getFullYear() - 3];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold">Total Attendance</h1>
          <p className="text-xs opacity-65 mt-0.5">
            Monthly employee attendance percentages and detailed daily ledger for {MONTHS[month - 1]} {year}.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            onClick={async () => {
              try {
                const res = await fetch(`/api/admin/emp-mgmt/exports/monthly-attendance-excel?year=${year}&month=${month}`, {
                  headers: { Authorization: `Bearer ${getToken()}` },
                });
                if (!res.ok) throw new Error('Monthly Excel export failed');
                const blob = await res.blob();
                const url = URL.createObjectURL(blob);
                const a = document.createElement('a');
                a.href = url;
                a.download = `otms_monthly_attendance_${year}_${month}.xlsx`;
                a.click();
                URL.revokeObjectURL(url);
                showToast('Monthly Attendance Excel exported.');
              } catch (err) { showToast(err.message, 'error'); }
            }}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold cursor-pointer"
          >
            <Download className="w-3.5 h-3.5" /> Monthly Excel
          </button>
          <button
            onClick={async () => {
              const start = `${year}-${String(month).padStart(2, '0')}-01`;
              const lastDay = new Date(year, month, 0).getDate();
              const end = `${year}-${String(month).padStart(2, '0')}-${String(lastDay).padStart(2, '0')}`;
              try {
                const res = await fetch(`/api/reports/export-pdf?startDate=${start}&endDate=${end}`, {
                  headers: { Authorization: `Bearer ${getToken()}` },
                });
                if (!res.ok) throw new Error('PDF export failed');
                const blob = await res.blob();
                const url = URL.createObjectURL(blob);
                const a = document.createElement('a');
                a.href = url;
                a.download = `attendance_summary_${year}_${month}.pdf`;
                a.click();
                URL.revokeObjectURL(url);
                showToast('Printable PDF exported.');
              } catch (err) { showToast(err.message, 'error'); }
            }}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold cursor-pointer"
          >
            <Download className="w-3.5 h-3.5" /> Printable PDF
          </button>
        </div>
      </div>

      {/* Filter */}
      <div className={`rounded-2xl border p-5 ${cardBase}`}>
        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div>
            <label className="text-xs opacity-75">Month</label>
            <select value={month} onChange={(e) => setMonth(Number(e.target.value))} className={selectCls}>
              {MONTHS.map((m, idx) => <option key={m} value={idx + 1}>{m}</option>)}
            </select>
          </div>
          <div>
            <label className="text-xs opacity-75">Year</label>
            <select value={year} onChange={(e) => setYear(Number(e.target.value))} className={selectCls}>
              {years.map((y) => <option key={y} value={y}>{y}</option>)}
            </select>
          </div>
          <div>
            <label className="text-xs opacity-75">Employee (Detailed History)</label>
            <select value={employeeId} onChange={(e) => setEmployeeId(e.target.value)} className={selectCls}>
              <option value="">All Employees</option>
              {employees.map((e) => <option key={e.id} value={e.id}>{e.name}</option>)}
            </select>
          </div>
        </div>
      </div>

      {/* Monthly Summary */}
      <div className={`rounded-2xl border p-5 ${cardBase}`}>
        <h3 className="text-base font-semibold mb-4">Monthly Summary (Per Employee)</h3>
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className={`text-xs ${dark ? 'bg-slate-800/70 text-slate-300' : 'bg-amber-50 text-slate-700'}`}>
                <th className="text-left px-3 py-3 rounded-l-xl">Employee</th>
                <th className="text-left px-3 py-3">Department</th>
                <th className="text-center px-3 py-3">Present</th>
                <th className="text-center px-3 py-3">Absent</th>
                <th className="text-center px-3 py-3">Half Day</th>
                <th className="text-center px-3 py-3">Total Counted</th>
                <th className="text-left px-3 py-3 rounded-r-xl">Attendance %</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr><td colSpan={7} className="py-8 text-center text-xs opacity-60">Calculating monthly summary...</td></tr>
              ) : (data.summary || []).length === 0 ? (
                <tr><td colSpan={7} className="py-8 text-center text-xs opacity-60">No attendance data for this month.</td></tr>
              ) : (
                data.summary.map((row) => (
                  <tr key={row.employeeId} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                    <td className="px-3 py-2.5 font-medium">{row.name}</td>
                    <td className="px-3 py-2.5 text-xs opacity-80">{row.department}</td>
                    <td className="px-3 py-2.5 text-center text-emerald-400 font-semibold">{row.presentDays}</td>
                    <td className="px-3 py-2.5 text-center text-rose-400 font-semibold">{row.absentDays}</td>
                    <td className="px-3 py-2.5 text-center text-indigo-400 font-semibold">{row.halfDays}</td>
                    <td className="px-3 py-2.5 text-center font-mono">{row.totalDays}</td>
                    <td className="px-3 py-2.5 w-44">
                      <div className="flex items-center gap-2">
                        <div className="flex-1 h-2 rounded-full bg-slate-700/40 overflow-hidden">
                          <div
                            className="h-full rounded-full bg-gradient-to-r from-cyan-400 to-emerald-400 transition-all duration-500"
                            style={{ width: `${Math.min(100, row.percentage)}%` }}
                          />
                        </div>
                        <span className="text-xs font-mono font-semibold w-12 text-right">{row.percentage}%</span>
                      </div>
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Detailed History */}
      <div className={`rounded-2xl border p-5 ${cardBase}`}>
        <h3 className="text-base font-semibold mb-4">Detailed History ({(data.details || []).length})</h3>
        <div className="overflow-y-auto max-h-96">
          <table className="w-full text-sm">
            <thead>
              <tr className={`text-xs ${dark ? 'bg-slate-800/70 text-slate-300' : 'bg-amber-50 text-slate-700'}`}>
                <th className="text-left px-3 py-2.5 rounded-l-xl">Date</th>
                <th className="text-left px-3 py-2.5">Employee</th>
                <th className="text-left px-3 py-2.5">Department</th>
                <th className="text-left px-3 py-2.5">Status</th>
                <th className="text-left px-3 py-2.5 rounded-r-xl">Remarks</th>
              </tr>
            </thead>
            <tbody>
              {(data.details || []).length === 0 ? (
                <tr><td colSpan={5} className="py-8 text-center text-xs opacity-60">No records for this month.</td></tr>
              ) : (
                data.details.map((d) => (
                  <tr key={d.id} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                    <td className="px-3 py-2 font-mono text-xs">{d.date}</td>
                    <td className="px-3 py-2 font-medium">{d.name}</td>
                    <td className="px-3 py-2 text-xs opacity-80">{d.department}</td>
                    <td className="px-3 py-2">
                      <span className={`px-2.5 py-0.5 rounded-full text-xs font-medium border capitalize ${BADGE[d.status] || ''}`}>
                        {d.status}
                      </span>
                    </td>
                    <td className="px-3 py-2 text-xs opacity-75">{d.remarks || '-'}</td>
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
