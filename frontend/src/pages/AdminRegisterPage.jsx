import { useState } from 'react';
import { useNavigate, Link } from 'react-router-dom';
import { motion } from 'framer-motion';
import {
  User, Lock, Mail, Phone, Building2, Briefcase, KeyRound,
  ArrowRight, ShieldCheck, Eye, EyeOff, MapPin, Globe,
} from 'lucide-react';
import { apiFetch, setAuth } from '../api/client';

export default function AdminRegisterPage({ onRegistered }) {
  const navigate = useNavigate();
  const [step, setStep]       = useState(1); // 1 = company profile, 2 = administrator credentials
  const [showPw, setShowPw]   = useState(false);
  const [loading, setLoading] = useState(false);
  const [error, setError]     = useState('');

  const [form, setForm] = useState({
    companyName: '', industry: '', companyEmail: '', companyPhone: '', companyAddress: '', kioskPin: '',
    fullName: '', email: '', phone: '', department: 'Administration', designation: 'Administrator',
    username: '', password: '', confirmPassword: '',
  });

  const set = (k) => (e) => setForm((f) => ({ ...f, [k]: e.target.value }));

  const handleStep1 = (e) => {
    e.preventDefault();
    if (!form.companyName.trim()) { setError('Company / organization name is required.'); return; }
    if (form.kioskPin && form.kioskPin.trim().length < 4) {
      setError('Kiosk PIN must be at least 4 characters (or leave blank).');
      return;
    }
    setError('');
    setStep(2);
  };

  const handleSubmit = async (e) => {
    e.preventDefault();
    setError('');
    if (!form.fullName.trim()) { setError('Administrator full name is required.'); return; }
    if (form.username.trim().length < 3) { setError('Username must be at least 3 characters.'); return; }
    if (!/^(?=.*[a-z])(?=.*[A-Z])(?=.*\d)(?=.*[^A-Za-z0-9]).{8,}$/.test(form.password)) {
      setError('Password must be 8+ characters with uppercase, lowercase, a digit, and a special character.');
      return;
    }
    if (form.password !== form.confirmPassword) { setError('Passwords do not match.'); return; }
    setLoading(true);
    try {
      const data = await apiFetch('/api/auth/register', {
        method: 'POST',
        body: JSON.stringify({
          companyName: form.companyName,
          industry: form.industry,
          companyEmail: form.companyEmail,
          companyPhone: form.companyPhone,
          companyAddress: form.companyAddress,
          kioskPin: form.kioskPin || null,
          username: form.username,
          password: form.password,
          fullName: form.fullName,
          email: form.email || form.companyEmail,
          phone: form.phone || form.companyPhone,
          department: form.department,
          designation: form.designation,
        }),
        skipAuthRedirect: true,
      });
      setAuth(data.token, data.user, data.refreshToken);
      if (onRegistered) onRegistered(data.user);
      navigate('/');
    } catch (err) {
      setError(err.message || 'Registration failed.');
    } finally {
      setLoading(false);
    }
  };

  const inputCls = 'w-full pl-10 pr-4 py-2.5 rounded-xl bg-slate-950/70 border border-slate-700/80 text-sm text-white placeholder:text-slate-500 focus:outline-none focus:border-cyan-400 focus:ring-2 focus:ring-cyan-500/20 transition';

  return (
    <div className="relative min-h-screen w-full overflow-hidden bg-slate-950 flex items-center justify-center p-4">
      <div className="absolute -top-40 -left-40 w-[480px] h-[480px] rounded-full bg-indigo-500/15 blur-3xl pointer-events-none" />
      <div className="absolute -bottom-40 -right-40 w-[480px] h-[480px] rounded-full bg-cyan-600/15 blur-3xl pointer-events-none" />

      <div className="relative z-10 w-full max-w-md">
        <motion.div
          initial={{ opacity: 0, y: 16 }}
          animate={{ opacity: 1, y: 0 }}
          className="rounded-3xl border border-white/15 bg-slate-900/70 backdrop-blur-2xl shadow-2xl p-7 text-slate-100"
        >
          <div className="text-center mb-6">
            <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-cyan-500/15 border border-cyan-400/30 text-cyan-300 text-xs font-medium mb-3">
              <ShieldCheck className="w-3.5 h-3.5" />
              OTMS — Organization Workspace Setup
            </div>
            <h1 className="text-xl font-bold tracking-tight bg-gradient-to-r from-white via-cyan-100 to-indigo-200 bg-clip-text text-transparent">
              Register Your Company
            </h1>
            <p className="text-xs text-slate-400 mt-1">
              {step === 1 ? 'Step 1 of 2 — Organization details' : 'Step 2 of 2 — Administrator credentials'}
            </p>
            <div className="mt-3 h-1 bg-slate-800 rounded-full overflow-hidden">
              <motion.div
                initial={{ width: '50%' }} animate={{ width: step === 1 ? '50%' : '100%' }}
                className="h-full bg-gradient-to-r from-cyan-500 to-blue-600 rounded-full"
              />
            </div>
          </div>

          {error && (
            <div className="mb-4 px-3.5 py-2.5 rounded-xl bg-rose-500/15 border border-rose-500/30 text-rose-200 text-xs text-center">
              {error}
            </div>
          )}

          {step === 1 ? (
            <form onSubmit={handleStep1} className="space-y-3.5">
              <div>
                <label className="block text-xs font-medium text-slate-300 mb-1">Company / Organization Name *</label>
                <div className="relative">
                  <Building2 className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input required value={form.companyName} onChange={set('companyName')} placeholder="e.g. Acme Tech Solutions" className={inputCls} />
                </div>
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-slate-300 mb-1">Industry</label>
                  <div className="relative">
                    <Globe className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input value={form.industry} onChange={set('industry')} placeholder="IT / Manufacturing" className={inputCls} />
                  </div>
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-300 mb-1">Kiosk PIN (Optional)</label>
                  <div className="relative">
                    <KeyRound className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input value={form.kioskPin} onChange={set('kioskPin')} placeholder="e.g. 4820" maxLength={12} className={inputCls} />
                  </div>
                </div>
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-slate-300 mb-1">Company Email</label>
                  <div className="relative">
                    <Mail className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input type="email" value={form.companyEmail} onChange={set('companyEmail')} placeholder="hr@company.com" className={inputCls} />
                  </div>
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-300 mb-1">Phone</label>
                  <div className="relative">
                    <Phone className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input value={form.companyPhone} onChange={set('companyPhone')} placeholder="+91 98..." className={inputCls} />
                  </div>
                </div>
              </div>
              <div>
                <label className="block text-xs font-medium text-slate-300 mb-1">Office Address</label>
                <div className="relative">
                  <MapPin className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input value={form.companyAddress} onChange={set('companyAddress')} placeholder="City, State" className={inputCls} />
                </div>
              </div>

              <button type="submit" className="w-full mt-2 py-2.5 px-4 rounded-xl bg-gradient-to-r from-cyan-500 to-blue-600 hover:from-cyan-400 hover:to-blue-500 text-white font-semibold text-sm flex items-center justify-center gap-2 cursor-pointer transition">
                <span>Continue to Admin Setup</span>
                <ArrowRight className="w-4 h-4" />
              </button>
            </form>
          ) : (
            <form onSubmit={handleSubmit} className="space-y-3.5">
              <div>
                <label className="block text-xs font-medium text-slate-300 mb-1">Admin Full Name *</label>
                <div className="relative">
                  <User className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input required value={form.fullName} onChange={set('fullName')} placeholder="e.g. Rajesh Kumar" className={inputCls} />
                </div>
              </div>
              <div className="grid grid-cols-2 gap-3">
                <div>
                  <label className="block text-xs font-medium text-slate-300 mb-1">Department</label>
                  <div className="relative">
                    <Building2 className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input value={form.department} onChange={set('department')} className={inputCls} />
                  </div>
                </div>
                <div>
                  <label className="block text-xs font-medium text-slate-300 mb-1">Designation</label>
                  <div className="relative">
                    <Briefcase className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                    <input value={form.designation} onChange={set('designation')} className={inputCls} />
                  </div>
                </div>
              </div>
              <div>
                <label className="block text-xs font-medium text-slate-300 mb-1">Admin Username *</label>
                <div className="relative">
                  <User className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input required minLength={3} value={form.username} onChange={set('username')} placeholder="Unique login username" className={inputCls} />
                </div>
              </div>
              <div>
                <label className="block text-xs font-medium text-slate-300 mb-1">Strong Password *</label>
                <div className="relative">
                  <Lock className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input required type={showPw ? 'text' : 'password'} value={form.password} onChange={set('password')} placeholder="8+ chars, upper, lower, digit, symbol" className={inputCls} />
                  <button type="button" onClick={() => setShowPw((v) => !v)} className="absolute right-3 top-1/2 -translate-y-1/2 text-slate-400 hover:text-white cursor-pointer">
                    {showPw ? <EyeOff className="w-4 h-4" /> : <Eye className="w-4 h-4" />}
                  </button>
                </div>
              </div>
              <div>
                <label className="block text-xs font-medium text-slate-300 mb-1">Confirm Password *</label>
                <div className="relative">
                  <Lock className="w-4 h-4 text-slate-400 absolute left-3.5 top-1/2 -translate-y-1/2" />
                  <input required type="password" value={form.confirmPassword} onChange={set('confirmPassword')} placeholder="Re-enter password" className={inputCls} />
                </div>
              </div>

              <div className="flex gap-2.5 pt-1">
                <button type="button" onClick={() => { setStep(1); setError(''); }} className="flex-1 py-2.5 rounded-xl bg-slate-800 hover:bg-slate-700 text-slate-300 text-sm font-medium cursor-pointer transition">
                  Back
                </button>
                <button type="submit" disabled={loading} className="flex-2 flex-[2] py-2.5 px-4 rounded-xl bg-gradient-to-r from-cyan-500 via-blue-600 to-indigo-600 hover:from-cyan-400 hover:to-indigo-500 text-white font-semibold text-sm flex items-center justify-center gap-2 cursor-pointer transition disabled:opacity-60">
                  <span>{loading ? 'Creating Workspace...' : 'Launch Workspace'}</span>
                  <ArrowRight className="w-4 h-4" />
                </button>
              </div>
            </form>
          )}

          <p className="text-center text-xs text-slate-500 mt-5">
            Already registered?{' '}
            <Link to="/login" className="text-cyan-400 hover:text-cyan-300 font-medium">
              Sign in here
            </Link>
          </p>
        </motion.div>
      </div>
    </div>
  );
}
