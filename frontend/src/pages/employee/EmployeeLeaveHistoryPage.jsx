import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { ClipboardList, Plus, XCircle } from 'lucide-react';
import { empApiFetch } from '../../api/client';
import { useTheme } from '../../context/ThemeContext';
import { useToast } from '../../context/ToastContext';

const BADGE = {
  PENDING: 'bg-amber-500/15 text-amber-400 border-amber-500/30',
  APPROVED: 'bg-emerald-500/15 text-emerald-400 border-emerald-500/30',
  REJECTED: 'bg-rose-500/15 text-rose-400 border-rose-500/30',
  CANCELLED: 'bg-slate-500/15 text-slate-400 border-slate-500/30',
};

export default function EmployeeLeaveHistoryPage() {
  const [leaves, setLeaves] = useState([]);
  const [loading, setLoading] = useState(true);
  const { dark } = useTheme();
  const { showToast } = useToast();

  const loadLeaves = useCallback(async () => {
    setLoading(true);
    try {
      const data = await empApiFetch('/api/employee/leave/history');
      setLeaves(Array.isArray(data) ? data : []);
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  }, [showToast]);

  useEffect(() => {
    loadLeaves();
  }, [loadLeaves]);

  const handleCancel = async (id) => {
    try {
      await empApiFetch(`/api/employee/leave/${id}/cancel`, { method: 'POST' });
      showToast('Leave request cancelled.');
      await loadLeaves();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold flex items-center gap-2">
            <ClipboardList className="w-6 h-6 text-emerald-400" />
            My Leave History
          </h1>
          <p className="text-xs opacity-65 mt-0.5">Track approval status, admin remarks, or cancel pending requests.</p>
        </div>
        <Link
          to="/employee/leave/apply"
          className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold"
        >
          <Plus className="w-4 h-4" /> New Leave Request
        </Link>
      </div>

      <div className={`rounded-2xl border p-5 ${cardBase}`}>
        <div className="overflow-x-auto">
          <table className="w-full text-xs">
            <thead>
              <tr className={dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-700'}>
                <th className="text-left px-3 py-3 rounded-l-xl">Leave Type</th>
                <th className="text-left px-3 py-3">Date Range</th>
                <th className="text-left px-3 py-3">Days</th>
                <th className="text-left px-3 py-3">Reason</th>
                <th className="text-left px-3 py-3">Status</th>
                <th className="text-left px-3 py-3">Admin Remarks</th>
                <th className="text-right px-3 py-3 rounded-r-xl">Action</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr><td colSpan={7} className="py-8 text-center opacity-60">Loading leave history...</td></tr>
              ) : leaves.length === 0 ? (
                <tr><td colSpan={7} className="py-8 text-center opacity-60">You have not submitted any leave applications yet.</td></tr>
              ) : (
                leaves.map((l) => (
                  <tr key={l.id} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                    <td className="px-3 py-3 font-medium">{l.leaveType}</td>
                    <td className="px-3 py-3 font-mono">{l.startDate} → {l.endDate}</td>
                    <td className="px-3 py-3 font-mono">{l.totalDays}</td>
                    <td className="px-3 py-3 max-w-xs">{l.reason}</td>
                    <td className="px-3 py-3">
                      <span className={`px-2.5 py-0.5 rounded-full border font-medium ${BADGE[l.status] || ''}`}>
                        {l.status}
                      </span>
                    </td>
                    <td className="px-3 py-3 opacity-80">{l.adminRemarks || '—'}</td>
                    <td className="px-3 py-3 text-right">
                      {l.status === 'PENDING' ? (
                        <button
                          onClick={() => handleCancel(l.id)}
                          className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg border border-rose-500/30 text-rose-400 hover:bg-rose-500/15 cursor-pointer"
                        >
                          <XCircle className="w-3.5 h-3.5" /> Cancel
                        </button>
                      ) : (
                        <span className="opacity-45">—</span>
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
