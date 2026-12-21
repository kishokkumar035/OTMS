import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { AnimatePresence, motion } from 'framer-motion';
import {
  Search, LayoutDashboard, CalendarCheck, Users, BarChart3,
  BookOpen, Settings, History, Info, ScanLine, ArrowRight,
  MapPin, ClipboardCheck, CalendarOff, Bell, KeyRound, LocateFixed, FileSpreadsheet
} from 'lucide-react';
import { useTheme } from '../context/ThemeContext';

const COMMANDS = [
  { label: 'Dashboard', path: '/', icon: LayoutDashboard, hint: '3D Overview & KPIs' },
  { label: 'Attendance Table', path: '/attendance', icon: CalendarCheck, hint: 'Mark daily attendance' },
  { label: 'Smart Check-In Kiosk', path: '/kiosk', icon: ScanLine, hint: 'Live 1-click check-in' },
  { label: 'Employee Management', path: '/employees', icon: Users, hint: 'Staff, portal access & locations' },
  { label: 'Attendance Management', path: '/attendance-management', icon: ClipboardCheck, hint: 'GPS verification & manual audit' },
  { label: 'Location Management', path: '/locations', icon: MapPin, hint: 'Workplaces & 30m geofences' },
  { label: 'Leave Management', path: '/leaves', icon: CalendarOff, hint: 'Approve or reject leave requests' },
  { label: 'Admin Notifications', path: '/admin-notifications', icon: Bell, hint: 'Real-time check-in & leave alerts' },
  { label: 'Attendance Reports (GPS)', path: '/attendance-reports', icon: FileSpreadsheet, hint: 'GPS hours, status & CSV export' },
  { label: 'Employee Access Management', path: '/access-management', icon: KeyRound, hint: 'Provision IDs, passwords & status' },
  { label: 'My Attendance (Admin Self)', path: '/my-attendance', icon: LocateFixed, hint: 'Admin GPS check-in & history' },
  { label: 'Reports & CSV Export', path: '/reports', icon: BarChart3, hint: 'Classic OTMS reports' },
  { label: 'Total Attendance', path: '/total-attendance', icon: BookOpen, hint: 'Monthly % & history' },
  { label: 'Settings & Cleanup', path: '/settings', icon: Settings, hint: 'Company & shift config' },
  { label: 'Cleanup History', path: '/cleanup-history', icon: History, hint: 'Admin audit logs' },
  { label: 'About OTMS', path: '/about', icon: Info, hint: 'Company & version info' },
];

export default function CommandPalette({ open, onClose }) {
  const [query, setQuery] = useState('');
  const navigate = useNavigate();
  const { dark } = useTheme();

  useEffect(() => {
    if (open) setQuery('');
  }, [open]);

  const filtered = COMMANDS.filter(
    (c) =>
      c.label.toLowerCase().includes(query.toLowerCase()) ||
      c.hint.toLowerCase().includes(query.toLowerCase())
  );

  const go = (path) => {
    navigate(path);
    onClose();
  };

  return (
    <AnimatePresence>
      {open && (
        <motion.div
          initial={{ opacity: 0 }}
          animate={{ opacity: 1 }}
          exit={{ opacity: 0 }}
          onClick={onClose}
          className="fixed inset-0 z-[90] bg-slate-950/70 backdrop-blur-sm flex items-start justify-center pt-24 px-4"
        >
          <motion.div
            initial={{ opacity: 0, y: -16, scale: 0.96 }}
            animate={{ opacity: 1, y: 0, scale: 1 }}
            exit={{ opacity: 0, y: -12, scale: 0.96 }}
            transition={{ type: 'spring', stiffness: 420, damping: 30 }}
            onClick={(e) => e.stopPropagation()}
            className={`w-full max-w-lg rounded-2xl border shadow-2xl overflow-hidden ${
              dark
                ? 'bg-slate-900/95 border-slate-700/80 text-slate-100'
                : 'bg-white border-slate-200 text-slate-900'
            }`}
          >
            <div className={`flex items-center gap-3 px-4 py-3.5 border-b ${dark ? 'border-slate-800' : 'border-slate-200'}`}>
              <Search className="w-4 h-4 text-cyan-400" />
              <input
                autoFocus
                value={query}
                onChange={(e) => setQuery(e.target.value)}
                onKeyDown={(e) => {
                  if (e.key === 'Escape') onClose();
                  if (e.key === 'Enter' && filtered[0]) go(filtered[0].path);
                }}
                placeholder="Jump to any page or module..."
                className="w-full bg-transparent text-sm outline-none placeholder:text-slate-400"
              />
              <kbd className={`text-[10px] px-1.5 py-0.5 rounded border ${dark ? 'border-slate-700 text-slate-400' : 'border-slate-300 text-slate-500'}`}>
                ESC
              </kbd>
            </div>

            <div className="max-h-80 overflow-y-auto p-2 space-y-1">
              {filtered.map((item) => {
                const Icon = item.icon;
                return (
                  <button
                    key={item.path}
                    onClick={() => go(item.path)}
                    className={`w-full flex items-center justify-between px-3 py-2.5 rounded-xl text-left transition ${
                      dark
                        ? 'hover:bg-cyan-500/15 text-slate-200'
                        : 'hover:bg-blue-50 text-slate-800'
                    }`}
                  >
                    <div className="flex items-center gap-3">
                      <div className={`p-2 rounded-lg ${dark ? 'bg-slate-800 text-cyan-400' : 'bg-blue-100/70 text-blue-600'}`}>
                        <Icon className="w-4 h-4" />
                      </div>
                      <div>
                        <div className="text-sm font-medium">{item.label}</div>
                        <div className="text-xs opacity-60">{item.hint}</div>
                      </div>
                    </div>
                    <ArrowRight className="w-4 h-4 opacity-40" />
                  </button>
                );
              })}
              {filtered.length === 0 && (
                <div className="py-8 text-center text-sm opacity-60">No matching modules found.</div>
              )}
            </div>
          </motion.div>
        </motion.div>
      )}
    </AnimatePresence>
  );
}
