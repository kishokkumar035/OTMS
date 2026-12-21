import { useCallback, useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { motion } from 'framer-motion';
import {
  Users, UserCheck, UserMinus, UserX, Activity,
  CalendarCheck, Sparkles, ScanLine, ArrowUpRight, RefreshCw
} from 'lucide-react';
import {
  ResponsiveContainer, AreaChart, Area, XAxis, YAxis, CartesianGrid, Tooltip, Legend
} from 'recharts';
import { apiFetch } from '../api/client';
import { useTheme } from '../context/ThemeContext';
import Scene3DBackground from '../components/Scene3DBackground';
import TiltCard3D from '../components/TiltCard3D';
import AnimatedCounter from '../components/AnimatedCounter';

export default function DashboardPage() {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState('');
  const [lastRefresh, setLastRefresh] = useState(Date.now());
  const [refreshing, setRefreshing] = useState(false);
  const { dark } = useTheme();

  const loadData = useCallback(async () => {
    try {
      const result = await apiFetch('/api/dashboard?days=7');
      setData(result);
      setLastRefresh(Date.now());
      setError('');
    } catch (err) {
      setError(err.message);
    } finally {
      setLoading(false);
    }
  }, []);

  useEffect(() => {
    loadData();
  }, [loadData]);

  // Auto-refresh every 60 seconds
  useEffect(() => {
    const interval = setInterval(() => loadData(), 60000);
    return () => clearInterval(interval);
  }, [loadData]);

  const handleManualRefresh = async () => {
    setRefreshing(true);
    await loadData();
    setRefreshing(false);
  };

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  if (loading) {
    return (
      <div className="grid grid-cols-1 md:grid-cols-4 gap-4 animate-pulse">
        {[1, 2, 3, 4].map((i) => (
          <div key={i} className={`h-32 rounded-2xl border ${cardBase}`} />
        ))}
      </div>
    );
  }

  if (error) {
    return (
      <div className="p-5 rounded-2xl border border-rose-500/40 bg-rose-500/10 text-rose-300 text-sm">
        Failed to load dashboard: {error}
      </div>
    );
  }

  const sc = data?.statusCounts || { active: 0, deactivated: 0, terminated: 0 };
  const ta = data?.todayAttendance || { present: 0, absent: 0, permission: 0, halfday: 0, late: 0, notMarked: 0 };
  const activeTotal = Math.max(sc.active, 1);
  const checkedInPct = Math.round(((ta.present + ta.late + ta.halfday) / activeTotal) * 100);

  const kpis = [
    {
      title: 'Total Employees',
      value: data?.totalEmployees ?? 0,
      sub: 'All registered staff',
      icon: Users,
      accent: 'from-cyan-500/20 to-blue-500/10 border-cyan-500/30',
      iconColor: 'text-cyan-400',
    },
    {
      title: 'Active',
      value: sc.active,
      sub: 'Can mark attendance',
      icon: UserCheck,
      accent: 'from-emerald-500/20 to-teal-500/10 border-emerald-500/30',
      iconColor: 'text-emerald-400',
    },
    {
      title: 'Deactivated',
      value: sc.deactivated,
      sub: 'Visible in Employee List',
      icon: UserMinus,
      accent: 'from-amber-500/20 to-orange-500/10 border-amber-500/30',
      iconColor: 'text-amber-400',
    },
    {
      title: 'Terminated',
      value: sc.terminated,
      sub: 'Listed in archive section',
      icon: UserX,
      accent: 'from-rose-500/20 to-pink-500/10 border-rose-500/30',
      iconColor: 'text-rose-400',
    },
  ];

  return (
    <div className="space-y-6">
      {/* 3D Interactive Command Hero */}
      <motion.div
        initial={{ opacity: 0, y: 14 }}
        animate={{ opacity: 1, y: 0 }}
        className={`relative overflow-hidden rounded-3xl border p-6 md:p-7 ${
          dark
            ? 'bg-gradient-to-r from-slate-900 via-slate-900/95 to-indigo-950/90 border-slate-800'
            : 'bg-gradient-to-r from-slate-900 via-blue-950 to-indigo-950 border-slate-800 text-white'
        }`}
      >
        <div className="relative z-10 flex flex-col md:flex-row md:items-center justify-between gap-6">
          <div className="max-w-xl">
            <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-cyan-500/15 border border-cyan-400/30 text-cyan-300 text-xs font-medium mb-3">
              <Sparkles className="w-3.5 h-3.5" />
              Live Workforce Telemetry • {data?.today}
            </div>
            <h1 className="text-2xl md:text-3xl font-bold tracking-tight text-white">
              OTMS — Command Center
            </h1>
            <p className="text-sm text-slate-300 mt-1.5">
              Today&apos;s presence rate is <strong className="text-cyan-300">{checkedInPct}%</strong> across{' '}
              <strong>{sc.active}</strong> active employees. Track attendance, manage teams, or launch the Smart Check-In Kiosk.
            </p>
            <div className="flex flex-wrap gap-3 mt-5">
              <Link
                to="/attendance"
                className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-cyan-500 hover:bg-cyan-400 text-slate-950 font-semibold text-xs transition shadow-lg shadow-cyan-500/25"
              >
                <CalendarCheck className="w-4 h-4" />
                Mark Attendance
              </Link>
              <Link
                to="/kiosk"
                className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-white/10 hover:bg-white/20 text-white border border-white/15 font-medium text-xs transition"
              >
                <ScanLine className="w-4 h-4 text-cyan-300" />
                Open Smart Kiosk
                <ArrowUpRight className="w-3.5 h-3.5" />
              </Link>
              <button
                onClick={handleManualRefresh}
                disabled={refreshing}
                className="inline-flex items-center gap-2 px-4 py-2 rounded-xl bg-white/10 hover:bg-white/20 text-white border border-white/15 font-medium text-xs transition disabled:opacity-60"
              >
                <RefreshCw className={`w-4 h-4 ${refreshing ? 'animate-spin' : ''}`} />
                Refresh
              </button>
            </div>
            <div className="text-[11px] text-slate-400 mt-2">
              Last updated: {new Date(lastRefresh).toLocaleTimeString()} · Auto-refreshes every 60s
            </div>
          </div>

          {/* 3D WebGL Widget */}
          <div className="relative w-full md:w-72 h-44 rounded-2xl border border-white/10 bg-black/25 overflow-hidden shrink-0">
            <Scene3DBackground variant="hero" dark={true} className="w-full h-full" />
            <div className="absolute bottom-2.5 left-3 right-3 flex items-center justify-between text-[11px] text-cyan-200/80">
              <span>3D Core Active</span>
              <span className="font-mono">{checkedInPct}% Present</span>
            </div>
          </div>
        </div>
      </motion.div>

      {/* 3D Tilt KPI Grid */}
      <div className="grid grid-cols-1 sm:grid-cols-2 lg:grid-cols-4 gap-4">
        {kpis.map((k, idx) => {
          const Icon = k.icon;
          return (
            <TiltCard3D
              key={k.title}
              delay={idx * 0.06}
              className={`rounded-2xl border p-5 bg-gradient-to-br ${k.accent} ${
                dark ? 'bg-slate-900/70' : 'bg-white shadow-sm'
              }`}
            >
              <div className="flex items-start justify-between">
                <div>
                  <p className={`text-xs font-medium ${dark ? 'text-slate-400' : 'text-slate-600'}`}>{k.title}</p>
                  <p className={`text-3xl font-bold mt-2 ${dark ? 'text-white' : 'text-slate-900'}`}>
                    <AnimatedCounter value={k.value} />
                  </p>
                  <p className={`text-[11px] mt-1 ${dark ? 'text-slate-400' : 'text-slate-500'}`}>{k.sub}</p>
                </div>
                <div className={`p-2.5 rounded-xl ${dark ? 'bg-slate-950/60' : 'bg-slate-100'}`}>
                  <Icon className={`w-5 h-5 ${k.iconColor}`} />
                </div>
              </div>
            </TiltCard3D>
          );
        })}
      </div>

      {/* Today Breakdown + Quick Info + Department Mix */}
      <div className="grid grid-cols-1 lg:grid-cols-3 gap-4">
        <motion.div
          initial={{ opacity: 0, y: 12 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ delay: 0.18 }}
          className={`rounded-2xl border p-5 ${cardBase}`}
        >
          <div className="flex items-center justify-between mb-3">
            <h3 className="text-sm font-semibold flex items-center gap-2">
              <Activity className="w-4 h-4 text-cyan-400" />
              Today&apos;s Attendance
            </h3>
            <span className="text-[11px] opacity-60 font-mono">{data?.today}</span>
          </div>
          <div className="grid grid-cols-2 gap-2.5 text-xs">
            <StatPill label="Present" value={ta.present} color="emerald" dark={dark} />
            <StatPill label="Absent" value={ta.absent} color="rose" dark={dark} />
            <StatPill label="Permission" value={ta.permission} color="amber" dark={dark} />
            <StatPill label="Half Day" value={ta.halfday} color="indigo" dark={dark} />
            <StatPill label="Late" value={ta.late} color="purple" dark={dark} />
            <StatPill label="Not Marked" value={ta.notMarked} color="slate" dark={dark} />
          </div>
        </motion.div>

        <motion.div
          initial={{ opacity: 0, y: 12 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ delay: 0.24 }}
          className={`lg:col-span-2 rounded-2xl border p-5 ${cardBase}`}
        >
          <h3 className="text-sm font-semibold mb-3">Latest Attendance — Last 7 Days</h3>
          <div className="h-56 w-full">
            <ResponsiveContainer width="100%" height="100%">
              <AreaChart data={data?.last7Days || []}>
                <defs>
                  <linearGradient id="presentGrad" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#10b981" stopOpacity={0.45} />
                    <stop offset="95%" stopColor="#10b981" stopOpacity={0} />
                  </linearGradient>
                  <linearGradient id="absentGrad" x1="0" y1="0" x2="0" y2="1">
                    <stop offset="5%" stopColor="#f43f5e" stopOpacity={0.4} />
                    <stop offset="95%" stopColor="#f43f5e" stopOpacity={0} />
                  </linearGradient>
                </defs>
                <CartesianGrid strokeDasharray="3 3" stroke={dark ? '#1e293b' : '#e2e8f0'} />
                <XAxis dataKey="label" tick={{ fontSize: 11, fill: dark ? '#94a3b8' : '#475569' }} />
                <YAxis allowDecimals={false} tick={{ fontSize: 11, fill: dark ? '#94a3b8' : '#475569' }} />
                <Tooltip
                  contentStyle={{
                    backgroundColor: dark ? '#0f172a' : '#ffffff',
                    borderColor: dark ? '#334155' : '#e2e8f0',
                    borderRadius: '12px',
                    fontSize: '12px',
                  }}
                />
                <Legend wrapperStyle={{ fontSize: '12px' }} />
                <Area type="monotone" dataKey="present" name="Present" stroke="#10b981" strokeWidth={2.5} fill="url(#presentGrad)" />
                <Area type="monotone" dataKey="absent" name="Absent" stroke="#f43f5e" strokeWidth={2.5} fill="url(#absentGrad)" />
                <Area type="monotone" dataKey="late" name="Late" stroke="#a855f7" strokeWidth={2} fillOpacity={0} />
              </AreaChart>
            </ResponsiveContainer>
          </div>
        </motion.div>
      </div>

      {/* Terminated & Deactivated Tables */}
      <div className="grid grid-cols-1 lg:grid-cols-2 gap-4">
        <EmployeeStatusTable
          title="Terminated Employees"
          subtitle="These employees will not appear in the Attendance tab."
          rows={data?.terminatedEmployees || []}
          emptyText="No terminated employees."
          cardBase={cardBase}
          dark={dark}
        />
        <EmployeeStatusTable
          title="Deactivated Employees"
          subtitle="Deactivated employees are hidden from Attendance but retained in the system."
          rows={data?.deactivatedEmployees || []}
          emptyText="No deactivated employees."
          cardBase={cardBase}
          dark={dark}
        />
      </div>
    </div>
  );
}

function StatPill({ label, value, color, dark }) {
  const styles = {
    emerald: dark ? 'bg-emerald-500/10 border-emerald-500/25 text-emerald-300' : 'bg-emerald-50 border-emerald-200 text-emerald-700',
    rose: dark ? 'bg-rose-500/10 border-rose-500/25 text-rose-300' : 'bg-rose-50 border-rose-200 text-rose-700',
    amber: dark ? 'bg-amber-500/10 border-amber-500/25 text-amber-300' : 'bg-amber-50 border-amber-200 text-amber-700',
    indigo: dark ? 'bg-indigo-500/10 border-indigo-500/25 text-indigo-300' : 'bg-indigo-50 border-indigo-200 text-indigo-700',
    purple: dark ? 'bg-purple-500/10 border-purple-500/25 text-purple-300' : 'bg-purple-50 border-purple-200 text-purple-700',
    slate: dark ? 'bg-slate-800/70 border-slate-700 text-slate-300' : 'bg-slate-100 border-slate-200 text-slate-700',
  };
  return (
    <div className={`px-3 py-2 rounded-xl border flex items-center justify-between ${styles[color]}`}>
      <span>{label}</span>
      <span className="font-bold text-sm">{value}</span>
    </div>
  );
}

function EmployeeStatusTable({ title, subtitle, rows, emptyText, cardBase, dark }) {
  return (
    <div className={`rounded-2xl border p-5 ${cardBase}`}>
      <h3 className="text-base font-semibold">{title}</h3>
      <p className="text-xs opacity-65 mb-3">{subtitle}</p>
      <div className="overflow-x-auto">
        <table className="w-full text-xs">
          <thead>
            <tr className={dark ? 'bg-slate-800/70 text-slate-300' : 'bg-amber-50 text-slate-700'}>
              <th className="text-left px-3 py-2 rounded-l-lg">Code</th>
              <th className="text-left px-3 py-2">Name</th>
              <th className="text-left px-3 py-2">Department</th>
              <th className="text-left px-3 py-2 rounded-r-lg">Join Date</th>
            </tr>
          </thead>
          <tbody>
            {rows.length > 0 ? (
              rows.map((r) => (
                <tr key={r.id} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                  <td className="px-3 py-2.5 font-mono opacity-80">{r.empCode}</td>
                  <td className="px-3 py-2.5 font-medium">{r.name}</td>
                  <td className="px-3 py-2.5 opacity-80">{r.department}</td>
                  <td className="px-3 py-2.5 opacity-80">{r.joinDate}</td>
                </tr>
              ))
            ) : (
              <tr>
                <td colSpan={4} className="px-3 py-6 text-center opacity-55">
                  {emptyText}
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}
