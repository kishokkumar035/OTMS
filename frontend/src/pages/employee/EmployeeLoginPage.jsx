import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { Eye, EyeOff, KeyRound, ShieldCheck, ArrowRight, BadgeCheck, X, Building2, QrCode, MailCheck } from 'lucide-react';
import { empApiFetch, setEmpAuth } from '../../api/client';
import { useToast } from '../../context/ToastContext';
import QrLoginWidget from '../../components/QrLoginWidget';
import OtmsLogo from '../../components/OtmsLogo';

export default function EmployeeLoginPage({ onLogin }) {
  const [authTab, setAuthTab] = useState('password'); // password | qr
  const [tenantId, setTenantId] = useState('');
  const [employeeId, setEmployeeId] = useState('');
  const [password, setPassword] = useState('');
  const [showPassword, setShowPassword] = useState(false);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  // Forgot / Reset Password OTP Modal
  const [forgotOpen, setForgotOpen] = useState(false);
  const [forgotStep, setForgotStep] = useState('request'); // request | verify | reset
  const [forgotIdentifier, setForgotIdentifier] = useState('');
  const [maskedEmail, setMaskedEmail] = useState('');
  const [otpInput, setOtpInput] = useState('');
  const [verificationToken, setVerificationToken] = useState('');
  const [resetNewPass, setResetNewPass] = useState('');
  const [cooldown, setCooldown] = useState(0);
  const [otpBusy, setOtpBusy] = useState(false);

  const navigate = useNavigate();
  const { showToast } = useToast();

  useEffect(() => {
    if (cooldown <= 0) return;
    const t = setInterval(() => setCooldown((c) => Math.max(0, c - 1)), 1000);
    return () => clearInterval(t);
  }, [cooldown]);

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    setLoading(true);
    try {
      const data = await empApiFetch('/api/employee/auth/login', {
        method: 'POST',
        body: JSON.stringify({
          tenantId: tenantId.trim() || null,
          employeeId,
          password,
        }),
      });
      setEmpAuth(data.accessToken, data.refreshToken, data.employee);
      if (onLogin) onLogin(data.employee);
      showToast(`Welcome back, ${data.employee?.fullName || data.employee?.employeeCode}!`);
      navigate('/employee/dashboard');
    } catch (err) {
      setError(err.message || 'Authentication failed.');
    } finally {
      setLoading(false);
    }
  };

  const handleQrAuthenticated = (session) => {
    setEmpAuth(session.accessToken, session.refreshToken, session.employee);
    if (onLogin) onLogin(session.employee);
    showToast(`Signed in via Mobile Fingerprint (${session.employee?.fullName || session.employee?.employeeCode})`);
    navigate('/employee/dashboard');
  };

  const handleForgotRequest = async (e) => {
    if (e) e.preventDefault();
    setOtpBusy(true);
    try {
      const res = await empApiFetch('/api/employee/auth/forgot-password/request-otp', {
        method: 'POST',
        body: JSON.stringify({ tenantId: tenantId.trim() || null, identifier: forgotIdentifier }),
      });
      setMaskedEmail(res.maskedEmail || '');
      setCooldown(res.resendCooldownSeconds || 60);
      showToast(res.message || 'OTP sent to registered email.');
      if (res.otpSent) setForgotStep('verify');
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setOtpBusy(false);
    }
  };

  const handleVerifyOtp = async (e) => {
    e.preventDefault();
    setOtpBusy(true);
    try {
      const res = await empApiFetch('/api/employee/auth/forgot-password/verify-otp', {
        method: 'POST',
        body: JSON.stringify({
          tenantId: tenantId.trim() || null,
          identifier: forgotIdentifier,
          otp: otpInput,
        }),
      });
      setVerificationToken(res.verificationToken || '');
      showToast('OTP verified. Set your new password.');
      setForgotStep('reset');
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setOtpBusy(false);
    }
  };

  const handleResetSubmit = async (e) => {
    e.preventDefault();
    setOtpBusy(true);
    try {
      const res = await empApiFetch('/api/employee/auth/forgot-password/reset', {
        method: 'POST',
        body: JSON.stringify({
          tenantId: tenantId.trim() || null,
          identifier: forgotIdentifier,
          otp: otpInput,
          verificationToken,
          newPassword: resetNewPass,
        }),
      });
      showToast(res.message || 'Password reset successfully.');
      setForgotOpen(false);
      setForgotStep('request');
      setOtpInput('');
      setVerificationToken('');
      setResetNewPass('');
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setOtpBusy(false);
    }
  };

  return (
    <div className="min-h-screen bg-[#060a12] text-slate-100 flex items-center justify-center p-4 relative overflow-hidden">
      <div className="absolute -top-32 -right-32 w-[480px] h-[480px] rounded-full bg-emerald-500/15 blur-3xl pointer-events-none" />
      <div className="absolute -bottom-32 -left-32 w-[480px] h-[480px] rounded-full bg-teal-600/15 blur-3xl pointer-events-none" />

      <div className="relative z-10 w-full max-w-md rounded-3xl border border-white/10 bg-slate-900/80 backdrop-blur-2xl shadow-2xl p-8">
        <div className="text-center mb-5">
          <div className="flex flex-col items-center gap-3 mb-5">
            <OtmsLogo size={64} variant="icon" />
            <div>
              <h1 className="text-2xl font-bold tracking-tight text-center text-white">
                Employee Sign In
              </h1>
              <p className="text-xs text-slate-400 mt-1 text-center">
                OTMS · Office Time Management System
              </p>
            </div>
            <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-emerald-500/15 border border-emerald-400/30 text-emerald-300 text-xs font-medium">
              <ShieldCheck className="w-3.5 h-3.5" />
              Employee Web Portal
            </div>
          </div>
        </div>

        {/* Auth Method Selector */}
        <div className="grid grid-cols-2 gap-2 p-1 rounded-2xl bg-slate-950/70 border border-slate-800 mb-5">
          <button
            type="button"
            onClick={() => setAuthTab('password')}
            className={`py-2 px-3 rounded-xl text-xs font-semibold flex items-center justify-center gap-1.5 transition cursor-pointer ${
              authTab === 'password'
                ? 'bg-gradient-to-r from-emerald-500 to-teal-600 text-white shadow'
                : 'text-slate-400 hover:text-white'
            }`}
          >
            <KeyRound className="w-3.5 h-3.5" /> ID &amp; Password
          </button>
          <button
            type="button"
            onClick={() => setAuthTab('qr')}
            className={`py-2 px-3 rounded-xl text-xs font-semibold flex items-center justify-center gap-1.5 transition cursor-pointer ${
              authTab === 'qr'
                ? 'bg-gradient-to-r from-emerald-500 to-cyan-600 text-white shadow'
                : 'text-slate-400 hover:text-white'
            }`}
          >
            <QrCode className="w-3.5 h-3.5" /> Mobile Fingerprint
          </button>
        </div>

        {authTab === 'qr' ? (
          <QrLoginWidget portalType="EMPLOYEE" onAuthenticated={handleQrAuthenticated} />
        ) : (
          <>
            {error && (
              <div className="mb-4 px-4 py-3 rounded-xl bg-rose-500/15 border border-rose-500/30 text-rose-200 text-xs text-center">
                {error}
              </div>
            )}

            <form onSubmit={handleSubmit} className="space-y-4">
              <div>
                <label className="block text-xs font-medium text-slate-300 mb-1.5">Company / Workspace ID (Optional)</label>
                <div className="relative">
                  <Building2 className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input
                    type="text"
                    value={tenantId}
                    onChange={(e) => setTenantId(e.target.value)}
                    placeholder="e.g. TNT-DEFAULT or leave blank"
                    className="w-full pl-10 pr-4 py-2.5 rounded-xl bg-slate-950/80 border border-slate-700 text-sm text-white placeholder:text-slate-500 focus:outline-none focus:border-emerald-400 focus:ring-2 focus:ring-emerald-500/20"
                  />
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-300 mb-1.5">Employee ID</label>
                <div className="relative">
                  <BadgeCheck className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input
                    type="text"
                    required
                    value={employeeId}
                    onChange={(e) => setEmployeeId(e.target.value)}
                    placeholder="e.g. EMP-00001"
                    className="w-full pl-10 pr-4 py-2.5 rounded-xl bg-slate-950/80 border border-slate-700 text-sm text-white placeholder:text-slate-500 focus:outline-none focus:border-emerald-400 focus:ring-2 focus:ring-emerald-500/20"
                  />
                </div>
              </div>

              <div>
                <label className="block text-xs font-medium text-slate-300 mb-1.5">Password</label>
                <div className="relative">
                  <KeyRound className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input
                    type={showPassword ? 'text' : 'password'}
                    required
                    value={password}
                    onChange={(e) => setPassword(e.target.value)}
                    placeholder="Enter your password"
                    className="w-full pl-10 pr-10 py-2.5 rounded-xl bg-slate-950/80 border border-slate-700 text-sm text-white placeholder:text-slate-500 focus:outline-none focus:border-emerald-400 focus:ring-2 focus:ring-emerald-500/20"
                  />
                  <button
                    type="button"
                    onClick={() => setShowPassword((v) => !v)}
                    className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-white cursor-pointer"
                    aria-label="Toggle password visibility"
                  >
                    {showPassword ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                  </button>
                </div>
              </div>

              <div className="flex justify-end">
                <button
                  type="button"
                  onClick={() => {
                    setForgotIdentifier(employeeId);
                    setForgotStep('request');
                    setForgotOpen(true);
                  }}
                  className="text-xs text-emerald-400 hover:underline cursor-pointer"
                >
                  Forgot password?
                </button>
              </div>

              <button
                type="submit"
                disabled={loading}
                className="w-full py-2.5 px-4 rounded-xl bg-gradient-to-r from-emerald-500 to-teal-600 hover:from-emerald-400 hover:to-teal-500 text-white font-semibold text-sm shadow-lg shadow-emerald-500/25 flex items-center justify-center gap-2 cursor-pointer disabled:opacity-60"
              >
                <span>{loading ? 'Signing In...' : 'Access My Portal'}</span>
                <ArrowRight className="w-4 h-4" />
              </button>
            </form>
          </>
        )}

        <div className="mt-6 pt-4 border-t border-white/10 text-center text-[11px] text-slate-400 space-y-1.5">
          <p>Public registration is disabled. Contact HR / Admin for Employee ID activation.</p>
          <p>
            Company Administrator?{' '}
            <Link to="/login" className="text-cyan-400 hover:underline">
              Admin Workspace Login
            </Link>
          </p>
        </div>
      </div>

      {/* Forgot Password Email OTP Modal */}
      {forgotOpen && (
        <div className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="w-full max-w-md rounded-2xl border border-slate-700 bg-slate-900 p-6 shadow-2xl">
            <div className="flex items-center justify-between mb-3">
              <h3 className="text-base font-semibold flex items-center gap-2">
                <MailCheck className="w-4 h-4 text-emerald-400" /> Reset Password (Email OTP)
              </h3>
              <button onClick={() => setForgotOpen(false)} className="opacity-70 hover:opacity-100 cursor-pointer">
                <X className="w-5 h-5" />
              </button>
            </div>

            {forgotStep === 'request' && (
              <form onSubmit={handleForgotRequest} className="space-y-4">
                <p className="text-xs text-slate-400">
                  Enter your Employee ID or registered email address to receive a 6-digit verification OTP.
                </p>
                <input
                  required
                  value={forgotIdentifier}
                  onChange={(e) => setForgotIdentifier(e.target.value)}
                  placeholder="EMP-00001 or email@company.com"
                  className="w-full px-3 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-sm text-white"
                />
                <button
                  type="submit"
                  disabled={otpBusy}
                  className="w-full py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold cursor-pointer disabled:opacity-50"
                >
                  {otpBusy ? 'Sending OTP...' : 'Send 6-Digit Email OTP'}
                </button>
              </form>
            )}

            {forgotStep === 'verify' && (
              <form onSubmit={handleVerifyOtp} className="space-y-3">
                <p className="text-xs text-slate-400">
                  Enter the 6-digit OTP sent to <strong className="text-emerald-300">{maskedEmail || 'your registered email'}</strong>. Expires in 5 minutes.
                </p>
                <input
                  required
                  maxLength={6}
                  pattern="\d{6}"
                  value={otpInput}
                  onChange={(e) => setOtpInput(e.target.value.replace(/\D/g, '').slice(0, 6))}
                  placeholder="6-digit OTP"
                  className="w-full px-3 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-center font-mono text-lg tracking-widest text-white"
                />
                <div className="flex items-center justify-between text-xs">
                  <button
                    type="button"
                    disabled={cooldown > 0 || otpBusy}
                    onClick={() => handleForgotRequest()}
                    className="text-emerald-400 hover:underline disabled:opacity-40 cursor-pointer"
                  >
                    {cooldown > 0 ? `Resend OTP in ${cooldown}s` : 'Resend OTP'}
                  </button>
                  <button
                    type="button"
                    onClick={() => setForgotStep('request')}
                    className="text-slate-400 hover:underline cursor-pointer"
                  >
                    Change Account
                  </button>
                </div>
                <button
                  type="submit"
                  disabled={otpBusy || otpInput.length !== 6}
                  className="w-full py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold cursor-pointer disabled:opacity-50"
                >
                  {otpBusy ? 'Verifying...' : 'Verify OTP'}
                </button>
              </form>
            )}

            {forgotStep === 'reset' && (
              <form onSubmit={handleResetSubmit} className="space-y-3">
                <p className="text-xs text-emerald-300">OTP verified! Enter your new strong password.</p>
                <input
                  required
                  type="password"
                  minLength={8}
                  value={resetNewPass}
                  onChange={(e) => setResetNewPass(e.target.value)}
                  placeholder="Min 8 chars (upper, lower, digit, symbol)"
                  className="w-full px-3 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-sm text-white"
                />
                <button
                  type="submit"
                  disabled={otpBusy}
                  className="w-full py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold cursor-pointer disabled:opacity-50"
                >
                  {otpBusy ? 'Updating...' : 'Update Password'}
                </button>
              </form>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
