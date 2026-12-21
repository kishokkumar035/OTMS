import { useEffect, useState } from 'react';
import { motion } from 'framer-motion';
import {
  FilePenLine, Calendar, Clock, Upload, CheckCircle2, XCircle, AlertCircle,
  RefreshCw, ChevronDown,
} from 'lucide-react';
import { empApiFetch } from '../../api/client';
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
    <span className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-semibold border ${cls}`}>
      {icons[status]}
      {status}
    </span>
  );
}

export default function EmployeeCorrectionRequestPage() {
  const [selectedDate, setSelectedDate] = useState(() => {
    const d = new Date();
    d.setDate(d.getDate() - 1);
    return d.toISOString().slice(0, 10);
  });
  const [attendanceForDate, setAttendanceForDate] = useState(null);
  const [attendanceLoading, setAttendanceLoading] = useState(false);
  const [existingRequest, setExistingRequest] = useState(null);
  const [myRequests, setMyRequests] = useState([]);
  const [loading, setLoading] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [reason, setReason] = useState('');
  const [requestedCheckIn, setRequestedCheckIn] = useState('');
  const [requestedCheckOut, setRequestedCheckOut] = useState('');
  // Rename to avoid conflict with the native document global
  const [uploadedDoc, setUploadedDoc] = useState(null);

  const { dark } = useTheme();
  const { showToast } = useToast();

  const today = new Date().toISOString().slice(0, 10);

  const loadMyRequests = async () => {
    setLoading(true);
    try {
      const res = await empApiFetch('/api/employee/correction/my-requests');
      setMyRequests(Array.isArray(res) ? res : []);
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  };

  const loadAttendanceForDate = async () => {
    if (!selectedDate) return;
    setAttendanceLoading(true);
    setAttendanceForDate(null);
    setExistingRequest(null);
    try {
      const [att, req] = await Promise.allSettled([
        empApiFetch(`/api/employee/correction/attendance-for-date/${selectedDate}`),
        empApiFetch(`/api/employee/correction/date/${selectedDate}`),
      ]);
      if (att.status === 'fulfilled') setAttendanceForDate(att.value);
      if (req.status === 'fulfilled') setExistingRequest(req.value);
    } catch {
      // non-critical: may 404 if no record
    } finally {
      setAttendanceLoading(false);
    }
  };

  useEffect(() => {
    loadMyRequests();
  }, []); // eslint-disable-line react-hooks/exhaustive-deps

  useEffect(() => {
    if (selectedDate) loadAttendanceForDate();
  }, [selectedDate]); // eslint-disable-line react-hooks/exhaustive-deps

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (!reason.trim()) {
      showToast('Please enter a reason.', 'error');
      return;
    }
    const formData = new FormData();
    formData.append('date', selectedDate);
    formData.append('reason', reason.trim());
    if (requestedCheckIn) formData.append('requestedCheckIn', requestedCheckIn);
    if (requestedCheckOut) formData.append('requestedCheckOut', requestedCheckOut);
    if (uploadedDoc) formData.append('document', uploadedDoc);

    setSubmitting(true);
    try {
      await empApiFetch('/api/employee/correction/submit', { method: 'POST', body: formData });
      showToast('Correction request submitted successfully.');
      setReason('');
      setRequestedCheckIn('');
      setRequestedCheckOut('');
      setUploadedDoc(null);
      await loadMyRequests();
      await loadAttendanceForDate();
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setSubmitting(false);
    }
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  const inputCls = `mt-1 w-full px-3 py-2 rounded-xl border text-xs outline-none focus:ring-2 focus:ring-emerald-500/30 ${
    dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'
  }`;

  const fmtTime = (iso) => {
    if (!iso) return '—';
    try { return new Date(iso).toLocaleTimeString([], { hour: '2-digit', minute: '2-digit' }); }
    catch { return iso; }
  };

  const fmtDate = (iso) => {
    if (!iso) return '—';
    try { return new Date(iso).toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' }); }
    catch { return iso; }
  };

  const canSubmit = !existingRequest || (existingRequest?.status !== 'PENDING' && existingRequest?.status !== 'APPROVED');

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex items-center justify-between gap-4 flex-wrap">
        <div>
          <h1 className="text-xl font-bold flex items-center gap-2">
            <FilePenLine className="w-5 h-5 text-emerald-400" />
            Attendance Correction Request
          </h1>
          <p className="text-xs opacity-60 mt-0.5">
            Request a correction for a past attendance record. Admin will review and approve.
          </p>
        </div>
      </div>

      {/* Section 1: Submit Correction */}
      <motion.div
        initial={{ opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        className={`rounded-2xl border p-5 ${cardBase}`}
      >
        <h2 className="text-sm font-semibold mb-4 flex items-center gap-2">
          <Calendar className="w-4 h-4 text-emerald-400" />
          Submit Correction Request
        </h2>

        {/* Date Picker */}
        <div className="mb-4">
          <label className="text-xs font-medium opacity-80">Select Date</label>
          <input
            type="date"
            value={selectedDate}
            max={today}
            onChange={(e) => setSelectedDate(e.target.value)}
            className={inputCls}
          />
        </div>

        {/* Attendance for selected date */}
        {attendanceLoading ? (
          <div className="py-4 text-center text-xs opacity-60">Loading attendance data…</div>
        ) : attendanceForDate ? (
          <div className={`rounded-xl border p-4 mb-4 ${dark ? 'bg-slate-950/50 border-slate-700' : 'bg-slate-50 border-slate-200'}`}>
            <div className="text-xs font-semibold opacity-70 mb-2">Attendance on {selectedDate}</div>
            <div className="flex flex-wrap gap-3 items-center">
              <StatusChip status={(attendanceForDate.status || 'UNKNOWN').toUpperCase()} />
              <span className="inline-flex items-center gap-1 text-xs opacity-80">
                <Clock className="w-3.5 h-3.5" />
                Check-In: <strong>{fmtTime(attendanceForDate.checkInTime)}</strong>
              </span>
              <span className="inline-flex items-center gap-1 text-xs opacity-80">
                <Clock className="w-3.5 h-3.5" />
                Check-Out: <strong>{fmtTime(attendanceForDate.checkOutTime)}</strong>
              </span>
            </div>
          </div>
        ) : selectedDate ? (
          <div className={`rounded-xl border p-3 mb-4 text-xs opacity-70 ${dark ? 'border-slate-700 bg-slate-950/40' : 'border-slate-200 bg-slate-50'}`}>
            No attendance record found for {selectedDate}.
          </div>
        ) : null}

        {/* Existing request info or form */}
        {existingRequest ? (
          <div>
            {existingRequest.status === 'PENDING' && (
              <div className="rounded-xl border border-amber-500/30 bg-amber-500/10 p-4 text-xs text-amber-300 flex items-start gap-2">
                <AlertCircle className="w-4 h-4 shrink-0 mt-0.5" />
                <div>
                  <div className="font-semibold">Correction request pending for this date</div>
                  <div className="opacity-80 mt-0.5">Your request is under admin review. You cannot submit another until this is resolved.</div>
                </div>
              </div>
            )}
            {existingRequest.status === 'APPROVED' && (
              <div className="rounded-xl border border-emerald-500/30 bg-emerald-500/10 p-4 text-xs text-emerald-300 flex items-start gap-2">
                <CheckCircle2 className="w-4 h-4 shrink-0 mt-0.5" />
                <div>
                  <div className="font-semibold">Request approved</div>
                  {existingRequest.adminRemarks && (
                    <div className="opacity-80 mt-0.5">Admin remarks: {existingRequest.adminRemarks}</div>
                  )}
                </div>
              </div>
            )}
            {existingRequest.status === 'REJECTED' && (
              <div className="rounded-xl border border-rose-500/30 bg-rose-500/10 p-4 text-xs text-rose-300 flex items-start gap-2">
                <XCircle className="w-4 h-4 shrink-0 mt-0.5" />
                <div>
                  <div className="font-semibold">Request rejected</div>
                  {existingRequest.adminRemarks && (
                    <div className="opacity-80 mt-0.5">Admin remarks: {existingRequest.adminRemarks}</div>
                  )}
                  <div className="mt-2 opacity-70">You may submit a new request for this date.</div>
                </div>
              </div>
            )}
          </div>
        ) : null}

        {/* Submission form — shown when no blocking request exists */}
        {canSubmit && (
          <form onSubmit={handleSubmit} className="mt-4 space-y-4">
            <div>
              <label className="text-xs font-medium opacity-80">Reason for Correction *</label>
              <textarea
                rows={3}
                value={reason}
                onChange={(e) => setReason(e.target.value)}
                placeholder="e.g. I was present but forgot to check-in. Official client visit outside office."
                className={`${inputCls} resize-none`}
              />
            </div>

            <div className="grid grid-cols-1 sm:grid-cols-2 gap-3">
              <div>
                <label className="text-xs font-medium opacity-80">Requested Check-In Time (optional)</label>
                <input
                  type="time"
                  value={requestedCheckIn}
                  onChange={(e) => setRequestedCheckIn(e.target.value)}
                  className={inputCls}
                />
              </div>
              <div>
                <label className="text-xs font-medium opacity-80">Requested Check-Out Time (optional)</label>
                <input
                  type="time"
                  value={requestedCheckOut}
                  onChange={(e) => setRequestedCheckOut(e.target.value)}
                  className={inputCls}
                />
              </div>
            </div>

            <div>
              <label className="text-xs font-medium opacity-80">Supporting Document (optional)</label>
              <div className={`mt-1 flex items-center gap-3 px-3 py-2.5 rounded-xl border border-dashed cursor-pointer ${
                dark ? 'border-slate-600 bg-slate-950/40 hover:bg-slate-800/40' : 'border-slate-300 bg-slate-50 hover:bg-slate-100'
              }`}>
                <Upload className="w-4 h-4 opacity-50 shrink-0" />
                <label className="flex-1 text-xs cursor-pointer">
                  {uploadedDoc ? uploadedDoc.name : 'Click to upload (PDF, JPG, PNG)'}
                  <input
                    type="file"
                    accept=".pdf,.jpg,.jpeg,.png"
                    className="hidden"
                    onChange={(e) => setUploadedDoc(e.target.files?.[0] || null)}
                  />
                </label>
                {uploadedDoc && (
                  <button type="button" onClick={() => setUploadedDoc(null)} className="text-xs text-rose-400 opacity-80 hover:opacity-100">
                    Remove
                  </button>
                )}
              </div>
            </div>

            <button
              type="submit"
              disabled={submitting}
              className="w-full sm:w-auto inline-flex items-center gap-2 px-5 py-2.5 rounded-xl bg-gradient-to-r from-emerald-500 to-teal-600 text-white text-xs font-semibold shadow-lg shadow-emerald-500/20 disabled:opacity-60 cursor-pointer"
            >
              {submitting ? <RefreshCw className="w-4 h-4 animate-spin" /> : <FilePenLine className="w-4 h-4" />}
              {submitting ? 'Submitting…' : 'Submit Correction Request'}
            </button>
          </form>
        )}
      </motion.div>

      {/* Section 2: My Correction Request History */}
      <motion.div
        initial={{ opacity: 0, y: 10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ delay: 0.1 }}
        className={`rounded-2xl border p-5 ${cardBase}`}
      >
        <div className="flex items-center justify-between mb-4">
          <h2 className="text-sm font-semibold flex items-center gap-2">
            <ChevronDown className="w-4 h-4 text-emerald-400" />
            My Correction Request History
          </h2>
          <button
            onClick={loadMyRequests}
            disabled={loading}
            className="inline-flex items-center gap-1 text-xs text-emerald-400 hover:underline disabled:opacity-60 cursor-pointer"
          >
            <RefreshCw className={`w-3.5 h-3.5 ${loading ? 'animate-spin' : ''}`} />
            Refresh
          </button>
        </div>

        {loading ? (
          <div className="py-6 text-center text-xs opacity-60">Loading requests…</div>
        ) : myRequests.length === 0 ? (
          <div className="py-8 text-center text-xs opacity-55">No correction requests submitted yet.</div>
        ) : (
          <>
            {/* Desktop table */}
            <div className="hidden md:block overflow-x-auto">
              <table className="w-full text-xs">
                <thead>
                  <tr className={dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-700'}>
                    <th className="text-left px-3 py-3 rounded-l-xl">Date</th>
                    <th className="text-left px-3 py-3">Status</th>
                    <th className="text-left px-3 py-3">Reason</th>
                    <th className="text-left px-3 py-3">Admin Remarks</th>
                    <th className="text-left px-3 py-3 rounded-r-xl">Submitted On</th>
                  </tr>
                </thead>
                <tbody>
                  {myRequests.map((r) => (
                    <tr
                      key={r.id}
                      className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}
                    >
                      <td className="px-3 py-3 font-mono">{r.requestedDate || r.date || '—'}</td>
                      <td className="px-3 py-3">
                        <StatusChip status={r.status} />
                      </td>
                      <td className="px-3 py-3 max-w-xs">
                        <span className="line-clamp-2 opacity-85">{r.reason}</span>
                      </td>
                      <td className="px-3 py-3 opacity-70">{r.adminRemarks || '—'}</td>
                      <td className="px-3 py-3 opacity-70 font-mono">{fmtDate(r.submittedAt || r.createdAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>

            {/* Mobile cards */}
            <div className="md:hidden space-y-3">
              {myRequests.map((r) => (
                <div
                  key={r.id}
                  className={`rounded-xl border p-4 ${dark ? 'border-slate-700 bg-slate-950/40' : 'border-slate-200 bg-slate-50'}`}
                >
                  <div className="flex items-center justify-between mb-2">
                    <span className="font-mono text-xs font-semibold">{r.requestedDate || r.date || '—'}</span>
                    <StatusChip status={r.status} />
                  </div>
                  <div className="text-xs opacity-80 mb-1">{r.reason}</div>
                  {r.adminRemarks && (
                    <div className="text-xs opacity-60 italic">Remarks: {r.adminRemarks}</div>
                  )}
                  <div className="text-[11px] opacity-50 mt-1">{fmtDate(r.submittedAt || r.createdAt)}</div>
                </div>
              ))}
            </div>
          </>
        )}
      </motion.div>
    </div>
  );
}
