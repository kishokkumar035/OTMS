import { useCallback, useEffect, useState } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import {
  FilePenLine, CheckCircle2, XCircle, AlertCircle, Search, RefreshCw,
  X, Clock, User, Calendar, FileText,
} from 'lucide-react';
import { apiFetch } from '../../api/client';
import { useTheme } from '../../context/ThemeContext';
import { useToast } from '../../context/ToastContext';

function StatusChip({ status }) {
  const map = {
    PENDING: 'bg-amber-500/15 text-amber-400 border-amber-500/30',
    APPROVED: 'bg-emerald-500/15 text-emerald-400 border-emerald-500/30',
    REJECTED: 'bg-rose-500/15 text-rose-400 border-rose-500/30',
  };
  const icons = {
    PENDING: <AlertCircle className="w-3 h-3" />,
    APPROVED: <CheckCircle2 className="w-3 h-3" />,
    REJECTED: <XCircle className="w-3 h-3" />,
  };
  const cls = map[status] || 'bg-slate-500/15 text-slate-400 border-slate-500/30';
  return (
    <span className={`inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full text-[11px] font-semibold border ${cls}`}>
      {icons[status]}
      {status}
    </span>
  );
}

function fmtDate(iso) {
  if (!iso) return '—';
  try { return new Date(iso).toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' }); }
  catch { return iso; }
}

function fmtDateTime(iso) {
  if (!iso) return '—';
  try { return new Date(iso).toLocaleString(); }
  catch { return iso; }
}

export default function AdminCorrectionRequestsPage() {
  const [tab, setTab] = useState('pending'); // pending | all
  const [requests, setRequests] = useState([]);
  const [loading, setLoading] = useState(false);

  // Filters
  const [filterStatus, setFilterStatus] = useState('');
  const [filterEmployee, setFilterEmployee] = useState('');
  const [filterFrom, setFilterFrom] = useState('');
  const [filterTo, setFilterTo] = useState('');

  // Modal state
  const [approveModal, setApproveModal] = useState(null); // request object
  const [rejectModal, setRejectModal] = useState(null);   // request object
  const [approvedCheckIn, setApprovedCheckIn] = useState('');
  const [approvedCheckOut, setApprovedCheckOut] = useState('');
  const [approveRemarks, setApproveRemarks] = useState('');
  const [rejectRemarks, setRejectRemarks] = useState('');
  const [actionBusy, setActionBusy] = useState(false);

  const { dark } = useTheme();
  const { showToast } = useToast();

  const loadRequests = useCallback(async () => {
    setLoading(true);
    try {
      const qs = new URLSearchParams();
      if (tab === 'pending') {
        qs.set('status', 'PENDING');
      } else {
        if (filterStatus) qs.set('status', filterStatus);
        if (filterEmployee) qs.set('employeeCode', filterEmployee);
        if (filterFrom) qs.set('fromDate', filterFrom);
        if (filterTo) qs.set('toDate', filterTo);
      }
      const url = `/api/admin/emp-mgmt/corrections${qs.toString() ? `?${qs.toString()}` : ''}`;
      const res = await apiFetch(url);
      setRequests(Array.isArray(res) ? res : []);
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  }, [tab, filterStatus, filterEmployee, filterFrom, filterTo, showToast]);

  useEffect(() => {
    loadRequests();
  }, [loadRequests]);

  const openApproveModal = (req) => {
    setApproveModal(req);
    setApprovedCheckIn(req.requestedCheckIn || '');
    setApprovedCheckOut(req.requestedCheckOut || '');
    setApproveRemarks('');
  };

  const openRejectModal = (req) => {
    setRejectModal(req);
    setRejectRemarks('');
  };

  const handleApprove = async () => {
    if (!approveModal) return;
    setActionBusy(true);
    try {
      await apiFetch(`/api/admin/emp-mgmt/corrections/${approveModal.id}/review`, {
        method: 'POST',
        body: JSON.stringify({
          decision: 'APPROVED',
          approvedCheckIn: approvedCheckIn || null,
          approvedCheckOut: approvedCheckOut || null,
          remarks: approveRemarks.trim() || null,
        }),
      });
      showToast('Correction request approved.');
      setApproveModal(null);
      await loadRequests();
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setActionBusy(false);
    }
  };

  const handleReject = async () => {
    if (!rejectModal) return;
    if (!rejectRemarks.trim()) {
      showToast('Please enter a rejection reason.', 'error');
      return;
    }
    setActionBusy(true);
    try {
      await apiFetch(`/api/admin/emp-mgmt/corrections/${rejectModal.id}/review`, {
        method: 'POST',
        body: JSON.stringify({
          decision: 'REJECTED',
          remarks: rejectRemarks.trim(),
        }),
      });
      showToast('Correction request rejected.');
      setRejectModal(null);
      await loadRequests();
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setActionBusy(false);
    }
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  const inputCls = `mt-1 w-full px-3 py-2 rounded-xl border text-xs outline-none focus:ring-2 focus:ring-cyan-500/30 ${
    dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'
  }`;

  const modalCardBase = dark
    ? 'bg-slate-900 border-slate-700 text-slate-100'
    : 'bg-white border-slate-200 text-slate-900 shadow-2xl';

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div>
          <h1 className="text-2xl font-bold flex items-center gap-2">
            <FilePenLine className="w-6 h-6 text-cyan-400" />
            Attendance Correction Requests
          </h1>
          <p className="text-xs opacity-65 mt-0.5">
            Review and act on employee attendance correction requests.
          </p>
        </div>
        <button
          onClick={loadRequests}
          disabled={loading}
          className="inline-flex items-center gap-2 px-4 py-2 rounded-xl border border-slate-500/30 text-xs font-medium hover:bg-white/5 disabled:opacity-60 cursor-pointer"
        >
          <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
          Refresh
        </button>
      </div>

      {/* Tabs */}
      <div className="flex gap-2 flex-wrap">
        <button
          onClick={() => setTab('pending')}
          className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border text-xs font-medium cursor-pointer ${
            tab === 'pending'
              ? 'border-amber-500 bg-amber-500/15 text-amber-300'
              : 'border-slate-500/30 hover:bg-white/5'
          }`}
        >
          <AlertCircle className="w-4 h-4 text-amber-400" />
          Pending
          {tab === 'pending' && requests.length > 0 && (
            <span className="ml-1 px-1.5 rounded-full bg-amber-500 text-white text-[10px] font-bold">
              {requests.length}
            </span>
          )}
        </button>
        <button
          onClick={() => setTab('all')}
          className={`inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border text-xs font-medium cursor-pointer ${
            tab === 'all'
              ? 'border-cyan-500 bg-cyan-500/15 text-cyan-300'
              : 'border-slate-500/30 hover:bg-white/5'
          }`}
        >
          <FileText className="w-4 h-4 text-cyan-400" />
          All Requests
        </button>
      </div>

      {/* Filters (All tab only) */}
      {tab === 'all' && (
        <div className={`rounded-2xl border p-4 grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-3 ${cardBase}`}>
          <div>
            <label className="text-[11px] opacity-70">Status</label>
            <select value={filterStatus} onChange={(e) => setFilterStatus(e.target.value)} className={inputCls}>
              <option value="">All Statuses</option>
              <option value="PENDING">Pending</option>
              <option value="APPROVED">Approved</option>
              <option value="REJECTED">Rejected</option>
            </select>
          </div>
          <div>
            <label className="text-[11px] opacity-70">Employee Code</label>
            <div className="relative">
              <Search className="w-3.5 h-3.5 opacity-50 absolute left-3 top-4" />
              <input
                value={filterEmployee}
                onChange={(e) => setFilterEmployee(e.target.value)}
                placeholder="EMP-00001"
                className={`${inputCls} pl-8`}
              />
            </div>
          </div>
          <div>
            <label className="text-[11px] opacity-70">From Date</label>
            <input type="date" value={filterFrom} onChange={(e) => setFilterFrom(e.target.value)} className={inputCls} />
          </div>
          <div>
            <label className="text-[11px] opacity-70">To Date</label>
            <input type="date" value={filterTo} onChange={(e) => setFilterTo(e.target.value)} className={inputCls} />
          </div>
        </div>
      )}

      {/* Request Cards */}
      <div className="space-y-4">
        {loading ? (
          <div className={`rounded-2xl border p-10 text-center text-xs opacity-60 ${cardBase}`}>
            Loading correction requests…
          </div>
        ) : requests.length === 0 ? (
          <div className={`rounded-2xl border p-10 text-center text-xs opacity-55 ${cardBase}`}>
            {tab === 'pending' ? 'No pending correction requests.' : 'No correction requests found.'}
          </div>
        ) : (
          requests.map((req) => (
            <motion.div
              key={req.id}
              initial={{ opacity: 0, y: 6 }}
              animate={{ opacity: 1, y: 0 }}
              className={`rounded-2xl border p-5 ${cardBase}`}
            >
              <div className="flex flex-wrap items-start justify-between gap-4">
                {/* Request details */}
                <div className="space-y-2 flex-1 min-w-0">
                  <div className="flex flex-wrap items-center gap-3">
                    <span className="inline-flex items-center gap-1.5 text-sm font-semibold">
                      <User className="w-4 h-4 text-cyan-400" />
                      {req.employeeCode} · {req.employeeName}
                    </span>
                    <StatusChip status={req.status} />
                  </div>

                  <div className="flex flex-wrap gap-4 text-xs opacity-80">
                    <span className="inline-flex items-center gap-1">
                      <Calendar className="w-3.5 h-3.5" />
                      Date: <strong className="ml-0.5">{req.requestedDate || req.date}</strong>
                    </span>
                    {req.currentStatus && (
                      <span className="inline-flex items-center gap-1">
                        Current Status: <strong className="ml-0.5 capitalize">{req.currentStatus}</strong>
                      </span>
                    )}
                    {req.requestedCheckIn && (
                      <span className="inline-flex items-center gap-1">
                        <Clock className="w-3.5 h-3.5 text-cyan-400" />
                        Req. In: <strong className="ml-0.5">{req.requestedCheckIn}</strong>
                      </span>
                    )}
                    {req.requestedCheckOut && (
                      <span className="inline-flex items-center gap-1">
                        <Clock className="w-3.5 h-3.5 text-teal-400" />
                        Req. Out: <strong className="ml-0.5">{req.requestedCheckOut}</strong>
                      </span>
                    )}
                  </div>

                  {req.reason && (
                    <div className="text-xs opacity-85 italic">
                      &ldquo;{req.reason}&rdquo;
                    </div>
                  )}

                  {req.adminRemarks && (
                    <div className="text-xs opacity-65">
                      Admin: {req.adminRemarks}
                    </div>
                  )}

                  <div className="text-[11px] opacity-50">
                    Submitted: {fmtDateTime(req.submittedAt || req.createdAt)}
                  </div>
                </div>

                {/* Action buttons — only shown for PENDING */}
                {req.status === 'PENDING' && (
                  <div className="flex gap-2 shrink-0">
                    <button
                      onClick={() => openApproveModal(req)}
                      className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold cursor-pointer"
                    >
                      <CheckCircle2 className="w-3.5 h-3.5" />
                      Approve
                    </button>
                    <button
                      onClick={() => openRejectModal(req)}
                      className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border border-rose-500/40 text-rose-400 hover:bg-rose-500/15 text-xs font-semibold cursor-pointer"
                    >
                      <XCircle className="w-3.5 h-3.5" />
                      Reject
                    </button>
                  </div>
                )}
              </div>
            </motion.div>
          ))
        )}
      </div>

      {/* Approve Modal */}
      <AnimatePresence>
        {approveModal && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={() => setApproveModal(null)}
            className="fixed inset-0 z-50 bg-slate-950/70 backdrop-blur-sm flex items-center justify-center p-4"
          >
            <motion.div
              initial={{ opacity: 0, scale: 0.94 }}
              animate={{ opacity: 1, scale: 1 }}
              exit={{ opacity: 0, scale: 0.94 }}
              onClick={(e) => e.stopPropagation()}
              className={`w-full max-w-md rounded-2xl border p-6 shadow-2xl ${modalCardBase}`}
            >
              <div className="flex items-center justify-between mb-5">
                <h3 className="text-base font-semibold flex items-center gap-2">
                  <CheckCircle2 className="w-5 h-5 text-emerald-400" />
                  Approve Correction Request
                </h3>
                <button onClick={() => setApproveModal(null)} className="opacity-70 hover:opacity-100 cursor-pointer">
                  <X className="w-5 h-5" />
                </button>
              </div>

              {/* Request summary */}
              <div className={`rounded-xl border p-3 mb-4 text-xs space-y-1 ${dark ? 'bg-slate-950/50 border-slate-700' : 'bg-slate-50 border-slate-200'}`}>
                <div><span className="opacity-60">Employee:</span> <strong>{approveModal.employeeCode} · {approveModal.employeeName}</strong></div>
                <div><span className="opacity-60">Date:</span> <strong>{approveModal.requestedDate || approveModal.date}</strong></div>
                <div><span className="opacity-60">Reason:</span> {approveModal.reason}</div>
              </div>

              <div className="space-y-3">
                <div>
                  <label className="text-xs font-medium opacity-80">Approved Check-In Time</label>
                  <input
                    type="time"
                    value={approvedCheckIn}
                    onChange={(e) => setApprovedCheckIn(e.target.value)}
                    className={inputCls}
                  />
                </div>
                <div>
                  <label className="text-xs font-medium opacity-80">Approved Check-Out Time</label>
                  <input
                    type="time"
                    value={approvedCheckOut}
                    onChange={(e) => setApprovedCheckOut(e.target.value)}
                    className={inputCls}
                  />
                </div>
                <div>
                  <label className="text-xs font-medium opacity-80">Remarks (optional)</label>
                  <input
                    type="text"
                    value={approveRemarks}
                    onChange={(e) => setApproveRemarks(e.target.value)}
                    placeholder="e.g. Verified with manager"
                    className={inputCls}
                  />
                </div>
              </div>

              <div className="flex gap-3 mt-5">
                <button
                  onClick={handleApprove}
                  disabled={actionBusy}
                  className="flex-1 inline-flex items-center justify-center gap-2 px-4 py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold disabled:opacity-60 cursor-pointer"
                >
                  {actionBusy ? <RefreshCw className="w-4 h-4 animate-spin" /> : <CheckCircle2 className="w-4 h-4" />}
                  Confirm Approve
                </button>
                <button
                  onClick={() => setApproveModal(null)}
                  className={`px-4 py-2.5 rounded-xl border text-xs font-medium cursor-pointer ${dark ? 'border-slate-700 hover:bg-slate-800' : 'border-slate-200 hover:bg-slate-50'}`}
                >
                  Cancel
                </button>
              </div>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>

      {/* Reject Modal */}
      <AnimatePresence>
        {rejectModal && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={() => setRejectModal(null)}
            className="fixed inset-0 z-50 bg-slate-950/70 backdrop-blur-sm flex items-center justify-center p-4"
          >
            <motion.div
              initial={{ opacity: 0, scale: 0.94 }}
              animate={{ opacity: 1, scale: 1 }}
              exit={{ opacity: 0, scale: 0.94 }}
              onClick={(e) => e.stopPropagation()}
              className={`w-full max-w-md rounded-2xl border p-6 shadow-2xl ${modalCardBase}`}
            >
              <div className="flex items-center justify-between mb-5">
                <h3 className="text-base font-semibold flex items-center gap-2">
                  <XCircle className="w-5 h-5 text-rose-400" />
                  Reject Correction Request
                </h3>
                <button onClick={() => setRejectModal(null)} className="opacity-70 hover:opacity-100 cursor-pointer">
                  <X className="w-5 h-5" />
                </button>
              </div>

              {/* Request summary */}
              <div className={`rounded-xl border p-3 mb-4 text-xs space-y-1 ${dark ? 'bg-slate-950/50 border-slate-700' : 'bg-slate-50 border-slate-200'}`}>
                <div><span className="opacity-60">Employee:</span> <strong>{rejectModal.employeeCode} · {rejectModal.employeeName}</strong></div>
                <div><span className="opacity-60">Date:</span> <strong>{rejectModal.requestedDate || rejectModal.date}</strong></div>
                <div><span className="opacity-60">Reason:</span> {rejectModal.reason}</div>
              </div>

              <div>
                <label className="text-xs font-medium opacity-80">Rejection Reason *</label>
                <textarea
                  rows={3}
                  value={rejectRemarks}
                  onChange={(e) => setRejectRemarks(e.target.value)}
                  placeholder="Explain why this request is being rejected…"
                  className={`${inputCls} resize-none`}
                />
              </div>

              <div className="flex gap-3 mt-5">
                <button
                  onClick={handleReject}
                  disabled={actionBusy}
                  className="flex-1 inline-flex items-center justify-center gap-2 px-4 py-2.5 rounded-xl bg-rose-600 hover:bg-rose-500 text-white text-xs font-semibold disabled:opacity-60 cursor-pointer"
                >
                  {actionBusy ? <RefreshCw className="w-4 h-4 animate-spin" /> : <XCircle className="w-4 h-4" />}
                  Confirm Reject
                </button>
                <button
                  onClick={() => setRejectModal(null)}
                  className={`px-4 py-2.5 rounded-xl border text-xs font-medium cursor-pointer ${dark ? 'border-slate-700 hover:bg-slate-800' : 'border-slate-200 hover:bg-slate-50'}`}
                >
                  Cancel
                </button>
              </div>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}
