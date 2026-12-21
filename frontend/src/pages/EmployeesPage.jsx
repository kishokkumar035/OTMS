import { useCallback, useEffect, useState } from 'react';
import { AnimatePresence, motion } from 'framer-motion';
import {
  Plus, Search, Eye, Pencil, X, UserCheck, KeyRound, MapPin, ShieldCheck, Clock, Download
} from 'lucide-react';
import { apiFetch, getToken } from '../api/client';
import { useTheme } from '../context/ThemeContext';
import { useToast } from '../context/ToastContext';
import { getTodayLocal } from '../api/dateUtils';

const DEFAULT_DEPARTMENTS = [
  'Software Development',
  'IT Operations (IT Ops)',
  'Network & Infrastructure',
  'Cybersecurity',
  'Data & Analytics',
  'Technical Support',
  'Project Management Office (PMO)',
  'Quality Assurance (QA)',
  'Human Resources (HR)',
  'Finance & Accounts',
  'Administration',
  'Marketing & Sales',
  'Legal & Compliance',
  'Operations',
];

const DEFAULT_ROLES = [
  'Software Engineer',
  'Senior Software Engineer',
  'Network Administrator',
  'System Analyst',
  'Database Administrator (DBA)',
  'Cybersecurity Analyst',
  'IT Support Specialist',
  'Project Manager',
  'QA Tester',
  'DevOps Engineer',
  'HR Manager',
  'HR Executive',
  'Accountant',
  'Finance Manager',
  'Business Analyst',
  'Data Analyst',
  'Team Lead',
  'Department Head',
  'Director',
  'CEO / MD',
];

const EMPTY_FORM = {
  id: null,
  name: '',
  email: '',
  phone: '',
  department: '',
  role: '',
  joinDate: getTodayLocal(),
  status: 'active',
  createPortalAccount: false,
  customEmployeeCode: '',
  initialPassword: '',
  locationId: '',
};

export default function EmployeesPage() {
  const [employees, setEmployees] = useState([]);
  const [portalMap, setPortalMap] = useState({});
  const [locations, setLocations] = useState([]);
  const [search, setSearch] = useState('');
  const [filterDept, setFilterDept] = useState('');
  const [filterStatus, setFilterStatus] = useState('');
  const [showForm, setShowForm] = useState(false);
  const [form, setForm] = useState(EMPTY_FORM);
  const [viewEmp, setViewEmp] = useState(null);
  const [empAttendance, setEmpAttendance] = useState([]);
  const [loading, setLoading] = useState(true);
  // Custom lists stored in localStorage so they persist
  const [customDepts, setCustomDepts] = useState(() => {
    try { return JSON.parse(localStorage.getItem('otms_custom_depts') || '[]'); } catch { return []; }
  });
  const [customRoles, setCustomRoles] = useState(() => {
    try { return JSON.parse(localStorage.getItem('otms_custom_roles') || '[]'); } catch { return []; }
  });
  const [newDept, setNewDept] = useState('');
  const [newRole, setNewRole] = useState('');
  const { dark } = useTheme();
  const { showToast } = useToast();

  const allDepts = [...DEFAULT_DEPARTMENTS, ...customDepts];
  const allRoles = [...DEFAULT_ROLES, ...customRoles];

  const addCustomDept = () => {
    const val = newDept.trim();
    if (!val || allDepts.includes(val)) return;
    const updated = [...customDepts, val];
    setCustomDepts(updated);
    localStorage.setItem('otms_custom_depts', JSON.stringify(updated));
    setForm((f) => ({ ...f, department: val }));
    setNewDept('');
  };

  const addCustomRole = () => {
    const val = newRole.trim();
    if (!val || allRoles.includes(val)) return;
    const updated = [...customRoles, val];
    setCustomRoles(updated);
    localStorage.setItem('otms_custom_roles', JSON.stringify(updated));
    setForm((f) => ({ ...f, role: val }));
    setNewRole('');
  };

  const loadEmployees = useCallback(async () => {
    setLoading(true);
    try {
      const qs = new URLSearchParams();
      if (search) qs.set('search', search);
      if (filterDept) qs.set('department', filterDept);
      if (filterStatus) qs.set('status', filterStatus);
      const [data, unified, locs] = await Promise.all([
        apiFetch(`/api/employees?${qs.toString()}`),
        apiFetch('/api/admin/emp-mgmt/employees', { skipAuthRedirect: true }).catch(() => []),
        apiFetch('/api/admin/emp-mgmt/locations', { skipAuthRedirect: true }).catch(() => []),
      ]);
      setEmployees(data);
      const map = {};
      if (Array.isArray(unified)) {
        unified.forEach((u) => {
          map[u.externalEmployeeId] = u;
        });
      }
      setPortalMap(map);
      if (Array.isArray(locs)) setLocations(locs);
    } catch (err) {
      showToast(err.message, 'error');
    } finally {
      setLoading(false);
    }
  }, [search, filterDept, filterStatus, showToast]);

  useEffect(() => {
    const t = setTimeout(loadEmployees, 180);
    return () => clearTimeout(t);
  }, [loadEmployees]);

  const openAdd = () => {
    setForm({ ...EMPTY_FORM, joinDate: getTodayLocal() });
    setShowForm(true);
  };

  const openEdit = (emp) => {
    const portalInfo = portalMap[emp.id];
    setForm({
      id: emp.id,
      name: emp.name || '',
      email: emp.email || '',
      phone: emp.phone || '',
      department: emp.department || '',
      role: emp.role || '',
      joinDate: emp.joinDate || getTodayLocal(),
      status: emp.status || 'active',
      createPortalAccount: false,
      customEmployeeCode: portalInfo?.portalEmployeeId || '',
      initialPassword: '',
      locationId: portalInfo?.assignedLocation?.id ? String(portalInfo.assignedLocation.id) : '',
    });
    setShowForm(true);
    setViewEmp(null);
  };

  const openDetails = async (emp) => {
    setViewEmp(emp);
    setEmpAttendance([]);
    const portalInfo = portalMap[emp.id];
    if (portalInfo?.portalEmployeeId) {
      // Portal account exists — use GPS portal attendance records
      try {
        const recs = await apiFetch(
          `/api/admin/emp-mgmt/employees/${encodeURIComponent(portalInfo.portalEmployeeId)}/attendance`,
          { skipAuthRedirect: true }
        );
        setEmpAttendance(Array.isArray(recs) ? recs : []);
      } catch {
        setEmpAttendance([]);
      }
    } else if (emp.id) {
      // No portal account — fetch attendance directly from otms_attendance by MongoDB _id
      try {
        const res = await apiFetch(
          `/api/admin/emp-mgmt/otms-employees/${encodeURIComponent(emp.id)}/attendance`,
          { skipAuthRedirect: true }
        );
        // Normalize MongoDB attendance records to match the display format
        const rawRecs = Array.isArray(res?.attendance) ? res.attendance : [];
        const normalized = rawRecs.map((r) => {
          const parsed = r.checkInTime ? new Date(`${r.date}T${r.checkInTime}`) : null;
          return {
            id: r.id,
            attendanceDate: r.date,
            checkInTime: parsed && !Number.isNaN(parsed.getTime()) ? parsed.toISOString() : null,
            checkOutTime: null,
            status: r.status,
            verificationStatus: 'OTMS_KIOSK',
            source: 'KIOSK',
            manualReason: r.remarks || '',
          };
        });
        setEmpAttendance(normalized);
      } catch {
        setEmpAttendance([]);
      }
    }
  };

  const handleSave = async (e) => {
    e.preventDefault();
    try {
      if (form.id) {
        await apiFetch(`/api/employees/${form.id}`, {
          method: 'PUT',
          body: JSON.stringify(form),
        });
        const portalInfo = portalMap[form.id];
        if (form.locationId && portalInfo?.portalEmployeeId) {
          await apiFetch('/api/admin/emp-mgmt/locations/assign-employee', {
            method: 'POST',
            body: JSON.stringify({ subjectId: portalInfo.portalEmployeeId, locationId: Number(form.locationId) }),
            skipAuthRedirect: true,
          }).catch(() => {});
        }
        showToast('Employee updated successfully');
      } else {
        const created = await apiFetch('/api/employees', {
          method: 'POST',
          body: JSON.stringify(form),
        });
        if (form.createPortalAccount && form.initialPassword && created?.id) {
          await apiFetch('/api/admin/emp-mgmt/accounts', {
            method: 'POST',
            body: JSON.stringify({
              externalEmployeeId: created.id,
              customEmployeeCode: form.customEmployeeCode || null,
              initialPassword: form.initialPassword,
              locationId: form.locationId ? Number(form.locationId) : null,
              mustChangePassword: false,
            }),
            skipAuthRedirect: true,
          });
          showToast('Employee and portal account created successfully');
        } else {
          showToast('Employee added successfully');
        }
      }
      setShowForm(false);
      await loadEmployees();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const handleQuickStatus = async (emp, nextStatus) => {
    try {
      await apiFetch(`/api/employees/${emp.id}/status`, {
        method: 'PATCH',
        body: JSON.stringify({ status: nextStatus }),
      });
      showToast(`${emp.name} marked ${nextStatus}`);
      await loadEmployees();
    } catch (err) {
      showToast(err.message, 'error');
    }
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-900 shadow-sm';

  const inputCls = `w-full mt-1 px-3 py-2 rounded-xl border text-sm outline-none focus:ring-2 focus:ring-cyan-500/30 ${
    dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'
  }`;

  const subText = dark ? 'text-slate-400' : 'text-slate-500';

  return (
    <div className="space-y-6">
      <div className="flex items-center justify-between">
        <div>
          <h1 className={`text-2xl font-bold ${dark ? 'text-white' : 'text-slate-900'}`}>Employee Management</h1>
          <p className={`text-xs mt-0.5 ${subText}`}>
            Create, edit, assign workplaces, and manage employee lifecycle &amp; portal access.
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            onClick={async () => {
              try {
                const res = await fetch('/api/admin/emp-mgmt/exports/employees-excel', {
                  headers: { Authorization: `Bearer ${getToken()}` },
                });
                if (!res.ok) throw new Error('Excel export failed');
                const blob = await res.blob();
                const url = URL.createObjectURL(blob);
                const a = document.createElement('a');
                a.href = url;
                a.download = `otms_employees_${getTodayLocal()}.xlsx`;
                a.click();
                URL.revokeObjectURL(url);
                showToast('Employees Excel exported.');
              } catch (err) { showToast(err.message, 'error'); }
            }}
            className="inline-flex items-center gap-1.5 px-3.5 py-2 rounded-xl border border-emerald-500/40 text-emerald-400 hover:bg-emerald-500/10 text-xs font-semibold cursor-pointer"
          >
            <Download className="w-4 h-4" /> Export Excel
          </button>
          <motion.button
            whileTap={{ scale: 0.96 }}
            onClick={() => (showForm && !form.id ? setShowForm(false) : openAdd())}
            className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-gradient-to-r from-cyan-500 to-blue-600 text-white text-xs font-semibold shadow-lg shadow-cyan-500/20 cursor-pointer"
          >
            <Plus className="w-4 h-4" />
            Add Employee
          </motion.button>
        </div>
      </div>

      {/* Add / Edit Slide Card */}
      <AnimatePresence>
        {showForm && (
          <motion.div
            initial={{ opacity: 0, height: 0 }}
            animate={{ opacity: 1, height: 'auto' }}
            exit={{ opacity: 0, height: 0 }}
            className="overflow-hidden"
          >
            <div className={`rounded-2xl border p-6 ${cardBase}`}>
              <div className="flex items-center justify-between mb-4">
                <h3 className={`text-base font-semibold ${dark ? 'text-white' : 'text-slate-900'}`}>{form.id ? 'Edit Employee' : 'Add New Employee'}</h3>
                <button onClick={() => setShowForm(false)} className="opacity-60 hover:opacity-100 cursor-pointer">
                  <X className="w-5 h-5" />
                </button>
              </div>
              <form onSubmit={handleSave} className="grid grid-cols-1 md:grid-cols-3 gap-4">
                <div>
                  <label className={`text-xs font-medium ${dark ? 'text-slate-300' : 'text-slate-700'}`}>Full Name</label>
                  <input required value={form.name} onChange={(e) => setForm({ ...form, name: e.target.value })} className={inputCls} />
                </div>
                <div>
                  <label className={`text-xs font-medium ${dark ? 'text-slate-300' : 'text-slate-700'}`}>Email</label>
                  <input type="email" value={form.email} onChange={(e) => setForm({ ...form, email: e.target.value })} className={inputCls} />
                </div>
                <div>
                  <label className={`text-xs font-medium ${dark ? 'text-slate-300' : 'text-slate-700'}`}>Phone</label>
                  <input value={form.phone} onChange={(e) => setForm({ ...form, phone: e.target.value })} className={inputCls} />
                </div>
                <div>
                  <label className={`text-xs font-medium ${dark ? 'text-slate-300' : 'text-slate-700'}`}>Department</label>
                  <div className="flex gap-1.5 mt-1">
                    <select value={form.department} onChange={(e) => setForm({ ...form, department: e.target.value })}
                      className={`flex-1 px-3 py-2 rounded-xl border text-sm outline-none focus:ring-2 focus:ring-cyan-500/30 ${dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'}`}>
                      <option value="">Select Department</option>
                      {allDepts.map((d) => <option key={d} value={d}>{d}</option>)}
                    </select>
                  </div>
                  <div className="flex gap-1 mt-1.5">
                    <input value={newDept} onChange={(e) => setNewDept(e.target.value)} onKeyDown={(e) => e.key === 'Enter' && (e.preventDefault(), addCustomDept())}
                      placeholder="Add custom department…"
                      className={`flex-1 px-2.5 py-1.5 rounded-lg border text-xs outline-none ${dark ? 'bg-slate-950 border-slate-700 text-white placeholder:text-slate-500' : 'bg-white border-slate-300 text-slate-900 placeholder:text-slate-400'}`} />
                    <button type="button" onClick={addCustomDept} className="px-2.5 py-1.5 rounded-lg bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold cursor-pointer">+ Add</button>
                  </div>
                </div>
                <div>
                  <label className={`text-xs font-medium ${dark ? 'text-slate-300' : 'text-slate-700'}`}>Designation / Role</label>
                  <div className="flex gap-1.5 mt-1">
                    <select value={form.role} onChange={(e) => setForm({ ...form, role: e.target.value })}
                      className={`flex-1 px-3 py-2 rounded-xl border text-sm outline-none focus:ring-2 focus:ring-cyan-500/30 ${dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'}`}>
                      <option value="">Select Role</option>
                      {allRoles.map((r) => <option key={r} value={r}>{r}</option>)}
                    </select>
                  </div>
                  <div className="flex gap-1 mt-1.5">
                    <input value={newRole} onChange={(e) => setNewRole(e.target.value)} onKeyDown={(e) => e.key === 'Enter' && (e.preventDefault(), addCustomRole())}
                      placeholder="Add custom role / designation…"
                      className={`flex-1 px-2.5 py-1.5 rounded-lg border text-xs outline-none ${dark ? 'bg-slate-950 border-slate-700 text-white placeholder:text-slate-500' : 'bg-white border-slate-300 text-slate-900 placeholder:text-slate-400'}`} />
                    <button type="button" onClick={addCustomRole} className="px-2.5 py-1.5 rounded-lg bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold cursor-pointer">+ Add</button>
                  </div>
                </div>
                <div>
                  <label className={`text-xs font-medium ${dark ? 'text-slate-300' : 'text-slate-700'}`}>Join Date</label>
                  <input type="date" value={form.joinDate} onChange={(e) => setForm({ ...form, joinDate: e.target.value })} className={inputCls} />
                </div>

                {form.id ? (
                  <>
                    <div>
                      <label className={`text-xs font-medium ${dark ? 'text-slate-300' : 'text-slate-700'}`}>Status</label>
                      <select value={form.status} onChange={(e) => setForm({ ...form, status: e.target.value })} className={inputCls}>
                        <option value="active">Active</option>
                        <option value="deactivated">Deactivated</option>
                        <option value="terminated">Terminated</option>
                      </select>
                    </div>
                    {portalMap[form.id]?.hasPortalAccount && (
                      <div>
                        <label className={`text-xs font-medium ${dark ? 'text-slate-300' : 'text-slate-700'}`}>Assigned Workplace</label>
                        <select value={form.locationId} onChange={(e) => setForm({ ...form, locationId: e.target.value })} className={inputCls}>
                          <option value="">No Workplace Assigned</option>
                          {locations.map((l) => (
                            <option key={l.id} value={l.id}>{l.name} ({l.radiusMeters}m)</option>
                          ))}
                        </select>
                      </div>
                    )}
                  </>
                ) : (
                  <div className="md:col-span-3 pt-2 border-t border-slate-500/20 space-y-3">
                    <label className="inline-flex items-center gap-2 text-xs font-semibold cursor-pointer">
                      <input
                        type="checkbox"
                        checked={form.createPortalAccount}
                        onChange={(e) => setForm({ ...form, createPortalAccount: e.target.checked })}
                        className="rounded accent-cyan-500"
                      />
                      Also provision Employee Web Portal login &amp; workplace location
                    </label>
                    {form.createPortalAccount && (
                      <div className="grid grid-cols-1 md:grid-cols-3 gap-4">
                        <div>
                          <label className={`text-xs font-medium ${dark ? 'text-slate-300' : 'text-slate-700'}`}>Portal Employee ID (optional)</label>
                          <input
                            value={form.customEmployeeCode}
                            onChange={(e) => setForm({ ...form, customEmployeeCode: e.target.value })}
                            placeholder="Auto e.g. EMP-00009"
                            className={inputCls}
                          />
                        </div>
                        <div>
                          <label className={`text-xs font-medium ${dark ? 'text-slate-300' : 'text-slate-700'}`}>Initial Portal Password *</label>
                          <input
                            required={form.createPortalAccount}
                            type="password"
                            minLength={6}
                            value={form.initialPassword}
                            onChange={(e) => setForm({ ...form, initialPassword: e.target.value })}
                            placeholder="Min. 6 characters"
                            className={inputCls}
                          />
                        </div>
                        <div>
                          <label className={`text-xs font-medium ${dark ? 'text-slate-300' : 'text-slate-700'}`}>Assign Workplace</label>
                          <select value={form.locationId} onChange={(e) => setForm({ ...form, locationId: e.target.value })} className={inputCls}>
                            <option value="">Select Workplace (optional)</option>
                            {locations.map((l) => (
                              <option key={l.id} value={l.id}>{l.name} ({l.radiusMeters}m)</option>
                            ))}
                          </select>
                        </div>
                      </div>
                    )}
                  </div>
                )}

                <div className="md:col-span-3 flex gap-3 pt-2">
                  <button type="submit" className="px-5 py-2 rounded-xl bg-blue-600 hover:bg-blue-500 text-white text-xs font-semibold cursor-pointer">
                    {form.id ? 'Update Employee' : 'Save Employee'}
                  </button>
                  <button type="button" onClick={() => setShowForm(false)} className="px-4 py-2 rounded-xl border border-slate-500/30 text-xs cursor-pointer">
                    Close
                  </button>
                </div>
              </form>
            </div>
          </motion.div>
        )}
      </AnimatePresence>

      {/* Filters */}
      <div className={`rounded-2xl border p-4 flex flex-wrap gap-3 items-center ${cardBase}`}>
        <div className="relative flex-1 min-w-[220px]">
          <Search className="w-4 h-4 text-slate-400 absolute left-3 top-1/2 -translate-y-1/2" />
          <input
            value={search}
            onChange={(e) => setSearch(e.target.value)}
            placeholder="Search by name, email, EMP-ID..."
            className={`w-full pl-9 pr-3 py-2 rounded-xl border text-xs outline-none ${
              dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-slate-50 border-slate-300 text-slate-900'
            }`}
          />
        </div>
        <select
          value={filterDept}
          onChange={(e) => setFilterDept(e.target.value)}
          className={`px-3 py-2 rounded-xl border text-xs ${
            dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'
          }`}
        >
          <option value="">All Departments</option>
          {allDepts.map((d) => <option key={d} value={d}>{d}</option>)}
        </select>
        <select
          value={filterStatus}
          onChange={(e) => setFilterStatus(e.target.value)}
          className={`px-3 py-2 rounded-xl border text-xs ${
            dark ? 'bg-slate-950 border-slate-700 text-white' : 'bg-white border-slate-300 text-slate-900'
          }`}
        >
          <option value="">All Status</option>
          <option value="active">Active</option>
          <option value="deactivated">Deactivated</option>
          <option value="terminated">Terminated</option>
        </select>
        <button
          onClick={() => { setSearch(''); setFilterDept(''); setFilterStatus(''); }}
          className="px-3 py-2 rounded-xl border border-slate-500/30 text-xs opacity-75 hover:opacity-100 cursor-pointer"
        >
          Reset
        </button>
      </div>

      {/* Table */}
      <div className={`rounded-2xl border p-5 ${cardBase}`}>
        <h3 className={`text-base font-semibold mb-4 ${dark ? 'text-slate-300' : 'text-slate-700'}`}>
          Current Employees ({employees.length})
        </h3>
        <div className="overflow-x-auto">
          <table className="w-full text-sm">
            <thead>
              <tr className={`text-xs ${dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-600'}`}>
                <th className="text-left px-3 py-3 rounded-l-xl">Code</th>
                <th className="text-left px-3 py-3">Name</th>
                <th className="text-left px-3 py-3">Department</th>
                <th className="text-left px-3 py-3">Portal Access</th>
                <th className="text-left px-3 py-3">Assigned Workplace</th>
                <th className="text-left px-3 py-3">Status</th>
                <th className="text-right px-3 py-3 rounded-r-xl">Actions</th>
              </tr>
            </thead>
            <tbody>
              {loading ? (
                <tr><td colSpan={7} className={`py-8 text-center text-xs ${subText}`}>Loading employees...</td></tr>
              ) : employees.length === 0 ? (
                <tr><td colSpan={7} className={`py-8 text-center text-xs ${subText}`}>No employees found.</td></tr>
              ) : (
                employees.map((emp) => {
                  const p = portalMap[emp.id];
                  return (
                    <tr key={emp.id} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                      <td className={`px-3 py-3 font-mono text-xs ${dark ? 'text-slate-300' : 'text-slate-700'}`}>
                        <div>{p?.portalEmployeeId || emp.empCode}</div>
                        {p?.portalEmployeeId && p.portalEmployeeId !== emp.empCode && (
                          <div className={`text-[10px] ${dark ? 'text-slate-500' : 'text-slate-400'}`}>OTMS: {emp.empCode}</div>
                        )}
                      </td>
                      <td className="px-3 py-3">
                        <div className={`font-medium ${dark ? 'text-white' : 'text-slate-900'}`}>{emp.name}</div>
                        <div className={`text-[11px] ${dark ? 'text-slate-400' : 'text-slate-500'}`}>{emp.role}</div>
                      </td>
                      <td className={`px-3 py-3 text-xs ${dark ? 'text-slate-300' : 'text-slate-700'}`}>{emp.department}</td>
                      <td className="px-3 py-3 text-xs">
                        {p?.hasPortalAccount ? (
                          <span className={`inline-flex items-center gap-1 px-2 py-0.5 rounded-full text-[11px] border ${
                            p.accountStatus === 'ACTIVE'
                              ? 'bg-emerald-500/15 border-emerald-500/30 text-emerald-600'
                              : 'bg-amber-500/15 border-amber-500/30 text-amber-600'
                          }`}>
                            <ShieldCheck className="w-3 h-3" /> {p.accountStatus}
                          </span>
                        ) : (
                          <span className={`text-[11px] ${dark ? 'text-slate-500' : 'text-slate-400'}`}>Not provisioned</span>
                        )}
                      </td>
                      <td className="px-3 py-3 text-xs">
                        {p?.assignedLocation ? (
                          <span className={`inline-flex items-center gap-1 ${dark ? 'text-cyan-400' : 'text-cyan-600'}`}>
                            <MapPin className="w-3.5 h-3.5" /> {p.assignedLocation.name}
                          </span>
                        ) : (
                          <span className={dark ? 'text-slate-600' : 'text-slate-400'}>—</span>
                        )}
                      </td>
                      <td className="px-3 py-3">
                        <select
                          value={emp.status}
                          onChange={(e) => handleQuickStatus(emp, e.target.value)}
                          className={`px-2.5 py-1 rounded-full text-xs font-medium border cursor-pointer outline-none ${
                            emp.status === 'active'
                              ? 'bg-emerald-500/15 border-emerald-500/30 text-emerald-600'
                              : emp.status === 'deactivated'
                              ? 'bg-amber-500/15 border-amber-500/30 text-amber-600'
                              : 'bg-rose-500/15 border-rose-500/30 text-rose-600'
                          }`}
                        >
                          <option value="active">Active</option>
                          <option value="deactivated">Deactivated</option>
                          <option value="terminated">Terminated</option>
                        </select>
                      </td>
                      <td className="px-3 py-3">
                        <div className="flex justify-end gap-1.5">
                          <button
                            onClick={() => openDetails(emp)}
                            title="View Details & Attendance"
                            className="p-1.5 rounded-lg hover:bg-cyan-500/15 text-cyan-400 cursor-pointer"
                          >
                            <Eye className="w-4 h-4" />
                          </button>
                          <button
                            onClick={() => openEdit(emp)}
                            title="Edit"
                            className="p-1.5 rounded-lg hover:bg-blue-500/15 text-blue-400 cursor-pointer"
                          >
                            <Pencil className="w-4 h-4" />
                          </button>
                        </div>
                      </td>
                    </tr>
                  );
                })
              )}
            </tbody>
          </table>
        </div>
      </div>

      {/* Employee Details Modal */}
      <AnimatePresence>
        {viewEmp && (
          <motion.div
            initial={{ opacity: 0 }}
            animate={{ opacity: 1 }}
            exit={{ opacity: 0 }}
            onClick={() => setViewEmp(null)}
            className="fixed inset-0 z-50 bg-slate-950/70 backdrop-blur-sm flex items-center justify-center p-4"
          >
            <motion.div
              initial={{ opacity: 0, scale: 0.92, y: 12 }}
              animate={{ opacity: 1, scale: 1, y: 0 }}
              exit={{ opacity: 0, scale: 0.92 }}
              onClick={(e) => e.stopPropagation()}
              className={`w-full max-w-2xl rounded-2xl border shadow-2xl overflow-hidden ${cardBase}`}
            >
              <div className="px-6 py-4 bg-gradient-to-r from-cyan-500/20 to-blue-600/20 border-b border-white/10 flex items-center justify-between">
                <div className="flex items-center gap-2 font-semibold">
                  <UserCheck className="w-5 h-5 text-cyan-400" />
                  Employee Details &amp; Individual Attendance
                </div>
                <button onClick={() => setViewEmp(null)} className="opacity-70 hover:opacity-100 cursor-pointer">
                  <X className="w-5 h-5" />
                </button>
              </div>
              <div className="p-6 space-y-5 max-h-[75vh] overflow-y-auto">
                <div>
                  <div className="text-lg font-bold">{viewEmp.name}</div>
                  <div className="text-xs text-cyan-400">{viewEmp.role}</div>
                </div>
                <div className="grid grid-cols-2 sm:grid-cols-3 gap-4 text-xs pt-2 border-t border-slate-500/20">
                  <div><span className={`block mb-0.5 ${dark ? 'text-slate-400' : 'text-slate-500'}`}>OTMS CODE</span><span className={`font-mono font-semibold ${dark ? 'text-white' : 'text-slate-900'}`}>{viewEmp.empCode}</span></div>
                  <div><span className={`block mb-0.5 ${dark ? 'text-slate-400' : 'text-slate-500'}`}>PORTAL ID</span><span className={`font-mono font-semibold ${dark ? 'text-cyan-400' : 'text-cyan-600'}`}>{portalMap[viewEmp.id]?.portalEmployeeId || 'Not provisioned'}</span></div>
                  <div><span className={`block mb-0.5 ${dark ? 'text-slate-400' : 'text-slate-500'}`}>DEPARTMENT</span><span className={dark ? 'text-slate-200' : 'text-slate-800'}>{viewEmp.department || '-'}</span></div>
                  <div><span className={`block mb-0.5 ${dark ? 'text-slate-400' : 'text-slate-500'}`}>EMAIL</span><span className={dark ? 'text-cyan-400' : 'text-cyan-600'}>{viewEmp.email || '-'}</span></div>
                  <div><span className={`block mb-0.5 ${dark ? 'text-slate-400' : 'text-slate-500'}`}>PHONE</span><span className={dark ? 'text-slate-200' : 'text-slate-800'}>{viewEmp.phone || '-'}</span></div>
                  <div><span className={`block mb-0.5 ${dark ? 'text-slate-400' : 'text-slate-500'}`}>JOINED ON</span><span className={dark ? 'text-slate-200' : 'text-slate-800'}>{viewEmp.joinDate || '-'}</span></div>
                  <div><span className={`block mb-0.5 ${dark ? 'text-slate-400' : 'text-slate-500'}`}>STATUS</span><span className={`capitalize ${dark ? 'text-slate-200' : 'text-slate-800'}`}>{viewEmp.status}</span></div>
                  <div className="col-span-2">
                    <span className={`block mb-0.5 ${dark ? 'text-slate-400' : 'text-slate-500'}`}>WORKPLACE</span>
                    <span className={dark ? 'text-slate-200' : 'text-slate-800'}>{portalMap[viewEmp.id]?.assignedLocation?.name || 'Not assigned'}</span>
                  </div>
                </div>

                <div className="pt-3 border-t border-slate-500/20">
                  <h4 className={`text-xs font-semibold uppercase tracking-wider flex items-center gap-1.5 mb-2.5 ${dark ? 'text-slate-300' : 'text-slate-600'}`}>
                    <Clock className="w-3.5 h-3.5 text-cyan-400" />
                    {portalMap[viewEmp.id]?.hasPortalAccount
                      ? 'Recent Portal GPS Attendance'
                      : 'OTMS Kiosk Attendance History'}
                  </h4>
                  {empAttendance.length === 0 ? (
                    <p className={`text-xs ${dark ? 'text-slate-500' : 'text-slate-400'}`}>
                      {portalMap[viewEmp.id]?.hasPortalAccount
                        ? 'No portal attendance records found for this employee.'
                        : 'No kiosk attendance records found for this employee.'}
                    </p>
                  ) : (
                    <div className="overflow-x-auto">
                      <table className="w-full text-xs">
                        <thead>
                          <tr className={dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-600'}>
                            <th className="text-left px-2.5 py-2">Date</th>
                            <th className="text-left px-2.5 py-2">Check-In</th>
                            <th className="text-left px-2.5 py-2">Check-Out</th>
                            <th className="text-left px-2.5 py-2">Status</th>
                            <th className="text-left px-2.5 py-2">Verification</th>
                          </tr>
                        </thead>
                        <tbody>
                          {empAttendance.slice(0, 8).map((rec) => (
                            <tr key={rec.id} className={`border-b ${dark ? 'border-slate-700 text-slate-300' : 'border-slate-200 text-slate-700'}`}>
                              <td className="px-2.5 py-2 font-mono">{rec.attendanceDate}</td>
                              <td className="px-2.5 py-2 font-mono">{rec.checkInTime ? new Date(rec.checkInTime).toLocaleTimeString() : '—'}</td>
                              <td className="px-2.5 py-2 font-mono">{rec.checkOutTime ? new Date(rec.checkOutTime).toLocaleTimeString() : '—'}</td>
                              <td className="px-2.5 py-2 capitalize">{rec.status}</td>
                              <td className="px-2.5 py-2">{rec.verificationStatus}</td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  )}
                </div>
              </div>
              <div className="px-6 py-4 bg-black/15 flex justify-end gap-2">
                <button
                  onClick={() => openEdit(viewEmp)}
                  className="px-4 py-2 rounded-xl bg-blue-600 hover:bg-blue-500 text-white text-xs font-semibold cursor-pointer"
                >
                  Edit Employee
                </button>
                <button
                  onClick={() => setViewEmp(null)}
                  className="px-4 py-2 rounded-xl border border-slate-500/30 text-xs cursor-pointer"
                >
                  Close
                </button>
              </div>
            </motion.div>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  );
}
