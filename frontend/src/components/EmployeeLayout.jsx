import { useEffect, useState, useCallback, useRef } from 'react';
import { NavLink, Outlet, useLocation, useNavigate } from 'react-router-dom';
import {
  LayoutDashboard, MapPin, CalendarPlus, ClipboardList, User,
  Bell, Wallet, LogOut, Sun, Moon, Menu, X, ShieldCheck, FilePenLine,
  AlertCircle, Clock, Zap, LogIn,
} from 'lucide-react';
import { clearEmpAuth, empApiFetch, getEmpRefreshToken } from '../api/client';
import { useTheme } from '../context/ThemeContext';

const EMP_NAV = [
  { to: '/employee/dashboard', label: 'Dashboard', icon: LayoutDashboard },
  { to: '/employee/attendance', label: 'My Attendance', icon: MapPin },
  { to: '/employee/leave/apply', label: 'Apply Leave', icon: CalendarPlus },
  { to: '/employee/leave/history', label: 'Leave History', icon: ClipboardList },
  { to: '/employee/correction', label: 'Correction Request', icon: FilePenLine },
  { to: '/employee/profile', label: 'My Profile', icon: User },
  { to: '/employee/notifications', label: 'Notifications', icon: Bell, hasUnread: true },
  { to: '/employee/salary', label: 'Salary & Payments', icon: Wallet, badge: 'SOON' },
];

export default function EmployeeLayout({ employee: employeeProp }) {
  const [mobileOpen, setMobileOpen] = useState(false);
  const [unreadCount, setUnreadCount] = useState(0);
  // Self-fetch employee profile so name always shows even if prop is stale/missing
  const [employee, setEmployee] = useState(employeeProp || null);
  const { dark, toggleTheme } = useTheme();
  const location = useLocation();
  const navigate = useNavigate();

  // Fetch real profile on mount — fixes name not showing after page refresh
  useEffect(() => {
    empApiFetch('/api/employee/me/dashboard')
      .then((res) => {
        if (res?.employee) setEmployee(res.employee);
      })
      .catch(() => {
        // Keep prop value if fetch fails
        if (employeeProp) setEmployee(employeeProp);
      });
  // eslint-disable-next-line react-hooks/exhaustive-deps
  }, []);

  useEffect(() => {
    setMobileOpen(false);
  }, [location.pathname]);

  // ── Shift monitoring: checkout reminder + auto-checkout + overtime ─────────
  const [shiftBanner, setShiftBanner] = useState(null);
  // null | { type: 'checkout_reminder'|'overtime', message, canAutoCheckout }
  const shiftCheckRef = useRef(null);

  const checkShiftStatus = useCallback(async () => {
    try {
      const dash = await empApiFetch('/api/employee/me/dashboard');
      const shift = dash?.shiftInfo?.shift;
      const today = dash?.todayAttendance;
      const timezone = dash?.shiftInfo?.timezone || 'Asia/Kolkata';

      if (!shift) return;

      // Current time in tenant timezone
      const nowLocal = new Date().toLocaleTimeString('en-GB', { timeZone: timezone, hour: '2-digit', minute: '2-digit', hour12: false });
      const [nowH, nowM] = nowLocal.split(':').map(Number);
      const nowMins = nowH * 60 + nowM;

      const [endH, endM] = shift.endTime.split(':').map(Number);
      const endMins = endH * 60 + endM;

      // Overnight shift: add 24h to end if end < start
      const [startH, startM] = shift.startTime.split(':').map(Number);
      const startMins = startH * 60 + startM;
      const isOvernight = shift.overnight;

      // Effective end in minutes (handle overnight wrap)
      let effectiveEnd = endMins;
      if (isOvernight && endMins < startMins) effectiveEnd = endMins + 24 * 60;

      const hasCheckedIn  = Boolean(today?.checkInTime);
      const hasCheckedOut = Boolean(today?.checkOutTime);

      if (!hasCheckedIn || hasCheckedOut) {
        // ── Overtime detection: employee checks in AFTER shift end ────────────
        // This is handled server-side when they submit check-in; just clear banner
        setShiftBanner(null);
        return;
      }

      const minsUntilEnd = effectiveEnd - nowMins;

      if (minsUntilEnd <= 0) {
        // Shift has ended, employee hasn't checked out
        const overdueMinutes = Math.abs(minsUntilEnd);
        if (overdueMinutes > 60) {
          // More than 1 hour past shift end — this is overtime territory
          setShiftBanner({
            type: 'overtime',
            overdue: overdueMinutes,
            message: `You are ${Math.floor(overdueMinutes / 60)}h ${overdueMinutes % 60}m past your shift end (${shift.endTime}). Working overtime? Check out when done or your extra time will be recorded as overtime.`,
            canCheckout: true,
          });
        } else if (overdueMinutes > 0) {
          // Shift just ended — remind to check out
          setShiftBanner({
            type: 'checkout_reminder',
            overdue: overdueMinutes,
            message: `Your shift ended at ${shift.endTime}. Please check out now. Auto-checkout will occur in ${60 - overdueMinutes} minutes.`,
            canCheckout: true,
          });
        }
      } else if (minsUntilEnd <= 15) {
        // 15 mins before shift end
        setShiftBanner({
          type: 'checkout_reminder',
          overdue: 0,
          message: `Your shift ends in ${minsUntilEnd} minute${minsUntilEnd !== 1 ? 's' : ''} (${shift.endTime}). Don't forget to check out!`,
          canCheckout: false,
        });
      } else {
        setShiftBanner(null);
      }
    } catch {
      // silent
    }
  }, []);

  // Auto-checkout: if employee is 60 min past shift end without checking out
  const doAutoCheckout = useCallback(async () => {
    try {
      await empApiFetch('/api/employee/attendance/check-out', {
        method: 'POST',
        body: JSON.stringify({}),
      });
      setShiftBanner({
        type: 'info',
        message: 'You have been automatically checked out as your shift ended over 60 minutes ago.',
        canCheckout: false,
      });
    } catch {
      // silent — may already be checked out
    }
  }, []);

  useEffect(() => {
    // Check shift status every 60 seconds
    checkShiftStatus();
    shiftCheckRef.current = setInterval(() => {
      checkShiftStatus();
    }, 60_000);
    return () => clearInterval(shiftCheckRef.current);
  }, [checkShiftStatus]);

  // Trigger auto-checkout when banner shows overtime > 60 min
  useEffect(() => {
    if (shiftBanner?.type === 'overtime' && shiftBanner.overdue >= 60) {
      // Auto-checkout after 60 min past shift end (server enforces this too)
      doAutoCheckout();
    }
  }, [shiftBanner, doAutoCheckout]);

  useEffect(() => {
    let active = true;
    const loadUnread = () => {
      empApiFetch('/api/employee/notifications')
        .then((res) => {
          if (active && typeof res?.unreadCount === 'number') setUnreadCount(res.unreadCount);
        })
        .catch(() => {});
    };
    loadUnread();
    const timer = setInterval(loadUnread, 15000);
    return () => {
      active = false;
      clearInterval(timer);
    };
  }, [location.pathname]);

  const handleLogout = async () => {
    try {
      await empApiFetch('/api/employee/auth/logout', {
        method: 'POST',
        body: JSON.stringify({ refreshToken: getEmpRefreshToken() }),
      });
    } catch {
      // clear local auth regardless
    } finally {
      clearEmpAuth();
      navigate('/employee/login');
    }
  };

  const initials = (employee?.fullName || employee?.employeeCode || 'E')
    .split(' ')
    .map((p) => p[0])
    .slice(0, 2)
    .join('')
    .toUpperCase();

  return (
    <div className={`min-h-screen flex flex-col lg:flex-row transition-colors duration-300 ${
      dark ? 'bg-[#070b14] text-slate-100' : 'bg-slate-50 text-slate-900'
    }`}>
      {/* Mobile Top Header */}
      <header className={`lg:hidden sticky top-0 z-40 px-4 py-3 border-b backdrop-blur-xl flex items-center justify-between ${
        dark ? 'bg-slate-950/90 border-slate-800' : 'bg-white/90 border-slate-200'
      }`}>
        <div className="flex items-center gap-2.5">
          <button
            onClick={() => setMobileOpen(true)}
            className="p-2 rounded-xl border border-slate-500/25 cursor-pointer"
          >
            <Menu className="w-5 h-5" />
          </button>
          <div>
            <div className="text-sm font-bold tracking-tight">OTMS Employee</div>
            <div className="text-[10px] font-mono text-emerald-400">{employee?.employeeCode}</div>
          </div>
        </div>
        <div className="flex items-center gap-2">
          <button onClick={toggleTheme} className="p-2 rounded-xl border border-slate-500/25 cursor-pointer">
            {dark ? <Sun className="w-4 h-4 text-amber-300" /> : <Moon className="w-4 h-4 text-indigo-600" />}
          </button>
          <NavLink to="/employee/notifications" className="relative p-2 rounded-xl border border-slate-500/25">
            <Bell className="w-4 h-4" />
            {unreadCount > 0 && (
              <span className="absolute -top-1 -right-1 text-[9px] font-bold px-1.5 rounded-full bg-emerald-500 text-white">
                {unreadCount}
              </span>
            )}
          </NavLink>
        </div>
      </header>

      {/* Mobile Drawer Backdrop */}
      {mobileOpen && (
        <div
          onClick={() => setMobileOpen(false)}
          className="lg:hidden fixed inset-0 z-40 bg-black/60 backdrop-blur-xs"
        />
      )}

      {/* Sidebar */}
      <aside className={`fixed lg:sticky top-0 left-0 z-50 h-screen w-68 shrink-0 flex flex-col border-r transition-transform duration-200 ${
        mobileOpen ? 'translate-x-0' : '-translate-x-full lg:translate-x-0'
      } ${dark ? 'bg-slate-950 border-slate-800/80' : 'bg-white border-slate-200 shadow-sm'}`}>
        <div className={`px-5 py-5 border-b flex items-center justify-between ${dark ? 'border-slate-800' : 'border-slate-200'}`}>
          <div className="flex items-center gap-2.5">
            <div className="w-9 h-9 rounded-xl bg-gradient-to-br from-emerald-500 to-teal-600 flex items-center justify-center text-white shadow-lg shadow-emerald-500/25">
              <ShieldCheck className="w-5 h-5" />
            </div>
            <div>
              <div className="text-sm font-bold tracking-tight">OTMS Portal</div>
              <div className="text-[10px] uppercase tracking-widest text-emerald-500 font-semibold">Employee Self-Service</div>
            </div>
          </div>
          <button onClick={() => setMobileOpen(false)} className="lg:hidden p-1 opacity-70 cursor-pointer">
            <X className="w-5 h-5" />
          </button>
        </div>

        {/* Employee Identity Card */}
        <div className={`mx-3 mt-4 p-3.5 rounded-2xl border ${
          dark ? 'bg-slate-900/70 border-slate-800' : 'bg-emerald-50/60 border-emerald-200/70'
        }`}>
          <div className="flex items-center gap-3">
            <div className="w-10 h-10 rounded-xl bg-gradient-to-br from-teal-500 to-emerald-600 text-white font-bold text-sm flex items-center justify-center shrink-0">
              {initials}
            </div>
            <div className="min-w-0">
              <div className="text-sm font-semibold truncate">{employee?.fullName || 'Employee'}</div>
              <div className="text-[11px] font-mono text-emerald-500 font-semibold">{employee?.employeeCode}</div>
            </div>
          </div>
          <div className="text-[11px] opacity-70 mt-2 truncate">
            {employee?.designation || 'Staff'} • {employee?.department || 'OTMS'}
          </div>
        </div>

        {/* Nav */}
        <nav className="flex-1 px-3 py-4 space-y-1 overflow-y-auto text-[13px]">
          {EMP_NAV.map((item) => {
            const Icon = item.icon;
            return (
              <NavLink
                key={item.to}
                to={item.to}
                className={({ isActive }) =>
                  `flex items-center justify-between px-3.5 py-2.5 rounded-xl transition ${
                    isActive
                      ? dark
                        ? 'bg-emerald-500/15 text-emerald-300 border border-emerald-500/30 font-semibold'
                        : 'bg-emerald-50 text-emerald-700 border border-emerald-200 font-semibold'
                      : dark
                      ? 'text-slate-300 hover:bg-white/5'
                      : 'text-slate-600 hover:bg-slate-100'
                  }`
                }
              >
                <span className="flex items-center gap-3">
                  <Icon className="w-4 h-4 shrink-0" />
                  <span>{item.label}</span>
                </span>
                {item.hasUnread && unreadCount > 0 && (
                  <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-emerald-500 text-white">
                    {unreadCount}
                  </span>
                )}
                {item.badge && (
                  <span className="text-[9px] font-bold px-1.5 py-0.5 rounded-full bg-amber-500/20 text-amber-400 border border-amber-500/30">
                    {item.badge}
                  </span>
                )}
              </NavLink>
            );
          })}
        </nav>

        {/* Bottom Actions */}
        <div className={`p-3 border-t space-y-1.5 ${dark ? 'border-slate-800' : 'border-slate-200'}`}>
          <button
            onClick={toggleTheme}
            className={`hidden lg:flex w-full items-center justify-between px-3.5 py-2 rounded-xl text-xs transition cursor-pointer ${
              dark ? 'hover:bg-white/5 text-slate-300' : 'hover:bg-slate-100 text-slate-600'
            }`}
          >
            <span>{dark ? 'Light Theme' : 'Dark Theme'}</span>
            {dark ? <Sun className="w-4 h-4 text-amber-300" /> : <Moon className="w-4 h-4 text-indigo-600" />}
          </button>
          <button
            onClick={handleLogout}
            className="w-full flex items-center gap-3 px-3.5 py-2.5 rounded-xl text-xs font-semibold text-rose-400 hover:bg-rose-500/15 transition cursor-pointer"
          >
            <LogOut className="w-4 h-4" />
            <span>Logout</span>
          </button>
        </div>
      </aside>

      {/* Main Content */}
      <div className="flex-1 flex flex-col min-w-0">
        {/* ── Shift reminder banner ───────────────────────────────────────── */}
        {shiftBanner && (
          <div className={`mx-4 mt-4 sm:mx-6 lg:mx-8 rounded-2xl border px-4 py-3 flex items-start gap-3 text-sm ${
            shiftBanner.type === 'overtime'
              ? 'bg-purple-500/10 border-purple-500/30 text-purple-200'
              : shiftBanner.type === 'checkout_reminder'
              ? 'bg-amber-500/10 border-amber-500/30 text-amber-200'
              : 'bg-emerald-500/10 border-emerald-500/30 text-emerald-200'
          }`}>
            {shiftBanner.type === 'overtime'
              ? <Zap className="w-4 h-4 shrink-0 mt-0.5 text-purple-400" />
              : <AlertCircle className="w-4 h-4 shrink-0 mt-0.5 text-amber-400" />
            }
            <div className="flex-1 min-w-0">
              <p className="text-xs leading-relaxed">{shiftBanner.message}</p>
              {shiftBanner.canCheckout && (
                <button
                  onClick={async () => {
                    try {
                      await empApiFetch('/api/employee/attendance/check-out', {
                        method: 'POST', body: JSON.stringify({}),
                      });
                      setShiftBanner({ type: 'info', message: 'Checked out successfully!', canCheckout: false });
                      setTimeout(() => setShiftBanner(null), 4000);
                    } catch (err) {
                      setShiftBanner((b) => b ? { ...b, error: err.message } : b);
                    }
                  }}
                  className="mt-2 inline-flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-white/10 hover:bg-white/20 text-xs font-semibold cursor-pointer transition"
                >
                  <LogOut className="w-3.5 h-3.5" /> Check Out Now
                </button>
              )}
              {shiftBanner.error && (
                <p className="text-xs text-rose-400 mt-1">{shiftBanner.error}</p>
              )}
            </div>
            <button
              onClick={() => setShiftBanner(null)}
              className="shrink-0 opacity-60 hover:opacity-100 cursor-pointer"
            >
              <X className="w-4 h-4" />
            </button>
          </div>
        )}

        <main className="flex-1 p-4 sm:p-6 lg:p-8 max-w-6xl w-full mx-auto">
          <Outlet />
        </main>
        <footer className={`py-3 px-6 text-center text-[11px] border-t ${
          dark ? 'border-slate-800/80 text-slate-500' : 'border-slate-200 text-slate-500'
        }`}>
          OTMS Employee Web Portal • Private Self-Service Workspace
        </footer>
      </div>
    </div>
  );
}
