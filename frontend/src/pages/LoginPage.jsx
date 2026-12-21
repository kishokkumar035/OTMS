import { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { motion } from 'framer-motion';
import { Lock, User, ArrowRight, ShieldCheck, Building2, QrCode, KeyRound, X, MailCheck } from 'lucide-react';
import Scene3DBackground from '../components/Scene3DBackground';
import TiltCard3D from '../components/TiltCard3D';
import QrLoginWidget from '../components/QrLoginWidget';
import OtmsLogo from '../components/OtmsLogo';
import { apiFetch, setAuth } from '../api/client';
import { useToast } from '../context/ToastContext';

export default function LoginPage({ onLogin }) {
  const [authTab, setAuthTab] = useState('password'); // password | qr
  const [username, setUsername] = useState('');
  const [password, setPassword] = useState('');
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(false);

  // Forgot Password OTP modal
  const [forgotOpen, setForgotOpen] = useState(false);
  const [forgotStep, setForgotStep] = useState('request'); // request | verify | reset
  const [forgotIdentifier, setForgotIdentifier] = useState('');
  const [maskedEmail, setMaskedEmail] = useState('');
  const [otpInput, setOtpInput] = useState('');
  const [verificationToken, setVerificationToken] = useState('');
  const [newPassword, setNewPassword] = useState('');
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
      const data = await apiFetch('/api/auth/login', {
        method: 'POST',
        body: JSON.stringify({ username, password }),
      });
      setAuth(data.token, data.user, data.refreshToken);
      if (onLogin) onLogin(data.user);
      navigate('/');
    } catch (err) {
      setError(err.message || 'Invalid username or password.');
    } finally {
      setLoading(false);
    }
  };

  const handleQrAuthenticated = (session) => {
    setAuth(session.token, session.user, session.refreshToken);
    if (onLogin) onLogin(session.user);
    showToast(`Signed in via Mobile Fingerprint (${session.user?.fullName || session.user?.username})`);
    navigate('/');
  };

  const requestForgotOtp = async (e) => {
    if (e) e.preventDefault();
    setOtpBusy(true);
    try {
      const res = await apiFetch('/api/auth/forgot-password/request-otp', {
        method: 'POST',
        body: JSON.stringify({ identifier: forgotIdentifier }),
        skipAuthRedirect: true,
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

  const verifyForgotOtp = async (e) => {
    e.preventDefault();
    setOtpBusy(true);
    try {
      const res = await apiFetch('/api/auth/forgot-password/verify-otp', {
        method: 'POST',
        body: JSON.stringify({ identifier: forgotIdentifier, otp: otpInput }),
        skipAuthRedirect: true,
      });
      setVerificationToken(res.verificationToken || '');
      showToast('OTP verified. Enter your new strong password.');
      setForgotStep('reset');
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setOtpBusy(false);
    }
  };

  const resetForgotPassword = async (e) => {
    e.preventDefault();
    setOtpBusy(true);
    try {
      const res = await apiFetch('/api/auth/forgot-password/reset', {
        method: 'POST',
        body: JSON.stringify({
          identifier: forgotIdentifier,
          otp: otpInput,
          verificationToken,
          newPassword,
        }),
        skipAuthRedirect: true,
      });
      showToast(res.message || 'Password reset successfully.');
      setForgotOpen(false);
      setForgotStep('request');
      setOtpInput('');
      setVerificationToken('');
      setNewPassword('');
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setOtpBusy(false);
    }
  };

  return (
    <div className="relative min-h-screen w-full overflow-hidden bg-slate-950 flex items-center justify-center p-4">
      <div className="absolute -top-40 -left-40 w-[520px] h-[520px] rounded-full bg-cyan-500/15 blur-3xl pointer-events-none" />
      <div className="absolute -bottom-40 -right-40 w-[520px] h-[520px] rounded-full bg-indigo-600/20 blur-3xl pointer-events-none" />

      <Scene3DBackground variant="full" dark={true} className="absolute inset-0 w-full h-full opacity-90" />

      <div className="relative z-10 w-full max-w-md">
        <TiltCard3D className="rounded-3xl border border-white/15 bg-slate-900/75 backdrop-blur-2xl shadow-2xl p-8 text-slate-100">
          <motion.div
            initial={{ opacity: 0, y: -10 }}
            animate={{ opacity: 1, y: 0 }}
            transition={{ delay: 0.1 }}
            className="text-center mb-5"
          >
            <div className="flex flex-col items-center gap-3 mb-5">
              <OtmsLogo size={64} variant="icon" />
              <div>
                <h1 className="text-2xl font-bold tracking-tight text-center bg-gradient-to-r from-white via-emerald-100 to-cyan-200 bg-clip-text text-transparent">
                  OTMS Admin Portal
                </h1>
                <p className="text-xs text-slate-400 mt-1 text-center">Office Time Management System</p>
              </div>
              <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-emerald-500/15 border border-emerald-400/30 text-emerald-300 text-xs font-medium">
                <ShieldCheck className="w-3.5 h-3.5" />
                Admin Workspace Sign In
              </div>
            </div>
          </motion.div>

          {/* Login Method Selector */}
          <div className="grid grid-cols-2 gap-2 p-1 rounded-2xl bg-slate-950/70 border border-slate-800 mb-5">
            <button
              type="button"
              onClick={() => setAuthTab('password')}
              className={`py-2 px-3 rounded-xl text-xs font-semibold flex items-center justify-center gap-1.5 transition cursor-pointer ${
                authTab === 'password'
                  ? 'bg-gradient-to-r from-cyan-500 to-blue-600 text-white shadow'
                  : 'text-slate-400 hover:text-white'
              }`}
            >
              <KeyRound className="w-3.5 h-3.5" /> Password
            </button>
            <button
              type="button"
              onClick={() => setAuthTab('qr')}
              className={`py-2 px-3 rounded-xl text-xs font-semibold flex items-center justify-center gap-1.5 transition cursor-pointer ${
                authTab === 'qr'
                  ? 'bg-gradient-to-r from-cyan-500 to-indigo-600 text-white shadow'
                  : 'text-slate-400 hover:text-white'
              }`}
            >
              <QrCode className="w-3.5 h-3.5" /> Mobile Fingerprint
            </button>
          </div>

          {authTab === 'qr' ? (
            <QrLoginWidget portalType="ADMIN" onAuthenticated={handleQrAuthenticated} />
          ) : (
            <>
              {error && (
                <motion.div
                  initial={{ opacity: 0, scale: 0.95 }}
                  animate={{ opacity: 1, scale: 1 }}
                  className="mb-4 px-3.5 py-2.5 rounded-xl bg-rose-500/15 border border-rose-500/30 text-rose-200 text-xs text-center"
                >
                  {error}
                </motion.div>
              )}

              <form onSubmit={handleSubmit} className="space-y-4">
                <div>
                  <label className="block text-xs font-medium text-slate-300 mb-1.5">Username</label>
                  <div className="relative">
                    <User className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input
                      type="text"
                      required
                      value={username}
                      onChange={(e) => setUsername(e.target.value)}
                      placeholder="Enter admin username"
                      className="w-full pl-10 pr-4 py-2.5 rounded-xl bg-slate-950/70 border border-slate-700/80 text-sm text-white placeholder:text-slate-500 focus:outline-none focus:border-cyan-400 focus:ring-2 focus:ring-cyan-500/20 transition"
                    />
                  </div>
                </div>

                <div>
                  <label className="block text-xs font-medium text-slate-300 mb-1.5">Password</label>
                  <div className="relative">
                    <Lock className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input
                      type="password"
                      required
                      value={password}
                      onChange={(e) => setPassword(e.target.value)}
                      placeholder="Enter password"
                      className="w-full pl-10 pr-4 py-2.5 rounded-xl bg-slate-950/70 border border-slate-700/80 text-sm text-white placeholder:text-slate-500 focus:outline-none focus:border-cyan-400 focus:ring-2 focus:ring-cyan-500/20 transition"
                    />
                  </div>
                </div>

                <div className="flex justify-end">
                  <button
                    type="button"
                    onClick={() => {
                      setForgotIdentifier(username);
                      setForgotStep('request');
                      setForgotOpen(true);
                    }}
                    className="text-xs text-cyan-400 hover:underline cursor-pointer"
                  >
                    Forgot password?
                  </button>
                </div>

                <motion.button
                  whileHover={{ scale: 1.01 }}
                  whileTap={{ scale: 0.98 }}
                  type="submit"
                  disabled={loading}
                  className="w-full mt-2 py-2.5 px-4 rounded-xl bg-gradient-to-r from-cyan-500 via-blue-600 to-indigo-600 hover:from-cyan-400 hover:to-indigo-500 text-white font-semibold text-sm shadow-lg shadow-cyan-500/25 flex items-center justify-center gap-2 transition cursor-pointer disabled:opacity-60"
                >
                  <span>{loading ? 'Signing in...' : 'Sign In to Workspace'}</span>
                  <ArrowRight className="w-4 h-4" />
                </motion.button>
              </form>
            </>
          )}

          {import.meta.env.DEV && (
            <div className="mt-5 pt-4 border-t border-white/10">
              <div className="flex items-center justify-center gap-1.5 text-[11px] text-slate-400 mb-1">
                <ShieldCheck className="w-3.5 h-3.5 text-emerald-400" />
                <span>Multi-Factor &amp; Biometric Ready</span>
              </div>
              <p className="text-[11px] text-center text-slate-400">
                Use your Admin account credentials or Mobile Fingerprint QR login.
              </p>
            </div>
          )}

          <p className="text-center text-xs text-slate-400 mt-4">
            New organization?{' '}
            <Link to="/register" className="text-cyan-400 hover:text-cyan-300 inline-flex items-center gap-1 font-medium">
              <Building2 className="w-3.5 h-3.5" /> Register Your Company
            </Link>
          </p>
          <p className="text-center text-[11px] text-slate-500 mt-2">
            Looking for self-service attendance?{' '}
            <Link to="/employee/login" className="text-emerald-400 hover:underline">
              Employee Portal
            </Link>
          </p>
        </TiltCard3D>
      </div>

      {/* Admin Forgot Password Email OTP Modal */}
      {forgotOpen && (
        <div className="fixed inset-0 z-50 bg-black/75 backdrop-blur-sm flex items-center justify-center p-4">
          <div className="w-full max-w-md rounded-2xl border border-slate-700 bg-slate-900 p-6 shadow-2xl text-slate-100">
            <div className="flex items-center justify-between mb-3">
              <h3 className="text-base font-semibold flex items-center gap-2">
                <MailCheck className="w-4 h-4 text-cyan-400" /> Admin Password Reset (Email OTP)
              </h3>
              <button onClick={() => setForgotOpen(false)} className="opacity-70 hover:opacity-100 cursor-pointer">
                <X className="w-5 h-5" />
              </button>
            </div>

            {forgotStep === 'request' && (
              <form onSubmit={requestForgotOtp} className="space-y-4">
                <p className="text-xs text-slate-400">
                  Enter your Admin username or registered email address to receive a 6-digit verification OTP.
                </p>
                <input
                  required
                  value={forgotIdentifier}
                  onChange={(e) => setForgotIdentifier(e.target.value)}
                  placeholder="Username or email@company.com"
                  className="w-full px-3 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-sm text-white"
                />
                <button
                  type="submit"
                  disabled={otpBusy}
                  className="w-full py-2.5 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold cursor-pointer disabled:opacity-50"
                >
                  {otpBusy ? 'Sending OTP...' : 'Send 6-Digit Email OTP'}
                </button>
              </form>
            )}

            {forgotStep === 'verify' && (
              <form onSubmit={verifyForgotOtp} className="space-y-3">
                <p className="text-xs text-slate-400">
                  Enter the 6-digit OTP sent to <strong className="text-cyan-300">{maskedEmail || 'your email'}</strong> (valid for 5 minutes).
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
                    onClick={() => requestForgotOtp()}
                    className="text-cyan-400 hover:underline disabled:opacity-40 cursor-pointer"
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
                  className="w-full py-2.5 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold cursor-pointer disabled:opacity-50"
                >
                  {otpBusy ? 'Verifying...' : 'Verify OTP'}
                </button>
              </form>
            )}

            {forgotStep === 'reset' && (
              <form onSubmit={resetForgotPassword} className="space-y-3">
                <p className="text-xs text-emerald-300">OTP verified! Set a new strong password.</p>
                <input
                  required
                  type="password"
                  minLength={8}
                  value={newPassword}
                  onChange={(e) => setNewPassword(e.target.value)}
                  placeholder="New strong password (8+ chars)"
                  className="w-full px-3 py-2.5 rounded-xl bg-slate-950 border border-slate-700 text-sm text-white"
                />
                <button
                  type="submit"
                  disabled={otpBusy}
                  className="w-full py-2.5 rounded-xl bg-emerald-600 hover:bg-emerald-500 text-white text-xs font-semibold cursor-pointer disabled:opacity-50"
                >
                  {otpBusy ? 'Resetting...' : 'Reset Password'}
                </button>
              </form>
            )}
          </div>
        </div>
      )}
    </div>
  );
}
