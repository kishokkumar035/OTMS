import { useEffect, useRef, useState } from 'react';
import { BrowserRouter, Navigate, Route, Routes, useLocation, useNavigate } from 'react-router-dom';
import { AnimatePresence, motion } from 'framer-motion';
import {
  apiFetch, clearAuth, getEmpToken, getStoredEmpUser, getStoredUser, getToken,
} from './api/client';
import { ThemeProvider, useTheme } from './context/ThemeContext';
import { ToastProvider, useToast } from './context/ToastContext';
import Sidebar from './components/Sidebar';
import CommandPalette from './components/CommandPalette';
import EmployeeLayout from './components/EmployeeLayout';

// Admin Pages
import LoginPage from './pages/LoginPage';
import AdminRegisterPage from './pages/AdminRegisterPage';
import DashboardPage from './pages/DashboardPage';
import AttendancePage from './pages/AttendancePage';
import KioskPage from './pages/KioskPage';
import EmployeesPage from './pages/EmployeesPage';
import ReportsPage from './pages/ReportsPage';
import TotalAttendancePage from './pages/TotalAttendancePage';
import SettingsPage from './pages/SettingsPage';
import AboutPage from './pages/AboutPage';
import AttendanceManagementPage from './pages/admin/AttendanceManagementPage';
import LocationManagementPage from './pages/admin/LocationManagementPage';
import LeaveManagementPage from './pages/admin/LeaveManagementPage';
import AdminNotificationsPage from './pages/admin/AdminNotificationsPage';
import AdminAttendanceReportsPage from './pages/admin/AdminAttendanceReportsPage';
import EmployeeAccessPage from './pages/admin/EmployeeAccessPage';
import AdminSelfAttendancePage from './pages/admin/AdminSelfAttendancePage';
import PlatformTenantsPage from './pages/admin/PlatformTenantsPage';

import EmployeeCorrectionRequestPage from './pages/employee/EmployeeCorrectionRequestPage';
import AdminCorrectionRequestsPage from './pages/admin/AdminCorrectionRequestsPage';

// Employee Portal Pages
import EmployeeLoginPage from './pages/employee/EmployeeLoginPage';
import EmployeeDashboardPage from './pages/employee/EmployeeDashboardPage';
import EmployeeAttendancePage from './pages/employee/EmployeeAttendancePage';
import EmployeeApplyLeavePage from './pages/employee/EmployeeApplyLeavePage';
import EmployeeLeaveHistoryPage from './pages/employee/EmployeeLeaveHistoryPage';
import EmployeeProfilePage from './pages/employee/EmployeeProfilePage';
import EmployeeNotificationsPage from './pages/employee/EmployeeNotificationsPage';
import EmployeeSalaryComingSoonPage from './pages/employee/EmployeeSalaryComingSoonPage';

// ── Admin session timeout: 1 hour of inactivity ───────────────────────────
const SESSION_TIMEOUT_MS = 60 * 60 * 1000; // 1 hour
const WARN_BEFORE_MS     = 5 * 60 * 1000;  // warn 5 min before

function useAdminSessionTimeout(isLoggedIn) {
  const navigate  = useNavigate();
  const { showToast } = useToast();
  const timerRef  = useRef(null);
  const warnRef   = useRef(null);

  useEffect(() => {
    if (!isLoggedIn) return;

    const reset = () => {
      clearTimeout(timerRef.current);
      clearTimeout(warnRef.current);

      warnRef.current = setTimeout(() => {
        showToast('Your session will expire in 5 minutes due to inactivity.', 'error');
      }, SESSION_TIMEOUT_MS - WARN_BEFORE_MS);

      timerRef.current = setTimeout(() => {
        clearAuth();
        navigate('/login');
        showToast('Session expired after 1 hour of inactivity. Please log in again.', 'error');
      }, SESSION_TIMEOUT_MS);
    };

    const events = ['mousemove', 'keydown', 'click', 'scroll', 'touchstart'];
    events.forEach((e) => window.addEventListener(e, reset, { passive: true }));
    reset(); // start timer on mount

    return () => {
      clearTimeout(timerRef.current);
      clearTimeout(warnRef.current);
      events.forEach((e) => window.removeEventListener(e, reset));
    };
  }, [isLoggedIn, navigate, showToast]);
}

function AuthenticatedLayout({ user }) {
  const [companyName, setCompanyName] = useState('OTMS');
  const [paletteOpen, setPaletteOpen] = useState(false);
  const { dark } = useTheme();
  const location = useLocation();

  useAdminSessionTimeout(true);

  useEffect(() => {
    apiFetch('/api/settings').then((s) => { if (s?.companyName) setCompanyName(s.companyName); }).catch(() => {});
  }, []);

  useEffect(() => {
    const onKeyDown = (e) => {
      if ((e.ctrlKey || e.metaKey) && e.key.toLowerCase() === 'k') {
        e.preventDefault();
        setPaletteOpen((v) => !v);
      }
    };
    window.addEventListener('keydown', onKeyDown);
    return () => window.removeEventListener('keydown', onKeyDown);
  }, []);

  return (
    <div className={`min-h-screen flex transition-colors duration-300 ${
      dark ? 'bg-slate-950 text-slate-100' : 'bg-slate-100 text-slate-900'
    }`}>
      <Sidebar user={user} companyName={companyName} onOpenPalette={() => setPaletteOpen(true)} />
      <CommandPalette open={paletteOpen} onClose={() => setPaletteOpen(false)} />

      {/* Desktop: offset for 256px fixed sidebar. Mobile: add top padding for hamburger */}
      <div className="flex-1 flex flex-col min-h-screen lg:ml-64 pt-14 lg:pt-0">
        <main className="flex-1 p-4 sm:p-5 lg:p-6 max-w-7xl w-full mx-auto">
          <AnimatePresence mode="wait">
            <motion.div
              key={location.pathname}
              initial={{ opacity: 0, y: 8 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: -6 }}
              transition={{ duration: 0.18 }}
            >
              <Routes location={location}>
                <Route path="/" element={<DashboardPage />} />
                <Route path="/attendance" element={<AttendancePage />} />
                <Route path="/kiosk" element={<KioskPage />} />
                <Route path="/employees" element={<EmployeesPage />} />
                <Route path="/attendance-management" element={<AttendanceManagementPage />} />
                <Route path="/locations" element={<LocationManagementPage />} />
                <Route path="/leaves" element={<LeaveManagementPage />} />
                <Route path="/admin-notifications" element={<AdminNotificationsPage />} />
                <Route path="/attendance-reports" element={<AdminAttendanceReportsPage />} />
                <Route path="/access-management" element={<EmployeeAccessPage />} />
                <Route path="/my-attendance" element={<AdminSelfAttendancePage />} />
                <Route path="/correction-requests" element={<AdminCorrectionRequestsPage />} />
                <Route path="/reports" element={<ReportsPage />} />
                <Route path="/total-attendance" element={<TotalAttendancePage />} />
                <Route path="/settings" element={<SettingsPage user={user} onSettingsSaved={(s) => s?.companyName && setCompanyName(s.companyName)} />} />
                <Route path="/about" element={<AboutPage user={user} />} />
                {(user?.role === 'super_admin' || user?.role === 'platform_owner') && (
                  <Route path="/platform/tenants" element={<PlatformTenantsPage />} />
                )}
                <Route path="*" element={<Navigate to="/" replace />} />
              </Routes>
            </motion.div>
          </AnimatePresence>
        </main>

        <footer className={`py-3 px-6 text-center text-xs border-t ${
          dark ? 'border-slate-800/80 text-slate-500' : 'border-slate-200 text-slate-500'
        }`}>
          © {new Date().getFullYear()} {companyName} — Office Time Management System
        </footer>
      </div>
    </div>
  );
}

function AppRoutes() {
  const [user, setUser]       = useState(() => getStoredUser());
  const [empUser, setEmpUser] = useState(() => getStoredEmpUser());
  const hasAdminToken = Boolean(getToken());
  const hasEmpToken   = Boolean(getEmpToken());

  return (
    <Routes>
      {/* Employee Portal */}
      <Route path="/employee/login" element={<EmployeeLoginPage onLogin={(u) => setEmpUser(u)} />} />
      <Route path="/employee/*" element={hasEmpToken ? <EmployeeLayout employee={empUser} /> : <Navigate to="/employee/login" replace />}>
        <Route path="dashboard"    element={<EmployeeDashboardPage />} />
        <Route path="attendance"   element={<EmployeeAttendancePage />} />
        <Route path="leave/apply"  element={<EmployeeApplyLeavePage />} />
        <Route path="leave/history" element={<EmployeeLeaveHistoryPage />} />
        <Route path="profile"      element={<EmployeeProfilePage />} />
        <Route path="notifications" element={<EmployeeNotificationsPage />} />
        <Route path="salary"       element={<EmployeeSalaryComingSoonPage />} />
        <Route path="correction"   element={<EmployeeCorrectionRequestPage />} />
        <Route path="*"            element={<Navigate to="/employee/dashboard" replace />} />
      </Route>

      {/* Admin */}
      <Route path="/login"    element={<LoginPage onLogin={(u) => setUser(u)} />} />
      <Route path="/register" element={<AdminRegisterPage onRegistered={(u) => setUser(u)} />} />
      <Route path="/*"        element={hasAdminToken ? <AuthenticatedLayout user={user} /> : <Navigate to="/login" replace />} />
    </Routes>
  );
}

export default function App() {
  return (
    <ThemeProvider>
      <ToastProvider>
        <BrowserRouter>
          <AppRoutes />
        </BrowserRouter>
      </ToastProvider>
    </ThemeProvider>
  );
}
