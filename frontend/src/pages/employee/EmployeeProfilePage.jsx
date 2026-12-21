import { useCallback, useEffect, useState } from 'react';
import { User, Save, KeyRound, Lock } from 'lucide-react';
import { empApiFetch } from '../../api/client';
import { useTheme } from '../../context/ThemeContext';
import { useToast } from '../../context/ToastContext';

export default function EmployeeProfilePage() {
  const [core, setCore] = useState(null);
  const [form, setForm] = useState({
    personalEmail: '',
    personalPhone: '',
    emergencyContactName: '',
    emergencyContactPhone: '',
    addressLine: '',
    bio: '',
    theme: 'dark',
    emailNotifications: true,
    portalNotifications: true,
  });
  const [pwForm, setPwForm] = useState({ currentPassword: '', newPassword: '', confirmPassword: '', otp: '', verificationToken: '' });
  const [otpStep, setOtpStep] = useState('idle'); // idle | sent | verified
  const [maskedEmail, setMaskedEmail] = useState('');
  const [cooldown, setCooldown] = useState(0);
  const [pwBusy, setPwBusy] = useState(false);
  const [loading, setLoading] = useState(true);
  const { dark } = useTheme();
  const { showToast } = useToast();

  const loadProfile = useCallback(async () => {
    setLoading(true);
    try {
      const res = await empApiFetch('/api/employee/me');
      setCore(res.employee);
      setForm({
        personalEmail: res.personal?.personalEmail || '',
        personalPhone: res.personal?.personalPhone || '',
        emergencyContactName: res.personal?.emergencyContactName || '',
        emergencyContactPhone: res.personal?.emergencyContactPhone || '',
        addressLine: res.personal?.addressLine || '',
        bio: res.personal?.bio || '',
        theme: res.preferences?.theme || 'dark',
        emailNotifications: res.preferences?.emailNotifications ?? true,
        portalNotifications: res.preferences?.portalNotifications ?? true,
      });
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  }, [showToast]);

  useEffect(() => {
    loadProfile();
  }, [loadProfile]);

  useEffect(() => {
    if (cooldown <= 0) return;
    const t = setInterval(() => setCooldown((c) => Math.max(0, c - 1)), 1000);
    return () => clearInterval(t);
  }, [cooldown]);

  const requestChangeOtp = async () => {
    setPwBusy(true);
    try {
      const res = await empApiFetch('/api/employee/auth/change-password/request-otp', { method: 'POST' });
      setMaskedEmail(res.maskedEmail || '');
      setCooldown(res.resendCooldownSeconds || 60);
      setOtpStep('sent');
      showToast(res.message || 'OTP sent to your registered email.');
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setPwBusy(false);
    }
  };

  const verifyChangeOtp = async () => {
    setPwBusy(true);
    try {
      const res = await empApiFetch('/api/employee/auth/change-password/verify-otp', {
        method: 'POST',
        body: JSON.stringify({ otp: pwForm.otp }),
      });
      setPwForm((f) => ({ ...f, verificationToken: res.verificationToken || '' }));
      setOtpStep('verified');
      showToast('OTP verified. You can now save your new password.');
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setPwBusy(false);
    }
  };

  const saveProfile = async (e) => {
    e.preventDefault();
    try {
      await empApiFetch('/api/employee/me', {
        method: 'PUT',
        body: JSON.stringify(form),
      });
      showToast('Personal profile & preferences updated.');
      await loadProfile();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const changePassword = async (e) => {
    e.preventDefault();
    if (pwForm.newPassword !== pwForm.confirmPassword) {
      showToast('New passwords do not match.', 'error');
      return;
    }
    setPwBusy(true);
    try {
      await empApiFetch('/api/employee/auth/change-password', {
        method: 'POST',
        body: JSON.stringify({
          currentPassword: pwForm.currentPassword,
          newPassword: pwForm.newPassword,
          otp: pwForm.otp || null,
          verificationToken: pwForm.verificationToken || null,
        }),
      });
      showToast('Password updated successfully.');
      setPwForm({ currentPassword: '', newPassword: '', confirmPassword: '', otp: '', verificationToken: '' });
      setOtpStep('idle');
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setPwBusy(false);
    }
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  const inputCls = `mt-1 w-full px-3 py-2 rounded-xl border text-xs outline-none focus:ring-2 focus:ring-emerald-500/30 ${
    dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'
  }`;

  if (loading) return <div className="py-12 text-center text-xs opacity-60">Loading profile...</div>;

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold flex items-center gap-2">
          <User className="w-6 h-6 text-emerald-400" />
          My Profile
        </h1>
        <p className="text-xs opacity-65 mt-0.5">
          Official employment fields are read-only; you can update your personal contact details and preferences below.
        </p>
      </div>

      {/* Read-Only Official Record */}
      <div className={`rounded-2xl border p-6 ${cardBase}`}>
        <div className="flex items-center justify-between mb-4">
          <h3 className="text-sm font-semibold">Official Employment Details</h3>
          <span className="inline-flex items-center gap-1 text-[11px] opacity-60">
            <Lock className="w-3 h-3" /> Managed by Admin
          </span>
        </div>
        <div className="grid grid-cols-2 sm:grid-cols-4 gap-4 text-xs">
          <div><span className="opacity-55 block">EMPLOYEE ID</span><span className="font-mono font-semibold text-emerald-400">{core?.employeeCode}</span></div>
          <div><span className="opacity-55 block">FULL NAME</span><span className="font-semibold">{core?.fullName}</span></div>
          <div><span className="opacity-55 block">OFFICIAL EMAIL</span><span>{core?.email || '—'}</span></div>
          <div><span className="opacity-55 block">OFFICIAL PHONE</span><span>{core?.phone || '—'}</span></div>
          <div><span className="opacity-55 block">DEPARTMENT</span><span>{core?.department || '—'}</span></div>
          <div><span className="opacity-55 block">DESIGNATION</span><span>{core?.designation || '—'}</span></div>
          <div><span className="opacity-55 block">JOINING DATE</span><span>{core?.joinDate || '—'}</span></div>
          <div><span className="opacity-55 block">ASSIGNED WORKPLACE</span><span>{core?.assignedWorkplace?.name || 'Not assigned'}</span></div>
        </div>
      </div>

      {/* Editable Personal Fields */}
      <form onSubmit={saveProfile} className={`rounded-2xl border p-6 space-y-4 ${cardBase}`}>
        <h3 className="text-sm font-semibold">Personal Details &amp; Preferences</h3>
        <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
          <div>
            <label className="text-xs opacity-75">Personal Email</label>
            <input type="email" value={form.personalEmail} onChange={(e) => setForm({ ...form, personalEmail: e.target.value })} className={inputCls} />
          </div>
          <div>
            <label className="text-xs opacity-75">Personal Phone</label>
            <input value={form.personalPhone} onChange={(e) => setForm({ ...form, personalPhone: e.target.value })} className={inputCls} />
          </div>
          <div>
            <label className="text-xs opacity-75">Emergency Contact Name</label>
            <input value={form.emergencyContactName} onChange={(e) => setForm({ ...form, emergencyContactName: e.target.value })} className={inputCls} />
          </div>
          <div>
            <label className="text-xs opacity-75">Emergency Contact Phone</label>
            <input value={form.emergencyContactPhone} onChange={(e) => setForm({ ...form, emergencyContactPhone: e.target.value })} className={inputCls} />
          </div>
          <div className="sm:col-span-2">
            <label className="text-xs opacity-75">Residential Address</label>
            <input value={form.addressLine} onChange={(e) => setForm({ ...form, addressLine: e.target.value })} className={inputCls} />
          </div>
          <div className="sm:col-span-2">
            <label className="text-xs opacity-75">About / Bio</label>
            <textarea rows={2} value={form.bio} onChange={(e) => setForm({ ...form, bio: e.target.value })} className={inputCls} />
          </div>
        </div>
        <div className="flex flex-wrap gap-6 text-xs pt-1">
          <label className="inline-flex items-center gap-2 cursor-pointer">
            <input type="checkbox" checked={form.portalNotifications} onChange={(e) => setForm({ ...form, portalNotifications: e.target.checked })} className="accent-emerald-500" />
            Portal Notifications
          </label>
          <label className="inline-flex items-center gap-2 cursor-pointer">
            <input type="checkbox" checked={form.emailNotifications} onChange={(e) => setForm({ ...form, emailNotifications: e.target.checked })} className="accent-emerald-500" />
            Email Notifications
          </label>
        </div>
        <div className="pt-2">
          <button type="submit" className="inline-flex items-center gap-2 px-5 py-2 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold cursor-pointer">
            <Save className="w-4 h-4" /> Save Personal Info
          </button>
        </div>
      </form>

      {/* Change Own Password (Email OTP Verified) */}
      <form onSubmit={changePassword} className={`rounded-2xl border p-6 space-y-4 ${cardBase}`}>
        <div className="flex flex-wrap items-center justify-between gap-2">
          <h3 className="text-sm font-semibold flex items-center gap-2">
            <KeyRound className="w-4 h-4 text-amber-400" /> Change Portal Password (Email OTP)
          </h3>
          <button
            type="button"
            disabled={pwBusy || cooldown > 0}
            onClick={requestChangeOtp}
            className="px-3.5 py-1.5 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold cursor-pointer disabled:opacity-50"
          >
            {cooldown > 0 ? `Resend OTP (${cooldown}s)` : otpStep === 'idle' ? '1. Request Email OTP' : 'Resend Email OTP'}
          </button>
        </div>

        {otpStep !== 'idle' && (
          <div className="p-3 rounded-xl border border-cyan-500/30 bg-cyan-500/10 flex flex-wrap items-center gap-3">
            <div className="text-xs flex-1 min-w-[200px]">
              Enter 6-digit OTP sent to <strong>{maskedEmail || 'your registered email'}</strong>:
            </div>
            <input
              maxLength={6}
              value={pwForm.otp}
              onChange={(e) => setPwForm({ ...pwForm, otp: e.target.value.replace(/\D/g, '').slice(0, 6) })}
              placeholder="6-digit OTP"
              className="w-32 px-3 py-1.5 rounded-lg border border-slate-600 bg-slate-950 text-white font-mono text-center tracking-widest text-xs"
            />
            <button
              type="button"
              disabled={pwBusy || pwForm.otp.length !== 6 || otpStep === 'verified'}
              onClick={verifyChangeOtp}
              className="px-3 py-1.5 rounded-lg bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold cursor-pointer disabled:opacity-50"
            >
              {otpStep === 'verified' ? 'Verified ✓' : '2. Verify OTP'}
            </button>
          </div>
        )}

        <div className="grid grid-cols-1 sm:grid-cols-3 gap-4">
          <div>
            <label className="text-xs opacity-75">Current Password</label>
            <input type="password" required value={pwForm.currentPassword} onChange={(e) => setPwForm({ ...pwForm, currentPassword: e.target.value })} className={inputCls} />
          </div>
          <div>
            <label className="text-xs opacity-75">New Password</label>
            <input type="password" required minLength={8} value={pwForm.newPassword} onChange={(e) => setPwForm({ ...pwForm, newPassword: e.target.value })} className={inputCls} />
          </div>
          <div>
            <label className="text-xs opacity-75">Confirm New Password</label>
            <input type="password" required minLength={8} value={pwForm.confirmPassword} onChange={(e) => setPwForm({ ...pwForm, confirmPassword: e.target.value })} className={inputCls} />
          </div>
        </div>
        <button type="submit" disabled={pwBusy} className="px-5 py-2 rounded-xl bg-amber-600 hover:bg-amber-500 text-white text-xs font-semibold cursor-pointer disabled:opacity-50">
          {pwBusy ? 'Updating...' : 'Update Password'}
        </button>
      </form>
    </div>
  );
}
