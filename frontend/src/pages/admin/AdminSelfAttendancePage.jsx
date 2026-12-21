import { useCallback, useEffect, useState } from 'react';
import { LocateFixed, LogIn, LogOut, MapPin, ShieldCheck, AlertCircle, Loader2 } from 'lucide-react';
import { apiFetch } from '../../api/client';
import { useTheme } from '../../context/ThemeContext';
import { useToast } from '../../context/ToastContext';

export default function AdminSelfAttendancePage() {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [busy, setBusy] = useState('');
  const [gpsError, setGpsError] = useState('');
  const { dark } = useTheme();
  const { showToast } = useToast();

  const loadStatus = useCallback(async () => {
    setLoading(true);
    try {
      const res = await apiFetch('/api/admin/emp-mgmt/self-attendance/status');
      setData(res);
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  }, [showToast]);

  useEffect(() => {
    loadStatus();
  }, [loadStatus]);

  const markGps = (action) => {
    setGpsError('');
    if (!navigator.geolocation) {
      const msg = 'Geolocation is not supported by this browser.';
      setGpsError(msg);
      showToast(msg, 'error');
      return;
    }
    setBusy(action);
    navigator.geolocation.getCurrentPosition(
      async (pos) => {
        try {
          const res = await apiFetch(`/api/admin/emp-mgmt/self-attendance/${action}`, {
            method: 'POST',
            body: JSON.stringify({
              latitude: pos.coords.latitude,
              longitude: pos.coords.longitude,
              accuracyMeters: Math.max(1, pos.coords.accuracy || 10),
            }),
          });
          showToast(res.message || 'Attendance marked successfully!');
          await loadStatus();
        } catch (err) {
          setGpsError(err.message);
          showToast(err.message, 'error');
        } finally {
          setBusy('');
        }
      },
      (err) => {
        setBusy('');
        let msg = 'Unable to retrieve your GPS location. Please retry.';
        if (err.code === 1) {
          msg = 'Location permission was denied. Enable GPS access in your browser settings to mark attendance.';
        } else if (err.code === 2) {
          msg = 'GPS signal unavailable. Please move near a window or enable device location services.';
        }
        setGpsError(msg);
        showToast(msg, 'error');
      },
      { enableHighAccuracy: true, timeout: 12000, maximumAge: 0 }
    );
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  const todayRec = data?.today;
  const workplace = data?.assignedWorkplace;

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold flex items-center gap-2">
          <LocateFixed className="w-6 h-6 text-emerald-400" />
          My Attendance (Admin Self-Attendance)
        </h1>
        <p className="text-xs opacity-65 mt-0.5">
          Uses the same 30-metre backend GPS geofence verification engine as employee attendance.
        </p>
      </div>

      <div className={`rounded-2xl border p-6 ${cardBase}`}>
        {loading ? (
          <div className="py-8 text-center text-xs opacity-60">Loading status...</div>
        ) : (
          <div className="flex flex-col md:flex-row md:items-center justify-between gap-6">
            <div className="space-y-2">
              <div className="text-xs uppercase tracking-wider opacity-60">Assigned Workplace</div>
              {workplace ? (
                <div className="flex items-center gap-2 text-base font-semibold text-cyan-400">
                  <MapPin className="w-4 h-4" />
                  {workplace.name} ({workplace.radiusMeters}m geofence)
                </div>
              ) : (
                <div className="text-sm text-amber-400">
                  No workplace assigned to your admin account yet. Assign one in Location Management (&ldquo;Set as My Office&rdquo;).
                </div>
              )}
              <div className="flex flex-wrap gap-4 text-xs pt-2">
                <span>Status: <strong className="uppercase">{todayRec?.status || 'NOT MARKED'}</strong></span>
                <span>Check-In: <strong className="font-mono">{todayRec?.checkInTime ? new Date(todayRec.checkInTime).toLocaleTimeString() : '—'}</strong></span>
                <span>Check-Out: <strong className="font-mono">{todayRec?.checkOutTime ? new Date(todayRec.checkOutTime).toLocaleTimeString() : '—'}</strong></span>
              </div>
            </div>

            <div className="flex flex-wrap gap-3">
              <button
                disabled={Boolean(busy) || Boolean(todayRec?.checkInTime) || !workplace}
                onClick={() => markGps('check-in')}
                className="inline-flex items-center gap-2 px-5 py-3 rounded-xl bg-gradient-to-r from-emerald-500 to-teal-600 text-white text-xs font-bold shadow-lg cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed"
              >
                {busy === 'check-in' ? <Loader2 className="w-4 h-4 animate-spin" /> : <LogIn className="w-4 h-4" />}
                MARK CHECK-IN
              </button>
              <button
                disabled={Boolean(busy) || !todayRec?.checkInTime || Boolean(todayRec?.checkOutTime) || !workplace}
                onClick={() => markGps('check-out')}
                className="inline-flex items-center gap-2 px-5 py-3 rounded-xl bg-gradient-to-r from-blue-600 to-indigo-600 text-white text-xs font-bold shadow-lg cursor-pointer disabled:opacity-40 disabled:cursor-not-allowed"
              >
                {busy === 'check-out' ? <Loader2 className="w-4 h-4 animate-spin" /> : <LogOut className="w-4 h-4" />}
                MARK CHECK-OUT
              </button>
            </div>
          </div>
        )}

        {gpsError && (
          <div className="mt-4 p-3 rounded-xl bg-rose-500/15 border border-rose-500/30 text-rose-300 text-xs flex items-center gap-2">
            <AlertCircle className="w-4 h-4 shrink-0" />
            <span>{gpsError}</span>
          </div>
        )}
      </div>

      {/* History */}
      <div className={`rounded-2xl border p-5 ${cardBase}`}>
        <h3 className="text-base font-semibold mb-4">My Attendance History</h3>
        <div className="overflow-x-auto">
          <table className="w-full text-xs">
            <thead>
              <tr className={dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-700'}>
                <th className="text-left px-3 py-2.5">Date</th>
                <th className="text-left px-3 py-2.5">Check-In</th>
                <th className="text-left px-3 py-2.5">Check-Out</th>
                <th className="text-left px-3 py-2.5">Hours</th>
                <th className="text-left px-3 py-2.5">Status</th>
                <th className="text-left px-3 py-2.5">GPS</th>
              </tr>
            </thead>
            <tbody>
              {(data?.history || []).length === 0 ? (
                <tr><td colSpan={6} className="py-8 text-center opacity-60">No attendance history yet.</td></tr>
              ) : (
                data.history.map((h) => (
                  <tr key={h.id} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                    <td className="px-3 py-2.5 font-mono">{h.attendanceDate}</td>
                    <td className="px-3 py-2.5 font-mono">{h.checkInTime ? new Date(h.checkInTime).toLocaleTimeString() : '—'}</td>
                    <td className="px-3 py-2.5 font-mono">{h.checkOutTime ? new Date(h.checkOutTime).toLocaleTimeString() : '—'}</td>
                    <td className="px-3 py-2.5 font-mono">{h.totalWorkingMinutes ? `${Math.floor(h.totalWorkingMinutes / 60)}h ${h.totalWorkingMinutes % 60}m` : '—'}</td>
                    <td className="px-3 py-2.5 capitalize">{h.status}</td>
                    <td className="px-3 py-2.5">
                      <span className="inline-flex items-center gap-1 text-emerald-400">
                        <ShieldCheck className="w-3.5 h-3.5" />
                        {h.checkInDistanceMeters != null ? `${h.checkInDistanceMeters.toFixed(1)}m` : h.verificationStatus}
                      </span>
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
