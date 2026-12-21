import { useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { CalendarPlus, Upload, Send } from 'lucide-react';
import { empApiFetch } from '../../api/client';
import { useTheme } from '../../context/ThemeContext';
import { getTodayLocal } from '../../api/dateUtils';
import { useToast } from '../../context/ToastContext';

const LEAVE_TYPES = [
  'Casual Leave',
  'Sick Leave',
  'Emergency Leave',
  'Paid Leave',
  'Unpaid Leave',
];

export default function EmployeeApplyLeavePage() {
  const today = getTodayLocal();
  const [leaveType, setLeaveType] = useState('Casual Leave');
  const [startDate, setStartDate] = useState(today);
  const [endDate, setEndDate] = useState(today);
  const [reason, setReason] = useState('');
  const [file, setFile] = useState(null);
  const [submitting, setSubmitting] = useState(false);
  const navigate = useNavigate();
  const { dark } = useTheme();
  const { showToast } = useToast();

  const daysCount = useMemo(() => {
    if (!startDate || !endDate) return 0;
    const s = new Date(startDate);
    const e = new Date(endDate);
    if (e < s) return 0;
    return Math.floor((e - s) / (1000 * 60 * 60 * 24)) + 1;
  }, [startDate, endDate]);

  const handleSubmit = async (e) => {
    e.preventDefault();
    if (daysCount <= 0) {
      showToast('End date must be on or after start date.', 'error');
      return;
    }
    setSubmitting(true);
    try {
      const formData = new FormData();
      formData.append('leaveType', leaveType);
      formData.append('startDate', startDate);
      formData.append('endDate', endDate);
      formData.append('reason', reason);
      if (file) formData.append('document', file);

      await empApiFetch('/api/employee/leave/apply', {
        method: 'POST',
        body: formData,
      });
      showToast('Leave application submitted! Admin has been notified.');
      navigate('/employee/leave/history');
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setSubmitting(false);
    }
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  const inputCls = `mt-1 w-full px-3.5 py-2.5 rounded-xl border text-sm outline-none focus:ring-2 focus:ring-emerald-500/30 ${
    dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'
  }`;

  return (
    <div className="space-y-6 max-w-2xl">
      <div>
        <h1 className="text-2xl font-bold flex items-center gap-2">
          <CalendarPlus className="w-6 h-6 text-emerald-400" />
          Apply for Leave
        </h1>
        <p className="text-xs opacity-65 mt-0.5">
          Submit a leave request for admin review. Overlapping leave requests are automatically prevented.
        </p>
      </div>

      <form onSubmit={handleSubmit} className={`rounded-2xl border p-6 space-y-4 ${cardBase}`}>
        <div>
          <label className="text-xs font-medium opacity-80">Leave Type *</label>
          <select value={leaveType} onChange={(e) => setLeaveType(e.target.value)} className={inputCls}>
            {LEAVE_TYPES.map((t) => <option key={t} value={t}>{t}</option>)}
          </select>
        </div>

        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div>
            <label className="text-xs font-medium opacity-80">Start Date *</label>
            <input type="date" required value={startDate} onChange={(e) => setStartDate(e.target.value)} className={inputCls} />
          </div>
          <div>
            <label className="text-xs font-medium opacity-80">End Date *</label>
            <input type="date" required value={endDate} onChange={(e) => setEndDate(e.target.value)} className={inputCls} />
          </div>
          <div>
            <label className="text-xs font-medium opacity-80">Number of Days</label>
            <input readOnly value={daysCount > 0 ? `${daysCount} day(s)` : 'Invalid range'} className={`${inputCls} opacity-75 font-mono`} />
          </div>
        </div>

        <div>
          <label className="text-xs font-medium opacity-80">Reason *</label>
          <textarea
            required
            rows={4}
            value={reason}
            onChange={(e) => setReason(e.target.value)}
            placeholder="Describe the reason for your leave request..."
            className={inputCls}
          />
        </div>

        <div>
          <label className="text-xs font-medium opacity-80">Supporting Document (Optional, max 5MB)</label>
          <label className={`mt-1 flex items-center gap-3 px-4 py-3 rounded-xl border border-dashed cursor-pointer text-xs ${
            dark ? 'border-slate-700 hover:border-emerald-500/50 bg-slate-950/60' : 'border-slate-300 hover:border-emerald-500 bg-slate-50'
          }`}>
            <Upload className="w-4 h-4 text-emerald-400 shrink-0" />
            <span className="truncate">{file ? file.name : 'Click to attach medical certificate or supporting file'}</span>
            <input type="file" onChange={(e) => setFile(e.target.files?.[0] || null)} className="hidden" />
          </label>
        </div>

        <div className="pt-2 flex justify-end">
          <button
            type="submit"
            disabled={submitting || daysCount <= 0}
            className="inline-flex items-center gap-2 px-6 py-2.5 rounded-xl bg-gradient-to-r from-emerald-500 to-teal-600 text-white text-xs font-semibold shadow-lg shadow-emerald-500/20 cursor-pointer disabled:opacity-50"
          >
            <Send className="w-4 h-4" />
            {submitting ? 'Submitting...' : 'Submit Leave Request'}
          </button>
        </div>
      </form>
    </div>
  );
}
