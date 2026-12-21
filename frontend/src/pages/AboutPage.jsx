import { useEffect, useState } from 'react';
import { Phone, Mail, Cpu, Building2, ShieldCheck } from 'lucide-react';
import { apiFetch } from '../api/client';
import { useTheme } from '../context/ThemeContext';
import TiltCard3D from '../components/TiltCard3D';

export default function AboutPage({ user }) {
  const [settings, setSettings] = useState(null);
  const { dark } = useTheme();
  const isSuperAdmin = user?.role === 'super_admin' || user?.role === 'platform_owner';

  useEffect(() => {
    apiFetch('/api/settings').then(setSettings).catch(() => {});
  }, []);

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  return (
    <div className="space-y-6">
      <h1 className="text-2xl font-bold">About</h1>

      <div className={`rounded-3xl border overflow-hidden ${cardBase}`}>
        <div className="bg-gradient-to-r from-cyan-600 via-blue-600 to-indigo-600 px-6 py-6 text-white">
          <h2 className="text-2xl font-bold">{settings?.companyName || 'OTMS'}</h2>
          <p className="text-sm text-cyan-100 mt-1">{settings?.companyTagline || 'IT Solutions & Services'}</p>
        </div>

        <div className="p-6 grid gap-6 md:grid-cols-3">
          <div className="md:col-span-2">
            <h4 className="text-xs font-semibold uppercase tracking-wider opacity-70 mb-2 flex items-center gap-2">
              <Building2 className="w-4 h-4 text-cyan-400" />
              Company Details
            </h4>
            <div className={`rounded-2xl border p-4 text-sm whitespace-pre-line leading-relaxed ${dark ? 'bg-slate-950/60 border-slate-800' : 'bg-slate-50 border-slate-200'}`}>
              {settings?.address || 'Address not configured.'}
            </div>
          </div>

          <div className="space-y-4">
            <TiltCard3D className={`rounded-2xl border p-4 ${dark ? 'bg-slate-950/60 border-slate-800' : 'bg-slate-50 border-slate-200'}`}>
              <h4 className="text-xs font-semibold uppercase tracking-wider opacity-70 mb-2">Contact</h4>
              <div className="space-y-2 text-sm">
                <p className="flex items-center gap-2"><Phone className="w-4 h-4 text-emerald-400" /> {settings?.phone || 'Not set'}</p>
                <p className="flex items-center gap-2"><Mail className="w-4 h-4 text-cyan-400" /> {settings?.email || 'Not set'}</p>
              </div>
            </TiltCard3D>

            <TiltCard3D className={`rounded-2xl border p-4 ${dark ? 'bg-slate-950/60 border-slate-800' : 'bg-slate-50 border-slate-200'}`}>
              <h4 className="text-xs font-semibold uppercase tracking-wider opacity-70 mb-2 flex items-center gap-1.5">
                <Cpu className="w-4 h-4 text-purple-400" /> App Info
              </h4>
              <p className="font-semibold text-sm">OTMS — Office Time Management System</p>
              <p className="text-xs opacity-75 mt-1">Version: <strong>{settings?.appVersion || 'v2.0.0'}</strong></p>
              {settings?.tenantId && (
                <p className="text-xs opacity-75 mt-1 font-mono">Workspace ID: <strong>{settings.tenantId}</strong></p>
              )}
              <p className="text-xs opacity-75 mt-1">Multi-Tenant Enterprise Attendance Platform</p>
              {settings?.developedBy && (
                <p className="text-xs opacity-65 mt-2">Developed by {settings.developedBy}</p>
              )}
            </TiltCard3D>

            {isSuperAdmin && (
              <TiltCard3D className={`rounded-2xl border p-4 border-amber-500/30 ${dark ? 'bg-amber-500/5' : 'bg-amber-50'}`}>
                <h4 className="text-xs font-semibold uppercase tracking-wider text-amber-400 mb-2 flex items-center gap-1.5">
                  <ShieldCheck className="w-4 h-4" /> Account Role
                </h4>
                <p className="text-sm font-semibold text-amber-300">Super Admin</p>
                <p className="text-xs opacity-60 mt-1">Full platform access across all tenants.</p>
              </TiltCard3D>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}
