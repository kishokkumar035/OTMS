import { useCallback, useEffect, useState } from 'react';
import { motion } from 'framer-motion';
import { ScanLine, Clock, CheckCircle2, Search, Sparkles, Lock, Unlock, KeyRound } from 'lucide-react';
import { apiFetch, getStoredUser } from '../api/client';
import { useTheme } from '../context/ThemeContext';
import { useToast } from '../context/ToastContext';
import TiltCard3D from '../components/TiltCard3D';

export default function KioskPage() {
  const user = getStoredUser();
  const [tenantId, setTenantId] = useState(() => user?.tenantId || localStorage.getItem('otms_kiosk_tenant') || 'TNT-DEFAULT');
  const [kioskPin, setKioskPin] = useState(() => sessionStorage.getItem('otms_kiosk_pin') || '');
  const [pinInput, setPinInput] = useState('');
  const [locked, setLocked] = useState(false);
  const [clock, setClock] = useState(() => new Date());
  const [kioskData, setKioskData] = useState(null);
  const [search, setSearch] = useState('');
  const [busyId, setBusyId] = useState(null);
  const { dark } = useTheme();
  const { showToast } = useToast();

  useEffect(() => {
    const timer = setInterval(() => setClock(new Date()), 1000);
    return () => clearInterval(timer);
  }, []);

  const loadKiosk = useCallback(async (overrideTenant, overridePin) => {
    const tid = (overrideTenant ?? tenantId).trim() || 'TNT-DEFAULT';
    const pin = overridePin ?? kioskPin;
    try {
      const headers = pin ? { 'X-Kiosk-Pin': pin } : {};
      const res = await apiFetch(`/api/kiosk/employees?tenantId=${encodeURIComponent(tid)}`, {
        headers,
        skipAuthRedirect: true,
      });
      setLocked(false);
      setKioskData(res);
    } catch (err) {
      if (err.status === 423 || err.status === 401) {
        setLocked(true);
        setKioskData(null);
      } else {
        showToast(err.message, 'error');
      }
    }
  }, [tenantId, kioskPin, showToast]);

  useEffect(() => {
    loadKiosk();
  }, [loadKiosk]);

  const handleVerifyPin = async (e) => {
    e.preventDefault();
    const tid = tenantId.trim() || 'TNT-DEFAULT';
    try {
      await apiFetch('/api/kiosk/verify-pin', {
        method: 'POST',
        body: JSON.stringify({ tenantId: tid, kioskPin: pinInput }),
        skipAuthRedirect: true,
      });
      localStorage.setItem('otms_kiosk_tenant', tid);
      sessionStorage.setItem('otms_kiosk_pin', pinInput);
      setKioskPin(pinInput);
      setLocked(false);
      setPinInput('');
      showToast('Kiosk unlocked');
      await loadKiosk(tid, pinInput);
    } catch (err) {
      showToast(err.message || 'Invalid Kiosk PIN', 'error');
    }
  };

  const handleLockKiosk = () => {
    sessionStorage.removeItem('otms_kiosk_pin');
    setKioskPin('');
    setLocked(true);
    setKioskData(null);
  };

  const handleCheckIn = async (emp) => {
    setBusyId(emp.id);
    const tid = (kioskData?.tenantId || tenantId || 'TNT-DEFAULT').trim();
    try {
      const res = await apiFetch('/api/kiosk/checkin', {
        method: 'POST',
        headers: kioskPin ? { 'X-Kiosk-Pin': kioskPin } : {},
        body: JSON.stringify({ employeeId: emp.id, tenantId: tid, kioskPin: kioskPin || null }),
        skipAuthRedirect: true,
      });
      showToast(res.message);
      await loadKiosk(tid, kioskPin);
    } catch (err) {
      if (err.status === 423 || err.status === 401) {
        setLocked(true);
      }
      showToast(err.message, 'error');
    } finally {
      setBusyId(null);
    }
  };

  const employees = (kioskData?.employees || []).filter(
    (e) =>
      e.name.toLowerCase().includes(search.toLowerCase()) ||
      e.empCode.toLowerCase().includes(search.toLowerCase()) ||
      (e.department || '').toLowerCase().includes(search.toLowerCase())
  );

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  return (
    <div className="space-y-6">
      <motion.div
        initial={{ opacity: 0, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        className={`rounded-3xl border p-6 flex flex-col md:flex-row md:items-center justify-between gap-4 ${
          dark ? 'bg-gradient-to-r from-slate-900 to-cyan-950/50 border-slate-800' : 'bg-gradient-to-r from-slate-900 to-blue-950 text-white border-slate-800'
        }`}
      >
        <div>
          <div className="inline-flex items-center gap-1.5 px-2.5 py-1 rounded-full bg-cyan-500/20 border border-cyan-400/30 text-cyan-300 text-xs font-medium mb-2">
            <Sparkles className="w-3.5 h-3.5" /> Innovation Module
          </div>
          <h1 className="text-2xl font-bold text-white flex items-center gap-2">
            <ScanLine className="w-6 h-6 text-cyan-400" />
            Smart Check-In Kiosk {kioskData?.companyName ? `— ${kioskData.companyName}` : ''}
          </h1>
          <p className="text-xs text-slate-300 mt-1">
            Automatically marks <strong>Present</strong> or <strong>Late</strong> against shift start ({kioskData?.workStartTime || '09:30:00'}).
          </p>
        </div>

        <div className="flex items-center gap-3">
          {kioskData?.pinRequired && !locked && (
            <button
              onClick={handleLockKiosk}
              className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-white/10 hover:bg-white/20 text-xs text-white border border-white/15 cursor-pointer"
            >
              <Lock className="w-3.5 h-3.5 text-amber-300" /> Lock Terminal
            </button>
          )}
          <div className="px-5 py-3.5 rounded-2xl bg-black/35 border border-white/10 text-right">
            <div className="flex items-center justify-end gap-2 text-cyan-300 text-xs">
              <Clock className="w-3.5 h-3.5" />
              <span>{kioskData?.today || clock.toISOString().slice(0, 10)}</span>
            </div>
            <div className="text-2xl font-mono font-bold text-white mt-0.5">
              {clock.toLocaleTimeString()}
            </div>
          </div>
        </div>
      </motion.div>

      {locked ? (
        <div className={`max-w-md mx-auto rounded-2xl border p-6 ${cardBase}`}>
          <div className="flex items-center gap-2 mb-3">
            <KeyRound className="w-5 h-5 text-amber-400" />
            <h2 className="text-base font-semibold">Kiosk PIN Required</h2>
          </div>
          <p className="text-xs opacity-75 mb-4">
            Enter your organization&apos;s Workspace Tenant ID and Kiosk Security PIN to unlock check-in.
          </p>
          <form onSubmit={handleVerifyPin} className="space-y-3">
            <div>
              <label className="text-xs font-medium opacity-80">Workspace Tenant ID</label>
              <input
                value={tenantId}
                onChange={(e) => setTenantId(e.target.value)}
                placeholder="e.g. TNT-DEFAULT"
                className={`mt-1 w-full px-3 py-2 rounded-xl border text-sm font-mono ${
                  dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-slate-50 border-slate-300 text-slate-900'
                }`}
              />
            </div>
            <div>
              <label className="text-xs font-medium opacity-80">Kiosk Security PIN</label>
              <input
                type="password"
                required
                value={pinInput}
                onChange={(e) => setPinInput(e.target.value)}
                placeholder="Enter Kiosk PIN"
                className={`mt-1 w-full px-3 py-2 rounded-xl border text-sm ${
                  dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-slate-50 border-slate-300 text-slate-900'
                }`}
              />
            </div>
            <button
              type="submit"
              className="w-full py-2.5 rounded-xl bg-gradient-to-r from-cyan-500 to-blue-600 text-white text-xs font-semibold flex items-center justify-center gap-2 cursor-pointer"
            >
              <Unlock className="w-4 h-4" /> Unlock Kiosk
            </button>
          </form>
        </div>
      ) : (
        <>
          <div className={`rounded-2xl border p-4 ${cardBase}`}>
            <div className="relative max-w-md">
              <Search className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
              <input
                value={search}
                onChange={(e) => setSearch(e.target.value)}
                placeholder="Search employee name, EMP code, or department..."
                className={`w-full pl-10 pr-4 py-2 rounded-xl border text-sm outline-none focus:ring-2 focus:ring-cyan-500/30 ${
                  dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-slate-50 border-slate-300 text-slate-900'
                }`}
              />
            </div>
          </div>

          <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-3 gap-4">
            {employees.map((emp, idx) => {
              const checkedIn = Boolean(emp.todayStatus);
              return (
                <TiltCard3D
                  key={emp.id}
                  delay={idx * 0.04}
                  className={`rounded-2xl border p-5 flex flex-col justify-between ${cardBase}`}
                >
                  <div>
                    <div className="flex items-center justify-between mb-3">
                      <span className="text-[11px] font-mono px-2 py-0.5 rounded-md bg-cyan-500/10 text-cyan-500 border border-cyan-500/25">
                        {emp.empCode}
                      </span>
                      {checkedIn && (
                        <span className={`text-[11px] px-2.5 py-0.5 rounded-full font-medium capitalize ${
                          emp.todayStatus === 'late'
                            ? 'bg-purple-500/20 text-purple-400 border border-purple-400/30'
                            : 'bg-emerald-500/20 text-emerald-300 border border-emerald-400/30'
                        }`}>
                          {emp.todayStatus} {emp.checkInTime ? `• ${emp.checkInTime}` : ''}
                        </span>
                      )}
                    </div>
                    <h3 className="font-semibold text-base">{emp.name}</h3>
                    <p className="text-xs opacity-70 mt-0.5">{emp.role || 'Staff'} • {emp.department}</p>
                  </div>

                  <motion.button
                    whileTap={{ scale: 0.96 }}
                    disabled={busyId === emp.id}
                    onClick={() => handleCheckIn(emp)}
                    className={`mt-5 w-full py-2.5 rounded-xl text-xs font-semibold flex items-center justify-center gap-2 transition cursor-pointer ${
                      checkedIn
                        ? 'bg-emerald-500/15 border border-emerald-500/30 text-emerald-500 hover:bg-emerald-500/25'
                        : 'bg-gradient-to-r from-cyan-500 to-blue-600 text-white hover:from-cyan-400 hover:to-blue-500 shadow-lg shadow-cyan-500/20'
                    }`}
                  >
                    <CheckCircle2 className="w-4 h-4" />
                    {busyId === emp.id ? 'Checking In...' : checkedIn ? 'Re-Stamp Check-In' : '1-Click Check-In'}
                  </motion.button>
                </TiltCard3D>
              );
            })}
          </div>
        </>
      )}
    </div>
  );
}
