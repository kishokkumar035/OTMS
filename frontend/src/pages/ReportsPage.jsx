import { useCallback, useEffect, useState } from 'react';
import { Download, Filter, RotateCcw } from 'lucide-react';
import { apiFetch, getToken } from '../api/client';
import { useTheme } from '../context/ThemeContext';
import { useToast } from '../context/ToastContext';
import { getTodayLocal, getFirstOfMonthLocal } from '../api/dateUtils';

const STATUS_BADGE = {
  present: 'bg-emerald-500/15 text-emerald-400 border-emerald-500/30',
  absent: 'bg-rose-500/15 text-rose-400 border-rose-500/30',
  permission: 'bg-amber-500/15 text-amber-400 border-amber-500/30',
  halfday: 'bg-indigo-500/15 text-indigo-400 border-indigo-500/30',
  late: 'bg-purple-500/15 text-purple-400 border-purple-500/30',
};

export default function ReportsPage() {
  const today = getTodayLocal();
  const firstOfMonth = getFirstOfMonthLocal();

  const [startDate, setStartDate] = useState(firstOfMonth);
  const [endDate, setEndDate] = useState(today);
  const [employeeId, setEmployeeId] = useState('');
  const [department, setDepartment] = useState('');
  const [employees, setEmployees] = useState([]);
  const [rows, setRows] = useState([]);
  const [loading, setLoading] = useState(true);
  const { dark } = useTheme();
  const { showToast } = useToast();

  useEffect(() => {
    apiFetch('/api/employees').then(setEmployees).catch(() => {});
  }, []);

  const departments = Array.from(new Set(employees.map((e) => e.department).filter(Boolean)));

  const loadReports = useCallback(async () => {
    setLoading(true);
    try {
      const qs = new URLSearchParams({ startDate, endDate });
      if (employeeId) qs.set('employeeId', employeeId);
      if (department) qs.set('department', department);
      const data = await apiFetch(`/api/reports?${qs.toString()}`);
      setRows(data);
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  }, [startDate, endDate, employeeId, department, showToast]);

  useEffect(() => {
    loadReports();
  }, [loadReports]);

  const handleExportFile = async (format) => {
    try {
      const qs = new URLSearchParams({ startDate, endDate });
      if (employeeId) qs.set('employeeId', employeeId);
      if (department) qs.set('department', department);
      const ext = format === 'excel' ? 'xlsx' : format === 'pdf' ? 'pdf' : 'csv';
      const ep = format === 'excel' ? 'export-excel' : format === 'pdf' ? 'export-pdf' : 'export-csv';
      const res = await fetch(`/api/reports/${ep}?${qs.toString()}`, {
        headers: { Authorization: `Bearer ${getToken()}` },
      });
      if (!res.ok) throw new Error(`${format.toUpperCase()} export failed`);
      const blob = await res.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = `attendance_report_${startDate}_to_${endDate}.${ext}`;
      a.click();
      URL.revokeObjectURL(url);
      showToast(`${format.toUpperCase()} report exported`);
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const resetFilters = () => {
    setStartDate(firstOfMonth);
    setEndDate(today);
    setEmployeeId('');
    setDepartment('');
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  const inputCls = `mt-1 w-full px-3 py-2 rounded-xl border text-xs outline-none ${
    dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'
  }`;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold">Attendance Reports</h1>
          <p className="text-xs opacity-65 mt-0.5">Filter records by date range, employee, or department and export to CSV.</p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            onClick={() => handleExportFile('csv')}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border border-emerald-500/40 text-emerald-400 hover:bg-emerald-500/10 text-xs font-semibold cursor-pointer"
          >
            <Download className="w-3.5 h-3.5" /> CSV
          </button>
          <button
            onClick={() => handleExportFile('excel')}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-gradient-to-r from-emerald-500 to-teal-600 text-white text-xs font-semibold shadow-lg shadow-emerald-500/20 cursor-pointer"
          >
            <Download className="w-3.5 h-3.5" /> Export Excel
          </button>
          <button
            onClick={() => handleExportFile('pdf')}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-gradient-to-r from-cyan-500 to-blue-600 text-white text-xs font-semibold shadow-lg shadow-cyan-500/20 cursor-pointer"
          >
            <Download className="w-3.5 h-3.5" /> Printable PDF
          </button>
        </div>
      </div>

      <div className={`rounded-2xl border p-5 ${cardBase}`}>
        <div className="flex items-center gap-2 text-sm font-semibold mb-4">
          <Filter className="w-4 h-4 text-cyan-400" />
          Filter Criteria
        </div>
        <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-5 gap-3 items-end">
          <div>
            <label className="text-xs opacity-75">From Date</label>
            <input type="date" value={startDate} onChange={(e) => setStartDate(e.target.value)} className={inputCls} />
          </div>
          <div>
            <label className="text-xs opacity-75">To Date</label>
            <input type="date" value={endDate} onChange={(e) => setEndDate(e.target.value)} className={inputCls} />
          </div>
          <div>
            <label className="text-xs opacity-75">Employee</label>
            <select value={employeeId} onChange={(e) => setEmployeeId(e.target.value)} className={inputCls}>
              <option value="">All Employees</option>
              {employees.map((e) => <option key={e.id} value={e.id}>{e.name}</option>)}
            </select>
          </div>
          <div>
            <label className="text-xs opacity-75">Department</label>
            <select value={department} onChange={(e) => setDepartment(e.target.value)} className={inputCls}>
              <option value="">All Departments</option>
              {departments.map((d) => <option key={d} value={d}>{d}</option>)}
            </select>
          </div>
          <button
            onClick={resetFilters}
            className="inline-flex items-center justify-center gap-1.5 px-3 py-2 rounded-xl border border-slate-500/30 text-xs hover:bg-white/5 cursor-pointer"
          >
            <RotateCcw className="w-3.5 h-3.5" /> Reset
          </button>
        </div>
      </div>

      <div className={`rounded-2xl border p-5 ${cardBase}`}>
        <div className="flex items-center justify-between mb-4">
          <h3 className="text-base font-semibold">Attendance Records</h3>
          <span className="text-xs opacity-65">{rows.length} record(s) found</span>
        </div>
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className={`text-xs ${dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-700'}`}>
                <th className="text-left px-3 py-3 rounded-l-xl">Date</th>
                <th className="text-left px-3 py-3">Employee</th>
                <th className="text-left px-3 py-3">Department</th>
                <th className="text-left px-3 py-3">Role</th>
                <th className="text-left px-3 py-3">Status</th>
                <th className="text-left px-3 py-3 rounded-r-xl">Remarks</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr><td colSpan={6} className="py-8 text-center text-xs opacity-60">Loading report...</td></tr>
              ) : rows.length === 0 ? (
                <tr><td colSpan={6} className="py-8 text-center text-xs opacity-60">No attendance records found for this filter.</td></tr>
              ) : (
                rows.map((r) => (
                  <tr key={r.id} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                    <td className="px-3 py-2.5 font-mono text-xs">{r.date}</td>
                    <td className="px-3 py-2.5 font-medium">{r.name}</td>
                    <td className="px-3 py-2.5 text-xs opacity-80">{r.department}</td>
                    <td className="px-3 py-2.5 text-xs opacity-80">{r.role}</td>
                    <td className="px-3 py-2.5">
                      <span className={`px-2.5 py-0.5 rounded-full text-xs font-medium border capitalize ${STATUS_BADGE[r.status] || ''}`}>
                        {r.status}
                      </span>
                    </td>
                    <td className="px-3 py-2.5 text-xs opacity-75">{r.remarks || '-'}</td>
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
