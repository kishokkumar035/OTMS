import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import {
  MapPin, LogIn, LogOut, CalendarCheck, Clock, CheckCircle2,
  XCircle, CalendarOff, Hourglass, AlertTriangle, Loader2, ShieldCheck,
  WifiOff, Bell, Smartphone, CalendarClock,
} from 'lucide-react';
import { empApiFetch } from '../../api/client';
import { useTheme } from '../../context/ThemeContext';
import { useToast } from '../../context/ToastContext';

export default function EmployeeDashboardPage() {
  const [dashboard, setDashboard] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busyAction, setBusyAction] = useState('');
  const [gpsError, setGpsError] = useState('');
  const [gpsBlocked, setGpsBlocked] = useState(false);
  const [liveAccuracy, setLiveAccuracy] = useState(null);
  const [lastGeoInfo, setLastGeoInfo] = useState(null);
  const { dark } = useTheme();
  const { showToast } = useToast();

  useEffect(() => {
    if (!navigator.permissions) return;
    navigator.permissions.query({ name: 'geolocation' }).then((status) => {
      setGpsBlocked(status.state === 'denied');
      status.onchange = () => setGpsBlocked(status.state === 'denied');
      if (status.state === 'granted') {
        navigator.geolocation.getCurrentPosition(
          (pos) => setLiveAccuracy(Math.round(pos.coords.accuracy)),
          () => {},
          { enableHighAccuracy: true, timeout: 8000, maximumAge: 30000 }
        );
      }
    }).catch(() => {});
  }, []);

  const loadDashboard = useCallback(async () => {
    setLoading(true);
    try {
      const res = await empApiFetch('/api/employee/me/dashboard');
      setDashboard(res);
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  }, [showToast]);

  useEffect(() => {
    loadDashboard();
  }, [loadDashboard]);

  const handleGpsCheckIn = () => {
    setGpsError('');
    if (!navigator.geolocation) {
      const msg = 'Your browser does not support GPS geolocation. Please use a modern HTTPS browser.';
      setGpsError(msg);
      showToast(msg, 'error');
      return;
    }

    setBusyAction('check-in');
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        const accuracy = Math.max(1, pos.coords.accuracy || 15);
        setLiveAccuracy(Math.round(accuracy));
        const coords = {
          latitude: pos.coords.latitude,
          longitude: pos.coords.longitude,
          accuracyMeters: accuracy,
        };
        setLastGeoInfo({ ...coords, timestamp: new Date().toLocaleTimeString() });
        try {
          const res = await empApiFetch('/api/employee/attendance/check-in', {
            method: 'POST',
            body: JSON.stringify(coords),
          });
          setGpsError('');
          showToast(res.message || 'GPS Check-In recorded!');
          await loadDashboard();
        } catch (err) {
          setGpsError(err.message);
          showToast(err.message, 'error');
        } finally {
          setBusyAction('');
        }
      },
      (err) => {
        setBusyAction('');
        let msg = 'Could not get your location. Please try again.';
        if (err.code === 1) {
          msg = 'GPS permission denied. Allow location access in your browser settings and refresh.';
          setGpsBlocked(true);
        } else if (err.code === 2) {
          msg = 'GPS unavailable. Move near a window or outdoors and retry.';
        } else if (err.code === 3) {
          msg = 'GPS timed out. Enable High-Accuracy Location and retry.';
        }
        setGpsError(msg);
        showToast(msg, 'error');
      },
      { enableHighAccuracy: true, timeout: 15000, maximumAge: 0 }
    );
  };

  // Common Check-Out: no GPS verification or QR scanning required
  const handleCommonCheckOut = async () => {
    setBusyAction('check-out');
    setGpsError('');
    try {
      const res = await empApiFetch('/api/employee/attendance/check-out', {
        method: 'POST',
        body: JSON.stringify({}),
      });
      showToast(res.message || 'Check-out recorded successfully!');
      await loadDashboard();
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setBusyAction('');
    }
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  if (loading) {
    return (
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4 animate-pulse">
        {[1, 2, 3, 4, 5, 6, 7].map((i) => (
          <div key={i} className={`h-28 rounded-2xl border ${cardBase}`} />
        ))}
      </div>
    );
  }

  const emp = dashboard?.employee;
  const cards = dashboard?.cards || {};
  const todayAtt = dashboard?.todayAttendance;
  const workplace = emp?.assignedWorkplace;
  const shiftInfo = dashboard?.shiftInfo || {};
  const shift = shiftInfo?.shift;
  const upcomingReminders = shiftInfo?.upcomingReminders || [];
  const recentNotifications = dashboard?.recentNotifications || [];

  const formatTime = (iso) => (iso ? new Date(iso).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }) : '—');

  const statCards = [
    { label: "Today's Attendance", value: cards.todayStatus === 'NOT_MARKED' ? 'Not Marked' : cards.todayStatus, icon: CalendarCheck, color: 'text-emerald-400' },
    { label: 'Check-In Time', value: formatTime(cards.checkInTime), icon: Clock, color: 'text-cyan-400' },
    { label: 'Check-Out Time', value: formatTime(cards.checkOutTime), icon: Clock, color: 'text-indigo-400' },
    { label: 'Total Present Days', value: cards.totalPresentDays ?? 0, icon: CheckCircle2, color: 'text-emerald-400' },
    { label: 'Total Absent Days', value: cards.totalAbsentDays ?? 0, icon: XCircle, color: 'text-rose-400' },
    { label: 'Approved Leaves', value: cards.approvedLeaves ?? 0, icon: CalendarOff, color: 'text-teal-400' },
    { label: 'Pending Leave Requests', value: cards.pendingLeaveRequests ?? 0, icon: Hourglass, color: 'text-amber-400' },
  ];

  return (
    <div className="space-y-6">
      {/* Welcome Banner + GPS Check-In & Common Check-Out */}
      <div className={`rounded-3xl border p-6 md:p-7 ${
        dark
          ? 'bg-gradient-to-br from-slate-900 via-slate-900 to-emerald-950/60 border-slate-800'
          : 'bg-gradient-to-br from-slate-900 via-slate-900 to-teal-950 border-slate-800 text-white'
      }`}>
        <div className="flex flex-col lg:flex-row lg:items-center justify-between gap-6">
          <div className="space-y-2">
            <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-emerald-500/15 border border-emerald-400/30 text-emerald-300 text-xs font-medium">
              <ShieldCheck className="w-3.5 h-3.5" />
              {dashboard?.today} • Status: <span className="uppercase font-bold">{cards.todayStatus?.replace('_', ' ')}</span>
              {todayAtt?.source && (
                <span className="ml-1 px-2 py-0.5 rounded-full bg-cyan-500/20 text-cyan-200 text-[10px]">
                  via {todayAtt.source}
                </span>
              )}
            </div>
            <h1 className="text-2xl md:text-3xl font-bold text-white">
              Welcome, {emp?.fullName}
            </h1>
            <div className="flex flex-wrap gap-x-5 gap-y-1 text-xs text-slate-300">
              <span>ID: <strong className="font-mono text-emerald-300">{emp?.employeeCode}</strong></span>
              <span>Department: <strong>{emp?.department || '—'}</strong></span>
              <span>Designation: <strong>{emp?.designation || '—'}</strong></span>
              <span>Company: <strong>{emp?.companyName || emp?.tenantId}</strong></span>
            </div>
            <div className="flex items-center gap-2 text-xs text-cyan-300 pt-1">
              <MapPin className="w-4 h-4 shrink-0" />
              {workplace ? (
                <span>Assigned Workplace: <strong>{workplace.name}</strong> ({workplace.radiusMeters}m geofence)</span>
              ) : (
                <span className="text-amber-300">No workplace location assigned yet. Contact Admin.</span>
              )}
            </div>
            {liveAccuracy !== null && (
              <div className="flex items-center gap-2 text-xs pt-0.5">
                <span className={`w-2 h-2 rounded-full shrink-0 ${
                  liveAccuracy <= 50 ? 'bg-emerald-400' : liveAccuracy <= 150 ? 'bg-amber-400' : 'bg-rose-400'
                }`} />
                <span className={liveAccuracy <= 50 ? 'text-emerald-300' : liveAccuracy <= 150 ? 'text-amber-300' : 'text-rose-300'}>
                  Device GPS accuracy: ±{liveAccuracy}m
                </span>
              </div>
            )}
            <div className="flex items-center gap-2 text-[11px] text-slate-400 pt-1">
              <Smartphone className="w-3.5 h-3.5 text-emerald-400 shrink-0" />
              <span>Dynamic Company QR Check-In is available via the OTMS Mobile App. Common Check-Out works directly below.</span>
            </div>
          </div>

          <div className="flex flex-col sm:flex-row gap-3 shrink-0">
            {gpsBlocked && !todayAtt?.checkInTime && (
              <div className="flex items-start gap-2.5 p-3 rounded-2xl bg-amber-500/15 border border-amber-500/40 text-amber-200 text-xs mb-2 sm:mb-0 max-w-xs">
                <WifiOff className="w-4 h-4 text-amber-400 shrink-0 mt-0.5" />
                <span>GPS is blocked in browser settings. Enable Location to use GPS Check-In.</span>
              </div>
            )}
            <button
              disabled={Boolean(busyAction) || Boolean(todayAtt?.checkInTime) || !workplace || gpsBlocked}
              onClick={handleGpsCheckIn}
              className="inline-flex items-center justify-center gap-2 px-6 py-3.5 rounded-2xl bg-gradient-to-r from-emerald-500 to-teal-500 hover:from-emerald-400 hover:to-teal-400 text-slate-950 font-bold text-xs shadow-lg shadow-emerald-500/25 transition cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed"
            >
              {busyAction === 'check-in' ? <Loader2 className="w-4 h-4 animate-spin" /> : <LogIn className="w-4 h-4" />}
              GPS CHECK-IN
            </button>
            <button
              disabled={Boolean(busyAction) || !todayAtt?.checkInTime || Boolean(todayAtt?.checkOutTime)}
              onClick={handleCommonCheckOut}
              className="inline-flex items-center justify-center gap-2 px-6 py-3.5 rounded-2xl bg-gradient-to-r from-cyan-500 to-blue-600 hover:from-cyan-400 hover:to-blue-500 text-white font-bold text-xs shadow-lg shadow-cyan-500/25 transition cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed"
            >
              {busyAction === 'check-out' ? <Loader2 className="w-4 h-4 animate-spin" /> : <LogOut className="w-4 h-4" />}
              CHECK-OUT
            </button>
          </div>
        </div>

        {gpsError && (
          <div className="mt-4 p-3.5 rounded-2xl bg-rose-500/15 border border-rose-500/40 text-rose-200 text-xs flex items-start gap-2.5">
            <AlertTriangle className="w-5 h-5 text-rose-400 shrink-0 mt-0.5" />
            <div className="flex-1">
              <p className="font-semibold text-rose-300 mb-0.5">GPS / Location Error</p>
              <p>{gpsError}</p>
            </div>
            <button onClick={() => setGpsError('')} className="px-2.5 py-1 rounded-lg border border-rose-500/30 text-rose-300 text-xs cursor-pointer">
              Dismiss
            </button>
          </div>
        )}

        {lastGeoInfo && (
          <div className="mt-3 text-[11px] text-slate-400 font-mono">
            Last GPS reading at {lastGeoInfo.timestamp}: accuracy ±{Math.round(lastGeoInfo.accuracyMeters)}m
          </div>
        )}
      </div>

      {/* 7 Dashboard Cards */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        {statCards.map((c) => {
          const Icon = c.icon;
          return (
            <div key={c.label} className={`rounded-2xl border p-5 ${cardBase}`}>
              <div className="flex items-center justify-between">
                <span className="text-xs opacity-65 font-medium">{c.label}</span>
                <Icon className={`w-4 h-4 ${c.color}`} />
              </div>
              <div className="text-2xl font-bold mt-2 capitalize">{c.value}</div>
            </div>
          );
        })}
      </div>

      {/* Shift Schedule + Upcoming Reminders & Notification History */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-6">
        {/* Current Shift & Upcoming Reminders */}
        <div className={`rounded-2xl border p-5 space-y-4 ${cardBase}`}>
          <div className="flex items-center justify-between">
            <h3 className="text-base font-semibold flex items-center gap-2">
              <CalendarClock className="w-4 h-4 text-emerald-400" />
              My Shift &amp; Upcoming Reminders
            </h3>
            <span className="text-[11px] font-mono opacity-65">{shiftInfo?.timezone || 'Asia/Kolkata'}</span>
          </div>

          {shift ? (
            <div className={`rounded-xl border p-4 ${dark ? 'bg-slate-950/60 border-slate-800' : 'bg-slate-50 border-slate-200'}`}>
              <div className="flex items-center justify-between">
                <div>
                  <div className="text-sm font-bold text-emerald-400">{shift.name} Shift</div>
                  <div className="text-xs font-mono mt-0.5">
                    {shift.startTime} — {shift.endTime} {shift.overnight ? '(Overnight)' : ''}
                  </div>
                </div>
                <span className={`text-[10px] px-2.5 py-1 rounded-full font-semibold ${
                  shiftInfo.isWorkingDayToday ? 'bg-emerald-500/15 text-emerald-400' : 'bg-amber-500/15 text-amber-400'
                }`}>
                  {shiftInfo.isWorkingDayToday ? 'Working Day' : 'Weekly Off / Holiday'}
                </span>
              </div>
              <div className="text-[11px] opacity-65 mt-2">
                Working Days: {(shiftInfo.workingDays || []).join(', ') || 'MON–SAT'} • Weekly Off: {(shiftInfo.weeklyOffs || []).join(', ') || 'SUN'}
              </div>
            </div>
          ) : (
            <div className="text-xs opacity-65 py-4">
              No specific shift assigned yet. Company default schedule applies.
            </div>
          )}

          {upcomingReminders.length > 0 && (
            <div className="space-y-2">
              <div className="text-xs font-semibold opacity-75 uppercase tracking-wider">Upcoming Shift Reminders</div>
              {upcomingReminders.map((r) => (
                <div
                  key={r.type}
                  className={`rounded-xl border p-3 text-xs flex items-start justify-between gap-3 ${
                    dark ? 'border-slate-800 bg-slate-950/40' : 'border-slate-200 bg-slate-50'
                  }`}
                >
                  <div>
                    <div className="font-semibold text-cyan-400">{r.title}</div>
                    <div className="opacity-80 mt-0.5">{r.message}</div>
                  </div>
                  <span className="shrink-0 font-mono text-[11px] px-2 py-0.5 rounded bg-cyan-500/15 text-cyan-300">
                    {r.date} {r.localTime}
                  </span>
                </div>
              ))}
            </div>
          )}
        </div>

        {/* Recent Notification History */}
        <div className={`rounded-2xl border p-5 space-y-3 ${cardBase}`}>
          <div className="flex items-center justify-between">
            <h3 className="text-base font-semibold flex items-center gap-2">
              <Bell className="w-4 h-4 text-cyan-400" />
              Notification History
              {dashboard?.unreadNotifications > 0 && (
                <span className="text-[10px] px-2 py-0.5 rounded-full bg-emerald-500 text-white font-bold">
                  {dashboard.unreadNotifications} unread
                </span>
              )}
            </h3>
            <Link to="/employee/notifications" className="text-xs text-emerald-400 hover:underline">
              View All
            </Link>
          </div>

          {recentNotifications.length === 0 ? (
            <div className="py-8 text-center text-xs opacity-60">No notifications yet.</div>
          ) : (
            <div className="space-y-2">
              {recentNotifications.map((n) => (
                <div
                  key={n.id}
                  className={`rounded-xl border p-3 text-xs ${
                    n.read
                      ? dark ? 'border-slate-800 opacity-75' : 'border-slate-200 opacity-75'
                      : 'border-emerald-500/40 bg-emerald-500/10'
                  }`}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="font-semibold">{n.title}</span>
                    <span className="text-[10px] px-2 py-0.5 rounded-full bg-emerald-500/15 text-emerald-400">{n.category}</span>
                  </div>
                  <p className="opacity-80 mt-1">{n.description}</p>
                  <div className="text-[10px] opacity-55 mt-1 font-mono">{new Date(n.createdAt).toLocaleString()}</div>
                </div>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
