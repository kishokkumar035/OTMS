import { useCallback, useEffect, useState } from 'react';
import {
  Building2, RefreshCw, ShieldAlert, CheckCircle2, Ban, Activity, Users,
  Database, Trash2, UserX, Bell, Clock, ChevronDown, ChevronUp,
  AlertTriangle, Server, HardDrive, Eye, X, Check,
} from 'lucide-react';
import { apiFetch } from '../../api/client';
import { useTheme } from '../../context/ThemeContext';
import { useToast } from '../../context/ToastContext';

function Badge({ children, color = 'slate' }) {
  const map = {
    green:  'bg-emerald-500/15 text-emerald-400 border-emerald-500/30',
    red:    'bg-rose-500/15 text-rose-400 border-rose-500/30',
    amber:  'bg-amber-500/15 text-amber-400 border-amber-500/30',
    cyan:   'bg-cyan-500/15 text-cyan-400 border-cyan-500/30',
    slate:  'bg-slate-700/40 text-slate-300 border-slate-600/40',
  };
  return (
    <span className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] font-semibold border ${map[color]}`}>
      {children}
    </span>
  );
}

function Section({ title, icon: Icon, iconColor = 'text-cyan-400', children, dark }) {
  const base = dark ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl' : 'bg-white border-slate-200 text-slate-800 shadow-sm';
  return (
    <div className={`rounded-2xl border p-5 ${base}`}>
      <div className="flex items-center gap-2 mb-4">
        <Icon className={`w-5 h-5 ${iconColor}`} />
        <h2 className="text-base font-semibold">{title}</h2>
      </div>
      {children}
    </div>
  );
}

export default function PlatformTenantsPage() {
  const [tenants,      setTenants]      = useState([]);
  const [coreHealth,   setCoreHealth]   = useState(null);
  const [portalHealth, setPortalHealth] = useState(null);
  const [dbHealth,     setDbHealth]     = useState(null);
  const [requests,     setRequests]     = useState([]);
  const [users,        setUsers]        = useState([]);
  const [loading,      setLoading]      = useState(true);
  const [activeTab,    setActiveTab]    = useState('tenants'); // tenants | requests | users | db
  const [reviewModal,  setReviewModal]  = useState(null);     // { request }
  const [reviewNote,   setReviewNote]   = useState('');
  const [deleteModal,  setDeleteModal]  = useState(null);     // { user }
  const { dark } = useTheme();
  const { showToast } = useToast();

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  const loadAll = useCallback(async () => {
    setLoading(true);
    try {
      const [tenantList, cHealth, pHealth, reqs, userList, dbH] = await Promise.all([
        apiFetch('/api/platform/tenants',               { skipAuthRedirect: true }),
        apiFetch('/api/platform/system-health',         { skipAuthRedirect: true }).catch(() => null),
        apiFetch('/api/admin/emp-mgmt/platform/system-health', { skipAuthRedirect: true }).catch(() => null),
        apiFetch('/api/platform/deletion-requests',     { skipAuthRedirect: true }).catch(() => []),
        apiFetch('/api/platform/users',                 { skipAuthRedirect: true }).catch(() => []),
        apiFetch('/api/platform/db-health',             { skipAuthRedirect: true }).catch(() => null),
      ]);
      setTenants(Array.isArray(tenantList) ? tenantList : []);
      setCoreHealth(cHealth);
      setPortalHealth(pHealth);
      setRequests(Array.isArray(reqs) ? reqs : []);
      setUsers(Array.isArray(userList) ? userList : []);
      setDbHealth(dbH);
    } catch (err) {
      showToast(err.message || 'Failed to load platform data.', 'error');
    } finally {
      setLoading(false);
    }
  }, [showToast]);

  useEffect(() => { loadAll(); }, [loadAll]);

  const toggleStatus = async (tenant) => {
    const nextStatus = tenant.status === 'ACTIVE' ? 'SUSPENDED' : 'ACTIVE';
    try {
      await apiFetch(`/api/platform/tenants/${encodeURIComponent(tenant.tenantId)}/status`, {
        method: 'PATCH',
        body: JSON.stringify({ status: nextStatus }),
      });
      showToast(`${tenant.companyName} set to ${nextStatus}`);
      await loadAll();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const submitReview = async (decision) => {
    if (!reviewModal) return;
    try {
      const res = await apiFetch(`/api/platform/deletion-requests/${reviewModal.id}/review`, {
        method: 'POST',
        body: JSON.stringify({ decision, reviewNote }),
      });
      showToast(res.message || `Request ${decision.toLowerCase()}d.`);
      setReviewModal(null);
      setReviewNote('');
      await loadAll();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const confirmDeleteUser = async () => {
    if (!deleteModal) return;
    try {
      const res = await apiFetch(`/api/platform/users/${deleteModal.id}`, { method: 'DELETE' });
      showToast(res.message || 'User deleted.');
      setDeleteModal(null);
      await loadAll();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const pendingCount = requests.filter(r => r.status === 'PENDING').length;

  const tabs = [
    { id: 'tenants',  label: 'Workspaces',        icon: Building2 },
    { id: 'requests', label: 'Deletion Requests',  icon: Bell, badge: pendingCount },
    { id: 'users',    label: 'Admin Users',         icon: Users },
    { id: 'db',       label: 'Database Health',     icon: Database },
  ];

  return (
    <div className="space-y-6">
      {/* Header */}
      <div className="flex flex-wrap items-center justify-between gap-3">
        <div>
          <div className="inline-flex items-center gap-1.5 px-2.5 py-0.5 rounded-full bg-amber-500/15 border border-amber-400/30 text-amber-400 text-[11px] font-semibold mb-1.5">
            <ShieldAlert className="w-3.5 h-3.5" />
            Platform Owner Console — Super Admin Only
          </div>
          <h1 className="text-2xl font-bold">Client Organizations & Infrastructure</h1>
        </div>
        <button onClick={loadAll} className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold cursor-pointer">
          <RefreshCw className={`w-4 h-4 ${loading ? 'animate-spin' : ''}`} />
          Refresh
        </button>
      </div>

      {/* Summary Cards */}
      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
        <div className={`rounded-2xl border p-5 ${cardBase}`}>
          <div className="flex items-center gap-2 text-xs uppercase tracking-wider opacity-70 mb-2">
            <Activity className="w-4 h-4 text-emerald-400" /> Core Backend Datastore
          </div>
          <p className={`text-lg font-bold ${coreHealth?.status === 'UP' ? 'text-emerald-400' : 'text-rose-400'}`}>
            {coreHealth?.dbStatus ? coreHealth.dbStatus.toUpperCase() : 'UNKNOWN'}
          </p>
          <p className="text-xs opacity-65 mt-1">
            Tenants: {coreHealth?.tenantCount ?? '—'} • Admins: {coreHealth?.adminUserCount ?? '—'}
          </p>
        </div>
        <div className={`rounded-2xl border p-5 ${cardBase}`}>
          <div className="flex items-center gap-2 text-xs uppercase tracking-wider opacity-70 mb-2">
            <Activity className="w-4 h-4 text-cyan-400" /> Portal Backend Datastores
          </div>
          <p className={`text-lg font-bold ${portalHealth?.status === 'UP' ? 'text-emerald-400' : 'text-amber-400'}`}>
            {portalHealth ? `${portalHealth.employeeDatabase} / ${portalHealth.coreDirectoryDatabase}` : 'UNAVAILABLE'}
          </p>
          <p className="text-xs opacity-65 mt-1">
            Directory employees: {portalHealth?.totalEmployeesAcrossTenants ?? '—'}
          </p>
        </div>
        <div className={`rounded-2xl border p-5 ${cardBase}`}>
          <div className="flex items-center gap-2 text-xs uppercase tracking-wider opacity-70 mb-2">
            <Users className="w-4 h-4 text-indigo-400" /> Active Workspaces
          </div>
          <p className="text-lg font-bold">
            {tenants.filter(t => t.status === 'ACTIVE').length} / {tenants.length}
          </p>
          <p className="text-xs opacity-65 mt-1">Commercial client organizations registered</p>
        </div>
      </div>

      {/* Tabs */}
      <div className={`rounded-2xl border ${cardBase}`}>
        <div className="flex border-b border-slate-800/50 overflow-x-auto">
          {tabs.map(tab => (
            <button
              key={tab.id}
              onClick={() => setActiveTab(tab.id)}
              className={`flex items-center gap-2 px-5 py-3.5 text-xs font-semibold whitespace-nowrap cursor-pointer transition border-b-2 ${
                activeTab === tab.id
                  ? 'border-cyan-400 text-cyan-400'
                  : 'border-transparent text-slate-400 hover:text-slate-200'
              }`}
            >
              <tab.icon className="w-4 h-4" />
              {tab.label}
              {tab.badge > 0 && (
                <span className="ml-1 px-1.5 py-0.5 rounded-full bg-rose-500 text-white text-[10px] font-bold">
                  {tab.badge}
                </span>
              )}
            </button>
          ))}
        </div>

        <div className="p-5">

          {/* ── TENANTS TAB ─────────────────────────────────────────── */}
          {activeTab === 'tenants' && (
            <div className="overflow-x-auto">
              <table className="w-full text-xs">
                <thead>
                  <tr className={dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-700'}>
                    {['Tenant ID','Company','Industry','Contact','Admins','Employees','Status','Action'].map(h => (
                      <th key={h} className="text-left px-3 py-2.5 first:rounded-l-lg last:rounded-r-lg last:text-right">{h}</th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {tenants.length === 0 ? (
                    <tr><td colSpan={8} className="py-10 text-center opacity-50">No tenants found.</td></tr>
                  ) : tenants.map(t => (
                    <tr key={t.tenantId} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                      <td className="px-3 py-2.5 font-mono font-semibold text-cyan-400">{t.tenantId}</td>
                      <td className="px-3 py-2.5 font-medium">{t.companyName}</td>
                      <td className="px-3 py-2.5 opacity-80">{t.industry || '—'}</td>
                      <td className="px-3 py-2.5 opacity-80">{t.email || t.phone || '—'}</td>
                      <td className="px-3 py-2.5 text-right">{t.adminCount ?? 0}</td>
                      <td className="px-3 py-2.5 text-right">{t.employeeCount ?? 0}</td>
                      <td className="px-3 py-2.5">
                        <Badge color={t.status === 'ACTIVE' ? 'green' : 'red'}>
                          {t.status === 'ACTIVE' ? <CheckCircle2 className="w-3 h-3" /> : <Ban className="w-3 h-3" />}
                          {t.status}
                        </Badge>
                      </td>
                      <td className="px-3 py-2.5 text-right">
                        {t.tenantId !== 'TNT-DEFAULT' && (
                          <button
                            onClick={() => toggleStatus(t)}
                            className={`px-3 py-1 rounded-lg text-[11px] font-semibold cursor-pointer ${
                              t.status === 'ACTIVE'
                                ? 'bg-rose-500/20 text-rose-300 hover:bg-rose-500/30'
                                : 'bg-emerald-500/20 text-emerald-300 hover:bg-emerald-500/30'
                            }`}
                          >
                            {t.status === 'ACTIVE' ? 'Suspend' : 'Activate'}
                          </button>
                        )}
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {/* ── DELETION REQUESTS TAB ───────────────────────────────── */}
          {activeTab === 'requests' && (
            <div className="space-y-3">
              {requests.length === 0 ? (
                <p className="text-center py-10 opacity-50 text-sm">No deletion or deactivation requests.</p>
              ) : requests.map(r => (
                <div key={r.id} className={`rounded-xl border p-4 ${dark ? 'border-slate-700 bg-slate-800/40' : 'border-slate-200 bg-slate-50'}`}>
                  <div className="flex flex-wrap items-start justify-between gap-3">
                    <div>
                      <div className="flex items-center gap-2 flex-wrap">
                        <span className="font-semibold text-sm">{r.requestingFullName}</span>
                        <span className="text-xs opacity-60">@{r.requestingUsername}</span>
                        <Badge color={r.type === 'ACCOUNT_DELETE' ? 'red' : 'amber'}>
                          {r.type === 'ACCOUNT_DELETE' ? <Trash2 className="w-3 h-3" /> : <UserX className="w-3 h-3" />}
                          {r.type === 'ACCOUNT_DELETE' ? 'Delete Workspace' : 'Deactivate Account'}
                        </Badge>
                        <Badge color={r.status === 'PENDING' ? 'amber' : r.status === 'APPROVED' ? 'green' : 'red'}>
                          {r.status}
                        </Badge>
                      </div>
                      <p className="text-xs text-cyan-400 font-mono mt-1">{r.tenantId} — {r.companyName}</p>
                      <p className="text-xs opacity-70 mt-1"><span className="font-medium">Reason:</span> {r.reason}</p>
                      {r.reviewNote && (
                        <p className="text-xs opacity-70 mt-0.5"><span className="font-medium">Review note:</span> {r.reviewNote}</p>
                      )}
                      <p className="text-[11px] opacity-50 mt-1">
                        Submitted: {new Date(r.createdAt).toLocaleString()}
                        {r.reviewedAt && ` • Reviewed: ${new Date(r.reviewedAt).toLocaleString()} by @${r.reviewedByUsername}`}
                      </p>
                    </div>
                    {r.status === 'PENDING' && (
                      <button
                        onClick={() => { setReviewModal(r); setReviewNote(''); }}
                        className="flex items-center gap-1.5 px-3 py-1.5 rounded-lg bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold cursor-pointer"
                      >
                        <Eye className="w-3.5 h-3.5" /> Review
                      </button>
                    )}
                  </div>
                </div>
              ))}
            </div>
          )}

          {/* ── USERS TAB ───────────────────────────────────────────── */}
          {activeTab === 'users' && (
            <div className="overflow-x-auto">
              <table className="w-full text-xs">
                <thead>
                  <tr className={dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-700'}>
                    {['Username','Full Name','Role','Tenant ID','Email','Joined','Action'].map(h => (
                      <th key={h} className="text-left px-3 py-2.5 first:rounded-l-lg last:rounded-r-lg last:text-right">{h}</th>
                    ))}
                  </tr>
                </thead>
                <tbody>
                  {users.length === 0 ? (
                    <tr><td colSpan={7} className="py-10 text-center opacity-50">No admin users found.</td></tr>
                  ) : users.map(u => (
                    <tr key={u.id} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                      <td className="px-3 py-2.5 font-mono font-semibold text-cyan-400">@{u.username}</td>
                      <td className="px-3 py-2.5 font-medium">{u.fullName}</td>
                      <td className="px-3 py-2.5">
                        <Badge color={u.role === 'super_admin' ? 'amber' : 'cyan'}>{u.role}</Badge>
                      </td>
                      <td className="px-3 py-2.5 font-mono opacity-80">{u.tenantId}</td>
                      <td className="px-3 py-2.5 opacity-70">{u.email || '—'}</td>
                      <td className="px-3 py-2.5 opacity-60">{u.createdAt ? new Date(u.createdAt).toLocaleDateString() : '—'}</td>
                      <td className="px-3 py-2.5 text-right">
                        <button
                          onClick={() => setDeleteModal(u)}
                          className="inline-flex items-center gap-1 px-2.5 py-1 rounded-lg bg-rose-500/20 hover:bg-rose-500/30 text-rose-300 text-[11px] font-semibold cursor-pointer"
                        >
                          <Trash2 className="w-3 h-3" /> Delete
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}

          {/* ── DB HEALTH TAB ───────────────────────────────────────── */}
          {activeTab === 'db' && (
            <div className="space-y-4">
              {!dbHealth ? (
                <p className="text-center py-10 opacity-50 text-sm">No database health data available.</p>
              ) : (
                <>
                  {/* Core MongoDB */}
                  <DbHealthCard db={dbHealth.coreDatabase} label="Core Backend — MongoDB" dark={dark} />

                  {/* Portal databases from portalHealth */}
                  {portalHealth && (
                    <div className={`rounded-xl border p-4 ${dark ? 'border-slate-700 bg-slate-800/30' : 'border-slate-200 bg-slate-50'}`}>
                      <div className="flex items-center gap-2 mb-3">
                        <Server className="w-4 h-4 text-cyan-400" />
                        <span className="text-sm font-semibold">Employee Portal Backend (port 8081)</span>
                        <Badge color={portalHealth.status === 'UP' ? 'green' : 'red'}>
                          {portalHealth.status === 'UP' ? <CheckCircle2 className="w-3 h-3" /> : <AlertTriangle className="w-3 h-3" />}
                          {portalHealth.status ?? 'UNKNOWN'}
                        </Badge>
                      </div>
                      <div className="grid grid-cols-1 sm:grid-cols-2 gap-3 text-xs">
                        <div className={`rounded-lg p-3 ${dark ? 'bg-slate-900/50' : 'bg-white border border-slate-200'}`}>
                          <p className="opacity-60 mb-1 uppercase tracking-wide text-[10px]">Employee Database (PostgreSQL)</p>
                          <Badge color={portalHealth.employeeDatabase === 'CONNECTED' ? 'green' : 'red'}>
                            {portalHealth.employeeDatabase ?? 'UNKNOWN'}
                          </Badge>
                        </div>
                        <div className={`rounded-lg p-3 ${dark ? 'bg-slate-900/50' : 'bg-white border border-slate-200'}`}>
                          <p className="opacity-60 mb-1 uppercase tracking-wide text-[10px]">Core Directory (MongoDB read)</p>
                          <Badge color={portalHealth.coreDirectoryDatabase === 'CONNECTED' ? 'green' : 'red'}>
                            {portalHealth.coreDirectoryDatabase ?? 'UNKNOWN'}
                          </Badge>
                          <p className="opacity-60 mt-1">Employees indexed: {portalHealth.totalEmployeesAcrossTenants ?? '—'}</p>
                        </div>
                      </div>
                    </div>
                  )}
                </>
              )}
            </div>
          )}

        </div>
      </div>

      {/* ── Review Modal ─────────────────────────────────────────────── */}
      {reviewModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 backdrop-blur-sm p-4">
          <div className={`w-full max-w-md rounded-2xl border p-6 ${dark ? 'bg-slate-900 border-slate-700 text-slate-100' : 'bg-white border-slate-200 text-slate-800'}`}>
            <div className="flex items-center justify-between mb-4">
              <h3 className="font-bold text-base">Review Request</h3>
              <button onClick={() => setReviewModal(null)} className="text-slate-400 hover:text-white cursor-pointer"><X className="w-5 h-5" /></button>
            </div>
            <div className="space-y-2 text-xs mb-4">
              <p><span className="opacity-60">From:</span> {reviewModal.requestingFullName} (@{reviewModal.requestingUsername})</p>
              <p><span className="opacity-60">Company:</span> {reviewModal.companyName} — <span className="font-mono text-cyan-400">{reviewModal.tenantId}</span></p>
              <p><span className="opacity-60">Type:</span> <Badge color={reviewModal.type === 'ACCOUNT_DELETE' ? 'red' : 'amber'}>{reviewModal.type}</Badge></p>
              <p><span className="opacity-60">Reason:</span> {reviewModal.reason}</p>
            </div>
            <textarea
              value={reviewNote}
              onChange={e => setReviewNote(e.target.value)}
              placeholder="Optional review note (shown to admin)…"
              rows={3}
              className={`w-full text-xs rounded-xl border px-3 py-2 mb-4 resize-none focus:outline-none focus:border-cyan-400 ${dark ? 'bg-slate-800 border-slate-700 text-white' : 'bg-slate-50 border-slate-300 text-slate-800'}`}
            />
            <div className="flex gap-3">
              <button
                onClick={() => submitReview('REJECT')}
                className="flex-1 py-2 rounded-xl bg-slate-700 hover:bg-slate-600 text-slate-200 text-sm font-semibold flex items-center justify-center gap-1.5 cursor-pointer"
              >
                <X className="w-4 h-4" /> Reject
              </button>
              <button
                onClick={() => submitReview('APPROVE')}
                className="flex-1 py-2 rounded-xl bg-rose-600 hover:bg-rose-500 text-white text-sm font-semibold flex items-center justify-center gap-1.5 cursor-pointer"
              >
                <Check className="w-4 h-4" /> Approve & Execute
              </button>
            </div>
            {reviewModal.type === 'ACCOUNT_DELETE' && (
              <p className="text-[11px] text-rose-400 mt-3 text-center">
                ⚠ Approving ACCOUNT_DELETE will permanently wipe all data for this workspace.
              </p>
            )}
          </div>
        </div>
      )}

      {/* ── Delete User Confirm Modal ────────────────────────────────── */}
      {deleteModal && (
        <div className="fixed inset-0 z-50 flex items-center justify-center bg-black/60 backdrop-blur-sm p-4">
          <div className={`w-full max-w-sm rounded-2xl border p-6 ${dark ? 'bg-slate-900 border-slate-700 text-slate-100' : 'bg-white border-slate-200 text-slate-800'}`}>
            <div className="flex items-center gap-3 mb-4">
              <AlertTriangle className="w-6 h-6 text-rose-400" />
              <h3 className="font-bold text-base">Delete User Account</h3>
            </div>
            <p className="text-sm mb-1">You are about to permanently delete:</p>
            <p className="text-sm font-semibold text-rose-300 mb-1">@{deleteModal.username} — {deleteModal.fullName}</p>
            <p className="text-xs opacity-60 mb-5">Tenant: <span className="font-mono">{deleteModal.tenantId}</span></p>
            <div className="flex gap-3">
              <button onClick={() => setDeleteModal(null)} className="flex-1 py-2 rounded-xl bg-slate-700 hover:bg-slate-600 text-sm font-semibold cursor-pointer">
                Cancel
              </button>
              <button onClick={confirmDeleteUser} className="flex-1 py-2 rounded-xl bg-rose-600 hover:bg-rose-500 text-white text-sm font-semibold cursor-pointer">
                Delete
              </button>
            </div>
          </div>
        </div>
      )}
    </div>
  );
}

function DbHealthCard({ db, label, dark }) {
  if (!db) return null;
  const connected = db.status === 'CONNECTED';
  const fmtBytes = (n) => {
    if (n == null) return '—';
    const mb = Number(n) / (1024 * 1024);
    return mb >= 1 ? `${mb.toFixed(1)} MB` : `${(Number(n) / 1024).toFixed(1)} KB`;
  };
  return (
    <div className={`rounded-xl border p-4 ${dark ? 'border-slate-700 bg-slate-800/30' : 'border-slate-200 bg-slate-50'}`}>
      <div className="flex items-center gap-2 mb-3 flex-wrap">
        <HardDrive className="w-4 h-4 text-indigo-400" />
        <span className="text-sm font-semibold">{label}</span>
        <Badge color={connected ? 'green' : 'red'}>
          {connected ? <CheckCircle2 className="w-3 h-3" /> : <AlertTriangle className="w-3 h-3" />}
          {db.status}
        </Badge>
        <span className="text-xs opacity-60 font-mono">{db.type} @ {db.host}</span>
      </div>
      {connected ? (
        <div className="grid grid-cols-2 sm:grid-cols-3 gap-2 text-xs">
          {[
            { label: 'Database',    value: db.database },
            { label: 'Collections', value: Array.isArray(db.collections) ? db.collections.join(', ') : '—' },
            { label: 'Documents',   value: db.objects?.toLocaleString() ?? '—' },
            { label: 'Data Size',   value: fmtBytes(db.dataSize) },
            { label: 'Storage',     value: fmtBytes(db.storageSize) },
            { label: 'Tenants',     value: db.tenantCount ?? '—' },
            { label: 'Admin Users', value: db.userCount ?? '—' },
            { label: 'Employees',   value: db.employeeCount ?? '—' },
          ].map(item => (
            <div key={item.label} className={`rounded-lg p-2.5 ${dark ? 'bg-slate-900/60' : 'bg-white border border-slate-200'}`}>
              <p className="opacity-50 text-[10px] uppercase tracking-wide mb-0.5">{item.label}</p>
              <p className="font-medium text-xs break-all">{item.value}</p>
            </div>
          ))}
        </div>
      ) : (
        <div className={`rounded-lg p-3 text-xs ${dark ? 'bg-rose-900/20 border border-rose-500/20' : 'bg-rose-50 border border-rose-200'}`}>
          <p className="font-semibold text-rose-400 mb-1">Connection Error</p>
          <p className="opacity-80 font-mono break-all">{db.error}</p>
        </div>
      )}
    </div>
  );
}
