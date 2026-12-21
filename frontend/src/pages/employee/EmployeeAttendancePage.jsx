import { useCallback, useEffect, useState } from 'react';
import { MapPin, Calendar, ShieldCheck, AlertTriangle, LogIn, LogOut, Loader2 } from 'lucide-react';
import { empApiFetch } from '../../api/client';
import { useTheme } from '../../context/ThemeContext';
import { useToast } from '../../context/ToastContext';

export default function EmployeeAttendancePage() {
  const now = new Date();
  const [viewMode, setViewMode] = useState('monthly'); // daily | monthly
  const [year, setYear] = useState(now.getFullYear());
  const [month, setMonth] = useState(now.getMonth() + 1);
  const [selectedDay, setSelectedDay] = useState(now.toISOString().slice(0, 10));
  const [historyData, setHistoryData] = useState({ records: [], summary: {} });
  const [todayRecord, setTodayRecord] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState('');
  const { dark } = useTheme();
  const { showToast } = useToast();

  const loadAttendance = useCallback(async () => {
    setLoading(true);
    try {
      const qs = viewMode === 'monthly'
        ? new URLSearchParams({ year: String(year), month: String(month) })
        : new URLSearchParams({ startDate: selectedDay, endDate: selectedDay });
      const [hist, todayRes] = await Promise.all([
        empApiFetch(`/api/employee/attendance/history?${qs.toString()}`),
        empApiFetch('/api/employee/attendance/today'),
      ]);
      setHistoryData(hist || { records: [], summary: {} });
      setTodayRecord(todayRes?.record || null);
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  }, [viewMode, year, month, selectedDay, showToast]);

  useEffect(() => {
    loadAttendance();
  }, [loadAttendance]);

  const markGpsCheckIn = () => {
    if (!navigator.geolocation) {
      showToast('GPS geolocation is not supported by this browser.', 'error');
      return;
    }
    setBusy('check-in');
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        try {
          const res = await empApiFetch('/api/employee/attendance/check-in', {
            method: 'POST',
            body: JSON.stringify({
              latitude: pos.coords.latitude,
              longitude: pos.coords.longitude,
              accuracyMeters: Math.max(1, pos.coords.accuracy || 15),
            }),
          });
          showToast(res.message || 'Attendance marked successfully!');
          await loadAttendance();
        } catch (err) {
          showToast(err.message, 'error');
        } finally {
          setBusy('');
        }
      },
      (err) => {
        setBusy('');
        showToast(
          err.code === 1
            ? 'GPS permission denied. Allow location access in your browser to mark attendance.'
            : 'Unable to read GPS signal. Please retry.',
          'error'
        );
      },
      { enableHighAccuracy: true, timeout: 12000, maximumAge: 0 }
    );
  };

  const markCommonCheckOut = async () => {
    setBusy('check-out');
    try {
      const res = await empApiFetch('/api/employee/attendance/check-out', {
        method: 'POST',
        body: JSON.stringify({}),
      });
      showToast(res.message || 'Check-out recorded successfully!');
      await loadAttendance();
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setBusy('');
    }
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  const summary = historyData.summary || {};
  const records = historyData.records || [];

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold flex items-center gap-2">
            <MapPin className="w-6 h-6 text-emerald-400" />
            My Attendance
          </h1>
          <p className="text-xs opacity-65 mt-0.5">
            GPS check-in/out and your personal attendance ledger.
          </p>
        </div>
        <div className="flex gap-2.5">
          <button
            disabled={Boolean(busy) || Boolean(todayRecord?.checkInTime)}
            onClick={markGpsCheckIn}
            className="inline-flex items-center gap-1.5 px-4 py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold cursor-pointer disabled:opacity-40"
          >
            {busy === 'check-in' ? <Loader2 className="w-4 h-4 animate-spin" /> : <LogIn className="w-4 h-4" />}
            GPS CHECK-IN
          </button>
          <button
            disabled={Boolean(busy) || !todayRecord?.checkInTime || Boolean(todayRecord?.checkOutTime)}
            onClick={markCommonCheckOut}
            className="inline-flex items-center gap-1.5 px-4 py-2.5 rounded-xl bg-blue-600 hover:bg-blue-500 text-white text-xs font-semibold cursor-pointer disabled:opacity-40"
          >
            {busy === 'check-out' ? <Loader2 className="w-4 h-4 animate-spin" /> : <LogOut className="w-4 h-4" />}
            CHECK-OUT
          </button>
        </div>
      </div>

      {/* View Filter */}
      <div className={`rounded-2xl border p-4 flex flex-wrap items-center gap-3 ${cardBase}`}>
        <div className="inline-flex rounded-xl border border-slate-500/25 p-1">
          <button
            onClick={() => setViewMode('monthly')}
            className={`px-3 py-1.5 rounded-lg text-xs font-medium cursor-pointer ${viewMode === 'monthly' ? 'bg-emerald-600 text-white' : ''}`}
          >
            Monthly View
          </button>
          <button
            onClick={() => setViewMode('daily')}
            className={`px-3 py-1.5 rounded-lg text-xs font-medium cursor-pointer ${viewMode === 'daily' ? 'bg-emerald-600 text-white' : ''}`}
          >
            Daily View
          </button>
        </div>

        {viewMode === 'monthly' ? (
          <>
            <select
              value={month}
              onChange={(e) => setMonth(Number(e.target.value))}
              className={`px-3 py-2 rounded-xl border text-xs ${dark ? 'bg-slate-950 border-slate-700' : 'bg-white border-slate-300'}`}
            >
              {Array.from({ length: 12 }, (_, i) => (
                <option key={i + 1} value={i + 1}>{new Date(2026, i, 1).toLocaleString('default', { month: 'long' })}</option>
              ))}
            </select>
            <select
              value={year}
              onChange={(e) => setYear(Number(e.target.value))}
              className={`px-3 py-2 rounded-xl border text-xs ${dark ? 'bg-slate-950 border-slate-700' : 'bg-white border-slate-300'}`}
            >
              {[now.getFullYear(), now.getFullYear() - 1].map((y) => <option key={y} value={y}>{y}</option>)}
            </select>
          </>
        ) : (
          <div className="flex items-center gap-2">
            <Calendar className="w-4 h-4 text-emerald-400" />
            <input
              type="date"
              value={selectedDay}
              onChange={(e) => setSelectedDay(e.target.value)}
              className={`px-3 py-2 rounded-xl border text-xs ${dark ? 'bg-slate-950 border-slate-700' : 'bg-white border-slate-300'}`}
            />
          </div>
        )}
      </div>

      {/* Summary */}
      <div className="grid grid-cols-2 sm:grid-cols-4 gap-4">
        <div className={`rounded-2xl border p-4 ${cardBase}`}>
          <div className="text-xs opacity-65">Present Days</div>
          <div className="text-2xl font-bold mt-1 text-emerald-400">{summary.presentDays ?? 0}</div>
        </div>
        <div className={`rounded-2xl border p-4 ${cardBase}`}>
          <div className="text-xs opacity-65">Absent Days</div>
          <div className="text-2xl font-bold mt-1 text-rose-400">{summary.absentDays ?? 0}</div>
        </div>
        <div className={`rounded-2xl border p-4 ${cardBase}`}>
          <div className="text-xs opacity-65">GPS Verified</div>
          <div className="text-2xl font-bold mt-1 text-cyan-400">{summary.gpsVerifiedCount ?? 0}</div>
        </div>
        <div className={`rounded-2xl border p-4 ${cardBase}`}>
          <div className="text-xs opacity-65">Worked Hours</div>
          <div className="text-2xl font-bold mt-1">
            {Math.floor((summary.totalWorkingMinutes || 0) / 60)}h {(summary.totalWorkingMinutes || 0) % 60}m
          </div>
        </div>
      </div>

      {/* Table */}
      <div className={`rounded-2xl border p-5 ${cardBase}`}>
        <div className="overflow-x-auto">
          <table className="w-full text-xs">
            <thead>
              <tr className={dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-700'}>
                <th className="text-left px-3 py-3 rounded-l-xl">Date</th>
                <th className="text-left px-3 py-3">Check-In</th>
                <th className="text-left px-3 py-3">Check-Out</th>
                <th className="text-left px-3 py-3">Total Hours</th>
                <th className="text-left px-3 py-3">Status</th>
                <th className="text-left px-3 py-3 rounded-r-xl">GPS Verification</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr><td colSpan={6} className="py-8 text-center opacity-60">Loading attendance history...</td></tr>
              ) : records.length === 0 ? (
                <tr><td colSpan={6} className="py-8 text-center opacity-60">No attendance records for this period.</td></tr>
              ) : (
                records.map((r) => (
                  <tr key={r.id} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                    <td className="px-3 py-3 font-mono">{r.attendanceDate}</td>
                    <td className="px-3 py-3 font-mono">{r.checkInTime ? new Date(r.checkInTime).toLocaleTimeString() : '—'}</td>
                    <td className="px-3 py-3 font-mono">{r.checkOutTime ? new Date(r.checkOutTime).toLocaleTimeString() : '—'}</td>
                    <td className="px-3 py-3 font-mono">
                      {r.totalWorkingMinutes ? `${Math.floor(r.totalWorkingMinutes / 60)}h ${r.totalWorkingMinutes % 60}m` : '—'}
                    </td>
                    <td className="px-3 py-3 capitalize font-medium">
                      {r.status}
                      {r.shiftName ? <span className="block text-[10px] opacity-60">{r.shiftName}</span> : null}
                    </td>
                    <td className="px-3 py-3">
                      {r.gpsVerified ? (
                        <span className="inline-flex items-center gap-1 text-emerald-400">
                          <ShieldCheck className="w-3.5 h-3.5" />
                          GPS {r.checkInDistanceMeters != null ? `(${r.checkInDistanceMeters.toFixed(1)}m)` : ''}
                        </span>
                      ) : r.source === 'QR' ? (
                        <span className="inline-flex items-center gap-1 text-cyan-400">
                          <ShieldCheck className="w-3.5 h-3.5" /> Company QR
                        </span>
                      ) : (
                        <span className="inline-flex items-center gap-1 text-amber-400">
                          <AlertTriangle className="w-3.5 h-3.5" /> {r.verificationStatus}
                        </span>
                      )}
                    </td>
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
