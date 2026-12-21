import { useCallback, useEffect, useState } from 'react';
import { Bell, CheckCircle2 } from 'lucide-react';
import { empApiFetch } from '../../api/client';
import { useTheme } from '../../context/ThemeContext';
import { useToast } from '../../context/ToastContext';

export default function EmployeeNotificationsPage() {
  const [notifications, setNotifications] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [loading, setLoading] = useState(true);
  const { dark } = useTheme();
  const { showToast } = useToast();

  const loadNotifications = useCallback(async () => {
    setLoading(true);
    try {
      const res = await empApiFetch('/api/employee/notifications');
      setNotifications(res?.notifications || []);
      setUnreadCount(res?.unreadCount || 0);
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  }, [showToast]);

  useEffect(() => {
    loadNotifications();
  }, [loadNotifications]);

  const markRead = async (id) => {
    try {
      await empApiFetch(`/api/employee/notifications/${id}/read`, { method: 'PATCH' });
      await loadNotifications();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold flex items-center gap-2">
          <Bell className="w-6 h-6 text-emerald-400" />
          My Notifications
          {unreadCount > 0 && (
            <span className="text-xs px-2.5 py-0.5 rounded-full bg-emerald-500 text-white">{unreadCount} unread</span>
          )}
        </h1>
        <p className="text-xs opacity-65 mt-0.5">
          Check-in/out confirmations, leave decisions, attendance corrections, and company announcements.
        </p>
      </div>

      <div className={`rounded-2xl border p-5 space-y-3 ${cardBase}`}>
        {loading ? (
          <div className="py-10 text-center text-xs opacity-60">Loading notifications...</div>
        ) : notifications.length === 0 ? (
          <div className="py-10 text-center text-xs opacity-60">No notifications yet.</div>
        ) : (
          notifications.map((n) => (
            <div
              key={n.id}
              className={`rounded-xl border p-4 flex items-start justify-between gap-4 ${
                n.read
                  ? dark ? 'border-slate-800/70 opacity-70' : 'border-slate-200 opacity-75'
                  : 'border-emerald-500/40 bg-emerald-500/10'
              }`}
            >
              <div>
                <div className="flex items-center gap-2">
                  <span className="text-[10px] font-bold px-2 py-0.5 rounded-full bg-emerald-500/20 text-emerald-400">
                    {n.category}
                  </span>
                  <h4 className="font-semibold text-sm">{n.title}</h4>
                </div>
                <p className="text-xs opacity-80 mt-1">{n.description}</p>
                <div className="text-[11px] opacity-55 mt-1.5 font-mono">{new Date(n.createdAt).toLocaleString()}</div>
              </div>
              {!n.read && (
                <button
                  onClick={() => markRead(n.id)}
                  className="shrink-0 inline-flex items-center gap-1 px-3 py-1.5 rounded-lg border border-emerald-500/30 text-emerald-400 text-[11px] hover:bg-emerald-500/15 cursor-pointer"
                >
                  <CheckCircle2 className="w-3.5 h-3.5" /> Mark Read
                </button>
              )}
            </div>
          ))
        )}
      </div>
    </div>
  );
}
