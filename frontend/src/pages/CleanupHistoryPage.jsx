import { useEffect, useState } from 'react';
import { ShieldAlert } from 'lucide-react';
import { apiFetch } from '../api/client';
import { useTheme } from '../context/ThemeContext';

export default function CleanupHistoryPage() {
  const [logs, setLogs] = useState([]);
  const [error, setError] = useState('');
  const [loading, setLoading] = useState(true);
  const { dark } = useTheme();

  useEffect(() => {
    apiFetch('/api/cleanup/history?limit=50')
      .then(setLogs)
      .catch((err) => setError(err.message))
      .finally(() => setLoading(false));
  }, []);

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100 backdrop-blur-xl'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  return (
    <div className="space-y-6">
      <div>
        <h1 className="text-2xl font-bold">Attendance Cleanup History</h1>
        <p className="text-xs opacity-65 mt-0.5">Audit trail of manual attendance data cleanup operations (Admin only).</p>
      </div>

      {error ? (
        <div className="p-5 rounded-2xl border border-rose-500/30 bg-rose-500/10 text-rose-300 flex items-center gap-3 text-sm">
          <ShieldAlert className="w-5 h-5 shrink-0" />
          <span>{error}</span>
        </div>
      ) : (
        <div className={`rounded-2xl border p-6 ${cardBase}`}>
          <div className="overflow-x-auto">
            <table className="w-full text-sm">
              <thead>
                <tr className={`text-xs ${dark ? 'bg-slate-800/70 text-slate-300' : 'bg-slate-100 text-slate-700'}`}>
                  <th className="text-left px-3 py-2.5 rounded-l-xl">Date / Time</th>
                  <th className="text-left px-3 py-2.5">Admin</th>
                  <th className="text-left px-3 py-2.5">Mode</th>
                  <th className="text-left px-3 py-2.5">Deleted To</th>
                  <th className="text-right px-3 py-2.5 rounded-r-xl">Deleted Rows</th>
                </tr>
              </thead>
              <tbody>
                {loading ? (
                  <tr><td colSpan={5} className="py-8 text-center text-xs opacity-60">Loading cleanup history...</td></tr>
                ) : logs.length === 0 ? (
                  <tr><td colSpan={5} className="py-8 text-center text-xs opacity-60">No cleanup history entries found.</td></tr>
                ) : (
                  logs.map((l) => (
                    <tr key={l.id} className={`border-b last:border-0 ${dark ? 'border-slate-800' : 'border-slate-100'}`}>
                      <td className="px-3 py-2.5 font-mono text-xs">{new Date(l.createdAt).toLocaleString()}</td>
                      <td className="px-3 py-2.5">{l.adminFullName || l.adminUsername}</td>
                      <td className="px-3 py-2.5">
                        <span className="px-2.5 py-0.5 rounded-full text-xs bg-cyan-500/15 text-cyan-400 border border-cyan-500/30">
                          {l.deleteMode}
                        </span>
                      </td>
                      <td className="px-3 py-2.5 font-mono text-xs">{l.deletedToDate}</td>
                      <td className="px-3 py-2.5 text-right font-semibold">{l.deletedRows}</td>
                    </tr>
                  ))
                )}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </div>
  );
}
