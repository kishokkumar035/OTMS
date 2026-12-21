import { Wallet, FileText, History, CalendarClock, Sparkles } from 'lucide-react';
import { useTheme } from '../../context/ThemeContext';

const PLACEHOLDERS = [
  { title: 'Monthly Salary', icon: Wallet, desc: 'Structured compensation breakdown and allowances.' },
  { title: 'Salary Slip', icon: FileText, desc: 'Downloadable monthly payslips in PDF format.' },
  { title: 'Payment History', icon: History, desc: 'Verified disbursement history and transaction references.' },
  { title: 'Next Payment Date', icon: CalendarClock, desc: 'Upcoming payroll cycle schedule and payout countdown.' },
];

export default function EmployeeSalaryComingSoonPage() {
  const { dark } = useTheme();

  const cardBase = dark
    ? 'bg-slate-900/75 border-slate-800 text-slate-100'
    : 'bg-white border-slate-200 text-slate-800 shadow-sm';

  return (
    <div className="space-y-6">
      <div className={`rounded-3xl border p-8 text-center ${
        dark
          ? 'bg-gradient-to-br from-slate-900 via-slate-900 to-amber-950/30 border-slate-800'
          : 'bg-gradient-to-br from-slate-900 to-indigo-950 border-slate-800 text-white'
      }`}>
        <div className="inline-flex items-center gap-2 px-3.5 py-1 rounded-full bg-amber-500/20 border border-amber-400/30 text-amber-300 text-xs font-bold tracking-wider uppercase mb-3">
          <Sparkles className="w-3.5 h-3.5" />
          COMING SOON
        </div>
        <h1 className="text-2xl md:text-3xl font-bold text-white">Salary &amp; Payments</h1>
        <p className="text-sm text-slate-300 mt-2 max-w-lg mx-auto">
          Your salary and payment information will be available here soon.
        </p>
      </div>

      <div className="grid grid-cols-1 sm:grid-cols-2 gap-4">
        {PLACEHOLDERS.map((item) => {
          const Icon = item.icon;
          return (
            <div key={item.title} className={`rounded-2xl border p-6 flex flex-col justify-between ${cardBase}`}>
              <div className="flex items-start justify-between gap-3">
                <div className="p-3 rounded-xl bg-amber-500/15 text-amber-400">
                  <Icon className="w-5 h-5" />
                </div>
                <span className="text-[10px] font-bold uppercase tracking-wider px-2.5 py-1 rounded-full bg-amber-500/15 border border-amber-500/30 text-amber-400">
                  Coming Soon
                </span>
              </div>
              <div className="mt-5">
                <h3 className="text-base font-semibold">{item.title}</h3>
                <p className="text-xs opacity-65 mt-1">{item.desc}</p>
              </div>
            </div>
          );
        })}
      </div>
    </div>
  );
}
