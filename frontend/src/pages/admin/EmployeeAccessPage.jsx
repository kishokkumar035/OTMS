import { useCallback, useEffect, useState } from 'react';
import { KeyRound, ShieldCheck, UserPlus, RefreshCw, Lock, Unlock, X } from 'lucide-react';
import { apiFetch } from '../../api/client';
import { useTheme } from '../../context/ThemeContext';
import { useToast } from '../../context/ToastContext';

export default function EmployeeAccessPage() {
  const [employees, setEmployees] = useState([]);
  const [locations, setLocations] = useState([]);
  const [loading, setLoading] = useState(true);
  const [provisionTarget, setProvisionTarget] = useState(null);
  const [resetTarget, setResetTarget] = useState(null);
  const [form, setForm] = useState({ customEmployeeCode: '', initialPassword: '', locationId: '', mustChangePassword: true });
  const [newPassword, setNewPassword] = useState('');
  const { dark } = useTheme();
  const { showToast } = useToast();

  const loadData = useCallback(async () => {
    setLoading(true);
    try {
      const [emps, locs] = await Promise.all([
        apiFetch('/api/admin/emp-mgmt/employees'),
        apiFetch('/api/admin/emp-mgmt/locations'),
      ]);
      setEmployees(Array.isArray(emps) ? emps : []);
      setLocations(Array.isArray(locs) ? locs : []);
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  }, [showToast]);

  useEffect(() => {
    loadData();
  }, [loadData]);

  const openProvision = (emp) => {
    const padded = emp.employeeNumber ? `EMP-${String(emp.employeeNumber).padStart(5, '0')}` : emp.canonicalEmpCode;
    setProvisionTarget(emp);
    setForm({
      customEmployeeCode: padded,
      initialPassword: '',
      locationId: locations[0]?.id ? String(locations[0].id) : '',
      mustChangePassword: false,
    });
  };

  const submitProvision = async (e) => {
    e.preventDefault();
    try {
      const res = await apiFetch('/api/admin/emp-mgmt/accounts', {
        method: 'POST',
        body: JSON.stringify({
          externalEmployeeId: provisionTarget.externalEmployeeId,
          customEmployeeCode: form.customEmployeeCode,
          initialPassword: form.initialPassword,
          locationId: form.locationId ? Number(form.locationId) : null,
          mustChangePassword: form.mustChangePassword,
        }),
      });
      showToast(res.message);
      setProvisionTarget(null);
      await loadData();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const toggleStatus = async (emp) => {
    const next = emp.accountStatus === 'ACTIVE' ? 'DEACTIVATED' : 'ACTIVE';
    try {
      await apiFetch(`/api/admin/emp-mgmt/accounts/${emp.accountId}/status`, {
        method: 'PATCH',
        body: JSON.stringify({ status: next }),
      });
      showToast(`${emp.portalEmployeeId} set to ${next}`);
      await loadData();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const submitResetPassword = async (e) => {
    e.preventDefault();
    try {
      const res = await apiFetch(`/api/admin/emp-mgmt/accounts/${resetTarget.accountId}/reset-password`, {
        method: 'POST',
        body: JSON.stringify({ newPassword, mustChangePassword: true }),
      });
      showToast(res.message);
      setResetTarget(null);
      setNewPassword('');
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  const inputCls = `mt-1 w-full px-3 py-2 rounded-xl border text-xs outline-none ${
    dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'
  }`;

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className="text-2xl font-bold flex items-center gap-2">
            <KeyRound className="w-6 h-6 text-cyan-400" />
            Employee Access Management
          </h1>
          <p className="text-xs opacity-65 mt-0.5">
            Provision unique Employee IDs and portal credentials linked directly to existing OTMS employees (no duplicate profiles).
          </p>
        </div>
        <button
          onClick={loadData}
          className="inline-flex items-center gap-1.5 px-3 py-2 rounded-xl border border-slate-500/30 text-xs cursor-pointer"
        >
          <RefreshCw className="w-3.5 h-3.5" /> Sync Existing DB
        </button>
      </div>

      <div className={`rounded-2xl border p-5 ${cardBase}`}>
        <div className="overflow-x-auto">
          <table className="w-full text-xs">
            <thead>
              <tr className={dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-700'}>
                <th className="text-left px-3 py-3 rounded-l-xl">Existing OTMS ID</th>
                <th className="text-left px-3 py-3">Portal Employee ID</th>
                <th className="text-left px-3 py-3">Name &amp; Dept</th>
                <th className="text-left px-3 py-3">Employment</th>
                <th className="text-left px-3 py-3">Portal Access</th>
                <th className="text-left px-3 py-3">Workplace</th>
                <th className="text-right px-3 py-3 rounded-r-xl">Actions</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr><td colSpan={7} className="py-8 text-center opacity-60">Loading employees...</td></tr>
              ) : (
                employees.map((emp) => (
                  <tr key={emp.externalEmployeeId} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                    <td className="px-3 py-3 font-mono opacity-75">{emp.canonicalEmpCode}</td>
                    <td className="px-3 py-3 font-mono font-semibold text-cyan-400">{emp.portalEmployeeId || '—'}</td>
                    <td className="px-3 py-3">
                      <div className="font-semibold">{emp.name}</div>
                      <div className="opacity-65">{emp.department}</div>
                    </td>
                    <td className="px-3 py-3 capitalize">{emp.employmentStatus}</td>
                    <td className="px-3 py-3">
                      {emp.hasPortalAccount ? (
                        <span className={`inline-flex items-center gap-1 px-2.5 py-0.5 rounded-full border ${
                          emp.accountStatus === 'ACTIVE'
                            ? 'bg-emerald-500/15 border-emerald-500/30 text-emerald-400'
                            : 'bg-amber-500/15 border-amber-500/30 text-amber-400'
                        }`}>
                          <ShieldCheck className="w-3 h-3" /> {emp.accountStatus}
                        </span>
                      ) : (
                        <span className="opacity-50">Not Provisioned</span>
                      )}
                    </td>
                    <td className="px-3 py-3">{emp.assignedLocation?.name || 'Unassigned'}</td>
                    <td className="px-3 py-3 text-right">
                      {!emp.hasPortalAccount ? (
                        <button
                          onClick={() => openProvision(emp)}
                          className="inline-flex items-center gap-1 px-3 py-1.5 rounded-lg bg-blue-600 hover:bg-blue-500 text-white font-semibold cursor-pointer"
                        >
                          <UserPlus className="w-3.5 h-3.5" /> Create Login
                        </button>
                      ) : (
                        <div className="inline-flex gap-1.5">
                          <button
                            onClick={() => toggleStatus(emp)}
                            className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg border border-amber-500/30 text-amber-400 hover:bg-amber-500/15 cursor-pointer"
                          >
                            {emp.accountStatus === 'ACTIVE' ? <Lock className="w-3 h-3" /> : <Unlock className="w-3 h-3" />}
                            {emp.accountStatus === 'ACTIVE' ? 'Deactivate' : 'Activate'}
                          </button>
                          <button
                            onClick={() => { setResetTarget(emp); setNewPassword(''); }}
                            className="px-2.5 py-1 rounded-lg border border-cyan-500/30 text-cyan-400 hover:bg-cyan-500/15 cursor-pointer"
                          >
                            Reset Password
                          </button>
                        </div>
                      )}
                    </td>
                  </tr>
                ))
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Provision Modal */}
      {provisionTarget && (
        <div className="fixed inset-0 z-50 bg-slate-950/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className={`w-full max-w-md rounded-2xl border p-6 shadow-2xl ${cardBase}`}>
            <div className="flex items-center justify-between mb-3">
              <h3 className="text-base font-semibold">Provision Portal Account</h3>
              <button onClick={() => setProvisionTarget(null)} className="opacity-70 hover:opacity-100 cursor-pointer"><X className="w-5 h-5" /></button>
            </div>
            <p className="text-xs opacity-70 mb-4">
              Linking portal login for <strong>{provisionTarget.name}</strong> ({provisionTarget.canonicalEmpCode})
            </p>
            <form onSubmit={submitProvision} className="space-y-3">
              <div>
                <label className="text-xs opacity-75">Assigned Portal Employee ID *</label>
                <input required value={form.customEmployeeCode} onChange={(e) => setForm({ ...form, customEmployeeCode: e.target.value })} className={inputCls} />
              </div>
              <div>
                <label className="text-xs opacity-75">Initial Password *</label>
                <input required type="password" minLength={6} value={form.initialPassword} onChange={(e) => setForm({ ...form, initialPassword: e.target.value })} className={inputCls} />
              </div>
              <div>
                <label className="text-xs opacity-75">Assigned Workplace</label>
                <select value={form.locationId} onChange={(e) => setForm({ ...form, locationId: e.target.value })} className={inputCls}>
                  <option value="">Select Location</option>
                  {locations.map((l) => <option key={l.id} value={l.id}>{l.name} ({l.radiusMeters}m)</option>)}
                </select>
              </div>
              <div className="flex justify-end gap-2 pt-2">
                <button type="button" onClick={() => setProvisionTarget(null)} className="px-4 py-2 rounded-xl border border-slate-500/30 text-xs cursor-pointer">Cancel</button>
                <button type="submit" className="px-4 py-2 rounded-xl bg-blue-600 text-white text-xs font-semibold cursor-pointer">Create Account</button>
              </div>
            </form>
          </div>
        </div>
      )}

      {/* Reset Password Modal */}
      {resetTarget && (
        <div className="fixed inset-0 z-50 bg-slate-950/70 backdrop-blur-sm flex items-center justify-center p-4">
          <div className={`w-full max-w-md rounded-2xl border p-6 shadow-2xl ${cardBase}`}>
            <h3 className="text-base font-semibold mb-1">Reset Password</h3>
            <p className="text-xs opacity-70 mb-4">{resetTarget.name} ({resetTarget.portalEmployeeId})</p>
            <form onSubmit={submitResetPassword} className="space-y-3">
              <div>
                <label className="text-xs opacity-75">New Temporary Password *</label>
                <input required type="password" minLength={6} value={newPassword} onChange={(e) => setNewPassword(e.target.value)} className={inputCls} />
              </div>
              <div className="flex justify-end gap-2 pt-2">
                <button type="button" onClick={() => setResetTarget(null)} className="px-4 py-2 rounded-xl border border-slate-500/30 text-xs cursor-pointer">Cancel</button>
                <button type="submit" className="px-4 py-2 rounded-xl bg-amber-600 text-white text-xs font-semibold cursor-pointer">Reset Password</button>
              </div>
            </form>
          </div>
        </div>
      )}
    </div>
  );
}
