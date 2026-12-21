import { useEffect, useState } from 'react';
import { NavLink, useLocation, useNavigate } from 'react-router-dom';
import { motion, AnimatePresence } from 'framer-motion';
import {
  LayoutDashboard, CalendarCheck, Users, BarChart3, Info,
  BookOpen, Settings, LogOut, Sun, Moon, ScanLine, Command,
  MapPin, ClipboardCheck, CalendarOff, Bell, KeyRound, LocateFixed,
  FileSpreadsheet, Menu, X, Building2, FilePenLine,
} from 'lucide-react';
import OtmsLogo from './OtmsLogo';
import { useTheme } from '../context/ThemeContext';
import { apiFetch, clearAuth } from '../api/client';

const CORE_NAV = [
  { to: '/', label: 'Dashboard', icon: LayoutDashboard },
  { to: '/attendance', label: 'Attendance Table', icon: CalendarCheck },
  { to: '/kiosk', label: 'Smart Check-In', icon: ScanLine, badge: 'NEW' },
  { to: '/reports', label: 'Reports', icon: BarChart3 },
  { to: '/total-attendance', label: 'Total Attendance', icon: BookOpen },
  { to: '/about', label: 'About', icon: Info },
];

const EMPLOYEE_MGMT_NAV = [
  { to: '/employees', label: 'Employee Management', icon: Users },
  { to: '/attendance-management', label: 'Attendance Management', icon: ClipboardCheck },
  { to: '/locations', label: 'Location Management', icon: MapPin },
  { to: '/leaves', label: 'Leave Management', icon: CalendarOff },
  { to: '/admin-notifications', label: 'Notifications', icon: Bell, hasUnreadBadge: true },
  { to: '/attendance-reports', label: 'Attendance Reports', icon: FileSpreadsheet },
  { to: '/access-management', label: 'Employee Access', icon: KeyRound },
  { to: '/correction-requests', label: 'Correction Requests', icon: FilePenLine, hasPendingBadge: true },
];

const MY_ATTENDANCE_NAV = [
  { to: '/my-attendance', label: 'My Attendance', icon: LocateFixed },
];

const PLATFORM_NAV = [
  { to: '/platform/tenants', label: 'Platform Tenants & Health', icon: Building2 },
];

const FOOTER_NAV = [
  { to: '/settings', label: 'Settings', icon: Settings },
];

export default function Sidebar({ user, companyName, onOpenPalette }) {
  const { dark, toggleTheme } = useTheme();
  const location = useLocation();
  const navigate = useNavigate();
  const [unreadCount, setUnreadCount] = useState(0);
  const [pendingCorrections, setPendingCorrections] = useState(0);
  const [mobileOpen, setMobileOpen] = useState(false);

  const initial = (user?.fullName || user?.username || '?').charAt(0).toUpperCase();

  // Close mobile drawer on route change
  useEffect(() => { setMobileOpen(false); }, [location.pathname]);

  // Fetch unread notification count
  useEffect(() => {
    let active = true;
    const fetchUnread = () => {
      apiFetch('/api/admin/emp-mgmt/notifications', { skipAuthRedirect: true })
        .then((res) => { if (active && typeof res?.unreadCount === 'number') setUnreadCount(res.unreadCount); })
        .catch(() => {});
    };
    fetchUnread();
    const timer = setInterval(fetchUnread, 12000);
    return () => { active = false; clearInterval(timer); };
  }, [location.pathname]);

  // Fetch pending correction request count
  useEffect(() => {
    let active = true;
    const fetchPendingCorrections = () => {
      apiFetch('/api/admin/emp-mgmt/corrections?status=PENDING', { skipAuthRedirect: true })
        .then((res) => { if (active) setPendingCorrections(Array.isArray(res) ? res.length : 0); })
        .catch(() => {});
    };
    fetchPendingCorrections();
    const timer = setInterval(fetchPendingCorrections, 30000);
    return () => { active = false; clearInterval(timer); };
  }, [location.pathname]);

  const handleLogout = () => { clearAuth(); navigate('/login'); };

  const renderNavItem = (item) => {
    const Icon = item.icon;
    const isActive = location.pathname === item.to;
    return (
      <NavLink
        key={item.to}
        to={item.to}
        className={`relative flex items-center justify-between px-3 py-2 rounded-xl transition text-sm ${
          isActive ? 'text-white font-medium' : dark ? 'text-slate-300/85 hover:text-white hover:bg-white/5' : 'text-slate-300 hover:text-slate-900 hover:bg-slate-100'
        }`}
      >
        {isActive && (
          <motion.div
            layoutId="activeNavIndicator"
            transition={{ type: 'spring', stiffness: 380, damping: 32 }}
            className="absolute inset-0 rounded-xl bg-gradient-to-r from-cyan-500/25 via-blue-600/25 to-indigo-600/20 border border-cyan-400/30 shadow-inner"
          />
        )}
        <span className="relative z-10 flex items-center gap-3 min-w-0">
          <Icon className={`w-4 h-4 shrink-0 ${isActive ? 'text-cyan-300' : dark ? 'text-slate-400' : 'text-slate-500'}`} />
          <span className="truncate">{item.label}</span>
        </span>
        {item.badge && (
          <span className="relative z-10 text-[9px] font-bold px-1.5 py-0.5 rounded-full bg-cyan-500/20 text-cyan-300 border border-cyan-400/30">{item.badge}</span>
        )}
        {item.hasUnreadBadge && unreadCount > 0 && (
          <span className="relative z-10 text-[10px] font-bold px-1.5 py-0.5 rounded-full bg-rose-500 text-white">{unreadCount > 99 ? '99+' : unreadCount}</span>
        )}
        {item.hasPendingBadge && pendingCorrections > 0 && (
          <span className="relative z-10 text-[10px] font-bold px-1.5 py-0.5 rounded-full bg-amber-500 text-white">{pendingCorrections > 99 ? '99+' : pendingCorrections}</span>
        )}
      </NavLink>
    );
  };

  const sidebarContent = (
    <div className={`h-full flex flex-col ${dark ? 'bg-slate-950/95 text-slate-100' : 'bg-slate-900 text-slate-100'}`}>
      {/* Brand Header */}
      <div className="px-5 py-4 border-b border-white/10 flex items-center justify-between shrink-0">
        <OtmsLogo size={34} variant="badge" />
        <div className="flex items-center gap-1">
          <button onClick={toggleTheme} className="p-2 rounded-xl bg-white/5 hover:bg-white/15 border border-white/10 transition cursor-pointer" title="Toggle theme">
            {dark ? <Sun className="w-4 h-4 text-amber-300" /> : <Moon className="w-4 h-4 text-cyan-300" />}
          </button>
          <button onClick={() => setMobileOpen(false)} className="lg:hidden p-2 rounded-xl bg-white/5 hover:bg-white/15 border border-white/10 transition cursor-pointer">
            <X className="w-4 h-4" />
          </button>
        </div>
      </div>

      {/* User Card */}
      <div className="flex items-center gap-3 px-4 py-3 border-b border-white/10 shrink-0">
        <div className="w-9 h-9 rounded-xl bg-gradient-to-br from-cyan-500 to-indigo-600 flex items-center justify-center text-white font-bold text-sm shadow-lg shadow-cyan-500/20 shrink-0">
          {initial}
        </div>
        <div className="min-w-0 flex-1">
          <div className="text-sm font-semibold truncate">{user?.fullName || user?.username}</div>
          <div className="text-[10px] text-cyan-300/80 uppercase tracking-wider">{user?.role || 'Admin'}</div>
        </div>
      </div>

      {/* Quick Command */}
      <div className="px-3 pt-3 shrink-0">
        <button
          onClick={() => { onOpenPalette(); setMobileOpen(false); }}
          className="w-full flex items-center justify-between px-3 py-2 rounded-xl text-xs bg-white/5 hover:bg-white/10 border border-white/10 text-slate-300 transition cursor-pointer"
        >
          <span className="flex items-center gap-2"><Command className="w-3.5 h-3.5 text-cyan-400" />Quick Jump</span>
          <kbd className="text-[10px] px-1.5 py-0.5 rounded bg-black/30 border border-white/10 text-slate-400">Ctrl K</kbd>
        </button>
      </div>

      {/* Nav */}
      <nav className="flex-1 px-3 py-3 space-y-0.5 overflow-y-auto text-[13px]">
        {CORE_NAV.map(renderNavItem)}
        <div className="pt-3 pb-1 px-3 text-[10px] font-bold uppercase tracking-widest text-cyan-300/70">Employee Management</div>
        {EMPLOYEE_MGMT_NAV.map(renderNavItem)}
        <div className="pt-3 pb-1 px-3 text-[10px] font-bold uppercase tracking-widest text-emerald-300/70">My Attendance</div>
        {MY_ATTENDANCE_NAV.map(renderNavItem)}
        {(user?.role === 'super_admin' || user?.role === 'platform_owner') && (
          <>
            <div className="pt-3 pb-1 px-3 text-[10px] font-bold uppercase tracking-widest text-amber-300/75">Super Admin</div>
            {PLATFORM_NAV.map(renderNavItem)}
          </>
        )}
      </nav>

      {/* Footer Nav */}
      <div className="px-3 py-3 border-t border-white/10 space-y-0.5 text-[13px] shrink-0">
        {FOOTER_NAV.map(renderNavItem)}
        <button
          onClick={handleLogout}
          className="w-full flex items-center gap-3 px-3 py-2 rounded-xl text-rose-400 hover:bg-rose-500/15 transition cursor-pointer text-sm"
        >
          <LogOut className="w-4 h-4" /><span>Logout</span>
        </button>
      </div>
    </div>
  );

  return (
    <>
      {/* Desktop sidebar — fixed 256px */}
      <aside className="hidden lg:flex fixed left-0 top-0 h-screen w-64 z-40 flex-col border-r border-white/10 backdrop-blur-xl">
        {sidebarContent}
      </aside>

      {/* Mobile hamburger button */}
      <button
        onClick={() => setMobileOpen(true)}
        className={`lg:hidden fixed top-3 left-3 z-50 p-2.5 rounded-xl border shadow-lg cursor-pointer ${
          dark ? 'bg-slate-900/90 border-slate-700 text-slate-200' : 'bg-white border-slate-300 text-slate-700 shadow-slate-200'
        }`}
        aria-label="Open menu"
      >
        <Menu className="w-5 h-5" />
      </button>

      {/* Mobile drawer backdrop */}
      <AnimatePresence>
        {mobileOpen && (
          <motion.div
            initial={{ opacity: 0 }} animate={{ opacity: 1 }} exit={{ opacity: 0 }}
            onClick={() => setMobileOpen(false)}
            className="lg:hidden fixed inset-0 z-40 bg-black/60 backdrop-blur-sm"
          />
        )}
      </AnimatePresence>

      {/* Mobile drawer */}
      <AnimatePresence>
        {mobileOpen && (
          <motion.aside
            initial={{ x: -280 }} animate={{ x: 0 }} exit={{ x: -280 }}
            transition={{ type: 'spring', stiffness: 300, damping: 30 }}
            className="lg:hidden fixed left-0 top-0 h-screen w-72 z-50 border-r border-white/10 overflow-hidden"
          >
            {sidebarContent}
          </motion.aside>
        )}
      </AnimatePresence>
    </>
  );
}
