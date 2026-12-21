import { useCallback, useEffect, useState } from 'react';
import { Bell, CheckCheck, Megaphone, Send, RefreshCw } from 'lucide-react';
import { apiFetch } from '../../api/client';
import { useTheme } from '../../context/ThemeContext';
import { useToast } from '../../context/ToastContext';

export default function AdminNotificationsPage() {
  const [notifications, setNotifications] = useState([]);
  const [unreadCount, setUnreadCount] = useState(0);
  const [title, setTitle] = useState('');
  const [description, setDescription] = useState('');
  const [sending, setSending] = useState(false);
  const { dark } = useTheme();
  const { showToast } = useToast();

  const loadNotifications = useCallback(async () => {
    try {
      const res = await apiFetch('/api/admin/emp-mgmt/notifications');
      setNotifications(res?.notifications || []);
      setUnreadCount(res?.unreadCount || 0);
    } catch (err) {
      showToast(err.message, 'error');
    }
  }, [showToast]);

  useEffect(() => {
    loadNotifications();
    const timer = setInterval(loadNotifications, 8000);
    return () => clearInterval(timer);
  }, [loadNotifications]);

  const markRead = async (id) => {
    try {
      await apiFetch(`/api/admin/emp-mgmt/notifications/${id}/read`, { method: 'PATCH' });
      await loadNotifications();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const markAllRead = async () => {
    try {
      await apiFetch('/api/admin/emp-mgmt/notifications/read-all', { method: 'POST' });
      showToast('All notifications marked as read.');
      await loadNotifications();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const sendAnnouncement = async (e) => {
    e.preventDefault();
    setSending(true);
    try {
      await apiFetch('/api/admin/emp-mgmt/announcements', {
        method: 'POST',
        body: JSON.stringify({ title, description }),
      });
      showToast('Announcement sent to all active employees.');
      setTitle('');
      setDescription('');
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setSending(false);
    }
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  const inputCls = `mt-1 w-full px-3 py-2 rounded-xl border text-xs outline-none focus:ring-2 focus:ring-cyan-500/30 ${
    dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'
  }`;

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold flex items-center gap-2">
            <Bell className="w-6 h-6 text-cyan-400" />
            Admin Notifications
            {unreadCount > 0 && (
              <span className="text-xs px-2.5 py-0.5 rounded-full bg-rose-500 text-white">{unreadCount} unread</span>
            )}
          </h1>
          <p className="text-xs opacity-65 mt-0.5">
            Live alerts for employee check-ins, check-outs, leave applications, cancellations, and failed GPS checks.
          </p>
        </div>
        <div className="flex gap-2">
          <button
            onClick={loadNotifications}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-slate-500/30 text-xs cursor-pointer"
          >
            <RefreshCw className="w-3.5 h-3.5" /> Refresh
          </button>
          <button
            onClick={markAllRead}
            className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-blue-600 hover:bg-blue-500 text-white text-xs font-semibold cursor-pointer"
          >
            <CheckCheck className="w-4 h-4" /> Mark All Read
          </button>
        </div>
      </div>

      {/* Broadcast Announcement */}
      <div className={`rounded-2xl border p-5 ${cardBase}`}>
        <h3 className="text-sm font-semibold flex items-center gap-2 mb-3">
          <Megaphone className="w-4 h-4 text-amber-400" /> Broadcast Employee Announcement
        </h3>
        <form onSubmit={sendAnnouncement} className="grid grid-cols-1 md:grid-cols-3 gap-3 items-end">
          <div>
            <label className="text-xs opacity-75">Announcement Title *</label>
            <input required value={title} onChange={(e) => setTitle(e.target.value)} placeholder="Holiday / Policy Update" className={inputCls} />
          </div>
          <div>
            <label className="text-xs opacity-75">Message *</label>
            <input required value={description} onChange={(e) => setDescription(e.target.value)} placeholder="Details visible in employee notifications..." className={inputCls} />
          </div>
          <button
            type="submit"
            disabled={sending}
            className="inline-flex items-center justify-center gap-1.5 px-4 py-2 rounded-xl bg-gradient-to-r from-cyan-500 to-blue-600 text-white text-xs font-semibold cursor-pointer"
          >
            <Send className="w-3.5 h-3.5" /> {sending ? 'Sending...' : 'Broadcast to Employees'}
          </button>
        </form>
      </div>

      {/* Feed */}
      <div className={`rounded-2xl border p-5 space-y-2.5 ${cardBase}`}>
        {notifications.length === 0 ? (
          <div className="py-10 text-center text-xs opacity-60">No notifications yet.</div>
        ) : (
          notifications.map((n) => (
            <div
              key={n.id}
              className={`rounded-xl border p-3.5 flex items-start justify-between gap-4 transition ${
                n.read
                  ? dark ? 'border-slate-800/70 opacity-70' : 'border-slate-200 opacity-75'
                  : 'border-cyan-500/40 bg-cyan-500/10'
              }`}
            >
              <div>
                <div className="flex items-center gap-2">
                  <span className={`text-[10px] font-bold px-2 py-0.5 rounded-full ${
                    n.category === 'VERIFICATION_FAILED'
                      ? 'bg-rose-500/20 text-rose-400'
                      : n.category?.startsWith('LEAVE')
                      ? 'bg-amber-500/20 text-amber-400'
                      : 'bg-emerald-500/20 text-emerald-400'
                  }`}>
                    {n.category}
                  </span>
                  <span className="font-semibold text-sm">{n.title}</span>
                </div>
                <p className="text-xs opacity-80 mt-1">{n.description}</p>
                <div className="text-[11px] opacity-55 mt-1 font-mono">{new Date(n.createdAt).toLocaleString()}</div>
              </div>
              {!n.read && (
                <button
                  onClick={() => markRead(n.id)}
                  className="shrink-0 px-2.5 py-1 rounded-lg border border-cyan-500/30 text-cyan-400 text-[11px] hover:bg-cyan-500/15 cursor-pointer"
                >
                  Mark Read
                </button>
              )}
            </div>
          ))
        )}
      </div>
    </div>
  );
}
