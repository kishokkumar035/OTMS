import { useCallback, useEffect, useState } from 'react';
import { CalendarOff, CheckCircle2, XCircle, Search, Download } from 'lucide-react';
import { apiFetch, getToken } from '../../api/client';
import { useTheme } from '../../context/ThemeContext';
import { useToast } from '../../context/ToastContext';

const STATUS_STYLE = {
  PENDING: 'bg-amber-500/15 text-amber-400 border-amber-500/30',
  APPROVED: 'bg-emerald-500/15 text-emerald-400 border-emerald-500/30',
  REJECTED: 'bg-rose-500/15 text-rose-400 border-rose-500/30',
  CANCELLED: 'bg-slate-500/15 text-slate-400 border-slate-500/30',
};

export default function LeaveManagementPage() {
  const [leaves, setLeaves] = useState([]);
  const [status, setStatus] = useState('');
  const [search, setSearch] = useState('');
  const [loading, setLoading] = useState(true);
  const [rejectTarget, setRejectTarget] = useState(null);
  const [rejectReason, setRejectReason] = useState('');
  const { dark } = useTheme();
  const { showToast } = useToast();

  const loadLeaves = useCallback(async () => {
    setLoading(true);
    try {
      const qs = new URLSearchParams();
      if (status) qs.set('status', status);
      if (search) qs.set('search', search);
      const data = await apiFetch(`/api/admin/emp-mgmt/leaves?${qs.toString()}`);
      setLeaves(Array.isArray(data) ? data : []);
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  }, [status, search, showToast]);

  useEffect(() => {
    const t = setTimeout(loadLeaves, 180);
    return () => clearTimeout(t);
  }, [loadLeaves]);

  const handleReview = async (id, decision, remarks = '') => {
    try {
      await apiFetch(`/api/admin/emp-mgmt/leaves/${id}/review`, {
        method: 'POST',
        body: JSON.stringify({ decision, remarks }),
      });
      showToast(`Leave request ${decision.toLowerCase()}.`);
      setRejectTarget(null);
      setRejectReason('');
      await loadLeaves();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const downloadDoc = async (leave) => {
    try {
      const res = await fetch(`/api/admin/emp-mgmt/leaves/${leave.id}/document`, {
        headers: { Authorization: `Bearer ${getToken()}` },
      });
      if (!res.ok) throw new Error('Failed to download document');
      const blob = await res.blob();
      const url = URL.createObjectURL(blob);
      const a = document.createElement('a');
      a.href = url;
      a.download = leave.documentName || 'supporting-document';
      a.click();
      URL.revokeObjectURL(url);
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  return (
    <div className="space-y-6">
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <h1 className="text-2xl font-bold flex items-center gap-2">
            <CalendarOff className="w-6 h-6 text-cyan-400" />
            Leave Management
          </h1>
          <p className="text-xs opacity-65 mt-0.5">
            Review employee leave applications, verify supporting documents, and approve or reject with remarks.
          </p>
        </div>
        <div className="flex gap-2">
          <button
            onClick={async () => {
              try {
                const qs = status ? `?status=${encodeURIComponent(status)}` : '';
                const res = await fetch(`/api/admin/emp-mgmt/exports/leaves-excel${qs}`, {
                  headers: { Authorization: `Bearer ${getToken()}` },
                });
                if (!res.ok) throw new Error('Export failed');
                const blob = await res.blob();
                const url = URL.createObjectURL(blob);
                const a = document.createElement('a');
                a.href = url;
                a.download = 'otms_leaves_report.xlsx';
                a.click();
                URL.revokeObjectURL(url);
                showToast('Leave Excel exported.');
              } catch (err) { showToast(err.message, 'error'); }
            }}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold cursor-pointer"
          >
            <Download className="w-3.5 h-3.5" /> Export Excel
          </button>
          <button
            onClick={async () => {
              try {
                const qs = status ? `?status=${encodeURIComponent(status)}` : '';
                const res = await fetch(`/api/admin/emp-mgmt/exports/leaves-pdf${qs}`, {
                  headers: { Authorization: `Bearer ${getToken()}` },
                });
                if (!res.ok) throw new Error('Export failed');
                const blob = await res.blob();
                const url = URL.createObjectURL(blob);
                const a = document.createElement('a');
                a.href = url;
                a.download = 'otms_leaves_report.pdf';
                a.click();
                URL.revokeObjectURL(url);
                showToast('Leave PDF exported.');
              } catch (err) { showToast(err.message, 'error'); }
            }}
            className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold cursor-pointer"
          >
            <Download className="w-3.5 h-3.5" /> Export PDF
          </button>
        </div>
      </div>

      {/* Filters */}
      <div className={`rounded-2xl border p-4 flex flex-wrap gap-3 items-center ${cardBase}`}>
        <div className="relative flex-1 min-w-[220px]">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search employee name, ID, or department..."
            className={`w-full pl-9 pr-3 py-2 rounded-xl border text-xs outline-none ${
              dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-slate-50 border-slate-300 text-slate-900'
            }`}
          />
        </div>
        <select
          value={status}
          onChange={(e) => setStatus(e.target.value)}
          className={`px-3 py-2 rounded-xl border text-xs ${
            dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'
          }`}
        >
          <option value="">All Statuses</option>
          <option value="PENDING">Pending</option>
          <option value="APPROVED">Approved</option>
          <option value="REJECTED">Rejected</option>
          <option value="CANCELLED">Cancelled</option>
        </select>
      </div>

      {/* Table */}
      <div className={`rounded-2xl border p-5 ${cardBase}`}>
        <div className="overflow-x-auto">
          <table className="w-full text-xs">
            <thead>
              <tr className={dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-700'}>
                <th className="text-left px-3 py-3 rounded-l-xl">Employee</th>
                <th className="text-left px-3 py-3">Leave Type</th>
                <th className="text-left px-3 py-3">Dates &amp; Days</th>
                <th className="text-left px-3 py-3">Reason &amp; Doc</th>
                <th className="text-left px-3 py-3">Status</th>
                <th className="text-right px-3 py-3 rounded-r-xl">Actions</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr><td colSpan={6} className="py-8 text-center opacity-60">Loading leave applications...</td></tr>
              ) : leaves.length === 0 ? (
                <tr><td colSpan={6} className="py-8 text-center opacity-60">No leave applications found.</td></tr>
              ) : (
                leaves.map((l) => (
                  <tr key={l.id} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                    <td className="px-3 py-3">
                      <div className="font-semibold">{l.employeeName}</div>
                      <div className="font-mono text-[11px] opacity-65">{l.employeeCode} • {l.department}</div>
                    </td>
                    <td className="px-3 py-3 font-medium">{l.leaveType}</td>
                    <td className="px-3 py-3 font-mono">
                      <div>{l.startDate} → {l.endDate}</div>
                      <div className="text-[11px] opacity-65">{l.totalDays} day(s)</div>
                    </td>
                    <td className="px-3 py-3 max-w-xs">
                      <p className="line-clamp-2">{l.reason}</p>
                      {l.hasDocument && (
                        <button
                          onClick={() => downloadDoc(l)}
                          className="mt-1 inline-flex items-center gap-1 text-cyan-400 hover:underline cursor-pointer"
                        >
                          <Download className="w-3 h-3" /> {l.documentName}
                        </button>
                      )}
                      {l.adminRemarks && (
                        <div className="mt-1 text-[11px] opacity-70">Remarks: {l.adminRemarks}</div>
                      )}
                    </td>
                    <td className="px-3 py-3">
                      <span className={`px-2.5 py-0.5 rounded-full border font-medium ${STATUS_STYLE[l.status] || ''}`}>
                        {l.status}
                      </span>
                    </td>
                    <td className="px-3 py-3 text-right">
                      {l.status === 'PENDING' ? (
                        <div className="inline-flex gap-1.5">
                          <button
                            onClick={() => handleReview(l.id, 'APPROVED', 'Approved')}
                            className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-emerald-500/15 border border-emerald-500/30 text-emerald-400 hover:bg-emerald-500/25 cursor-pointer"
                          >
                            <CheckCircle2 className="w-3.5 h-3.5" /> Approve
                          </button>
                          <button
                            onClick={() => { setRejectTarget(l); setRejectReason(''); }}
                            className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-rose-500/15 border border-rose-500/30 text-rose-400 hover:bg-rose-500/25 cursor-pointer"
                          >
                            <XCircle className="w-3.5 h-3.5" /> Reject
                          </button>
                        </div>
                      ) : (
                        <span className="opacity-55">Reviewed by {l.reviewedByAdminId || '—'}</span>
                      )}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {rejectTarget && (
        <div className="fixed inset-0 z-50 bg-slate-950/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className={`w-full max-w-md rounded-2xl border p-6 shadow-2xl ${cardBase}`}>
            <h3 className="text-base font-semibold mb-1">Reject Leave Application</h3>
            <p className="text-xs opacity-70 mb-3">
              {rejectTarget.employeeName} ({rejectTarget.employeeCode}) • {rejectTarget.startDate} to {rejectTarget.endDate}
            </p>
            <textarea
              required
              rows={3}
              value={rejectReason}
              onChange={(e) => setRejectReason(e.target.value)}
              placeholder="Enter rejection reason (visible to employee)..."
              className={`w-full px-3 py-2 rounded-xl border text-xs outline-none ${
                dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'
              }`}
            />
            <div className="flex justify-end gap-2 mt-4">
              <button onClick={() => setRejectTarget(null)} className="px-4 py-2 rounded-xl border border-slate-500/30 text-xs cursor-pointer">
                Cancel
              </button>
              <button
                disabled={!rejectReason.trim()}
                onClick={() => handleReview(rejectTarget.id, 'REJECTED', rejectReason)}
                className="px-4 py-2 rounded-xl bg-rose-600 hover:bg-rose-500 text-white text-xs font-semibold cursor-pointer disabled:opacity-50"
              >
                Confirm Rejection
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}
