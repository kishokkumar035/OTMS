/**
 * OtmsLogo — faithful SVG recreation of the OTMS brand logo.
 *
 * Props:
 *   size        – icon box size in px (default 56). Text scales proportionally.
 *   variant     – "icon"  : just the square icon box
 *                 "full"  : icon + "OTMS" wordmark + tagline  (default)
 *                 "badge" : icon + compact "OTMS" text side-by-side, no tagline
 *   className   – extra Tailwind/CSS classes on the root wrapper
 *   dark        – when false renders a light-friendly version (default true)
 */
export default function OtmsLogo({ size = 56, variant = 'full', className = '', dark = true }) {
  const r = size * 0.22; // corner radius for icon box

  // The SVG icon occupies a viewBox of 100×100 so it scales cleanly
  const icon = (
    <div
      className="relative flex-shrink-0"
      style={{
        width: size,
        height: size,
        borderRadius: r,
        background: 'linear-gradient(145deg, #0D1B3E 0%, #0F2744 55%, #0D3B2E 100%)',
        boxShadow: '0 6px 32px rgba(16,185,129,0.40), 0 2px 8px rgba(0,0,0,0.5)',
        overflow: 'hidden',
      }}
    >
      <svg
        viewBox="0 0 100 100"
        fill="none"
        xmlns="http://www.w3.org/2000/svg"
        style={{ width: '100%', height: '100%' }}
      >
        {/* ── Emerald arc sweep (the sweeping "C" shape from the logo) ───── */}
        <path
          d="M 18 72 C 8 60 6 44 14 30 C 22 16 38 8 54 8"
          stroke="url(#arcGrad)"
          strokeWidth="7"
          strokeLinecap="round"
          fill="none"
        />

        {/* ── Clock face ──────────────────────────────────────────────────── */}
        {/* Outer ring — translucent dark navy */}
        <circle cx="52" cy="34" r="22" fill="#0C1F45" fillOpacity="0.85" />
        {/* Clock border — white semi-transparent */}
        <circle cx="52" cy="34" r="21" stroke="white" strokeWidth="2.5" fill="none" strokeOpacity="0.9" />
        {/* Tick marks */}
        <line x1="52" y1="14.5" x2="52" y2="18" stroke="white" strokeWidth="2" strokeLinecap="round" strokeOpacity="0.9" />
        <line x1="52" y1="49" x2="52" y2="52.5" stroke="white" strokeWidth="1.5" strokeLinecap="round" strokeOpacity="0.6" />
        <line x1="31.5" y1="34" x2="34.5" y2="34" stroke="white" strokeWidth="1.5" strokeLinecap="round" strokeOpacity="0.6" />
        <line x1="69" y1="34" x2="72" y2="34" stroke="white" strokeWidth="1.5" strokeLinecap="round" strokeOpacity="0.6" />
        {/* Hour hand (pointing ~11 o'clock) */}
        <line x1="52" y1="34" x2="45" y2="21" stroke="white" strokeWidth="2.5" strokeLinecap="round" />
        {/* Minute hand (pointing ~3 o'clock) */}
        <line x1="52" y1="34" x2="63" y2="34" stroke="white" strokeWidth="2" strokeLinecap="round" />
        {/* Center dot */}
        <circle cx="52" cy="34" r="2" fill="white" />

        {/* ── Team / people silhouette ─────────────────────────────────── */}
        {/* Center person */}
        <circle cx="45" cy="62" r="5.5" fill="#6BAED4" />
        {/* Body */}
        <path d="M 36 78 Q 45 72 54 78" stroke="#6BAED4" strokeWidth="3.5" strokeLinecap="round" fill="none" />
        {/* Tie */}
        <path d="M 44 67 L 43.2 70 L 45 72 L 46.8 70 Z" fill="#1A3A5C" />
        {/* Left person (smaller, behind) */}
        <circle cx="33" cy="63" r="4" fill="#5A9CC0" fillOpacity="0.85" />
        <path d="M 25 77 Q 33 72 41 77" stroke="#5A9CC0" strokeWidth="2.5" strokeLinecap="round" fill="none" strokeOpacity="0.85" />
        {/* Right person (smaller, behind) */}
        <circle cx="57" cy="63" r="4" fill="#5A9CC0" fillOpacity="0.85" />
        <path d="M 49 77 Q 57 72 65 77" stroke="#5A9CC0" strokeWidth="2.5" strokeLinecap="round" fill="none" strokeOpacity="0.85" />

        {/* ── Calendar / check icon (top-right) ───────────────────────── */}
        {/* Calendar body */}
        <rect x="67" y="22" width="22" height="22" rx="3.5" fill="url(#calGrad)" />
        {/* Calendar header bar */}
        <rect x="67" y="22" width="22" height="7" rx="3.5" fill="#059669" />
        {/* Ring pins */}
        <rect x="72" y="19" width="3" height="6" rx="1.5" fill="#34D399" />
        <rect x="83" y="19" width="3" height="6" rx="1.5" fill="#34D399" />
        {/* Check mark */}
        <path d="M 72 35 L 76 39 L 84 31" stroke="#0D3B2E" strokeWidth="3" strokeLinecap="round" strokeLinejoin="round" />

        {/* ── Gradient defs ──────────────────────────────────────────────── */}
        <defs>
          <linearGradient id="arcGrad" x1="0" y1="0" x2="1" y2="0" gradientUnits="userSpaceOnUse"
            x1="10" y1="72" x2="58" y2="8">
            <stop offset="0%" stopColor="#10B981" />
            <stop offset="60%" stopColor="#34D399" />
            <stop offset="100%" stopColor="#06B6D4" />
          </linearGradient>
          <linearGradient id="calGrad" x1="67" y1="22" x2="89" y2="44" gradientUnits="userSpaceOnUse">
            <stop offset="0%" stopColor="#10B981" />
            <stop offset="100%" stopColor="#059669" />
          </linearGradient>
        </defs>
      </svg>
    </div>
  );

  // ── variant: icon only ────────────────────────────────────────────────────
  if (variant === 'icon') {
    return <div className={className}>{icon}</div>;
  }

  // ── variant: badge (icon + side text, no tagline) ─────────────────────────
  if (variant === 'badge') {
    return (
      <div className={`flex items-center gap-2.5 ${className}`}>
        {icon}
        <div className="flex flex-col leading-none">
          <span
            style={{
              fontSize: size * 0.46,
              fontWeight: 900,
              letterSpacing: '-0.03em',
              background: 'linear-gradient(90deg, #10B981 0%, #34D399 50%, #06B6D4 100%)',
              WebkitBackgroundClip: 'text',
              WebkitTextFillColor: 'transparent',
              backgroundClip: 'text',
            }}
          >
            OTMS
          </span>
          <span
            style={{
              fontSize: size * 0.17,
              color: dark ? '#94A3B8' : '#64748B',
              letterSpacing: '0.01em',
              marginTop: 2,
            }}
          >
            Office Time Management
          </span>
        </div>
      </div>
    );
  }

  // ── variant: full (icon stacked above wordmark + tagline + feature tags) ──
  return (
    <div className={`flex flex-col items-center gap-3 ${className}`}>
      {icon}

      {/* Wordmark */}
      <div className="flex flex-col items-center gap-0.5">
        <span
          style={{
            fontSize: size * 0.72,
            fontWeight: 900,
            letterSpacing: '-0.04em',
            lineHeight: 1,
            background: 'linear-gradient(90deg, #FFFFFF 0%, #E2F8F0 40%, #A7F3D0 100%)',
            WebkitBackgroundClip: 'text',
            WebkitTextFillColor: 'transparent',
            backgroundClip: 'text',
            textShadow: '0 2px 20px rgba(16,185,129,0.3)',
          }}
        >
          OTMS
        </span>
        <span
          style={{
            fontSize: size * 0.21,
            color: dark ? '#CBD5E1' : '#475569',
            letterSpacing: '0.08em',
            fontWeight: 500,
          }}
        >
          Office Time Management System
        </span>
      </div>

      {/* Feature badge row */}
      <div
        className="flex items-center gap-0 divide-x"
        style={{ divideColor: '#10B981', borderTop: '1px solid #10B981', borderBottom: '1px solid #10B981', padding: '4px 0' }}
      >
        {[
          { icon: '⬡', label: 'Attendance' },
          { icon: '◎', label: 'GPS Check-In' },
          { icon: '▦', label: 'QR Verify' },
        ].map((f, i) => (
          <span
            key={f.label}
            style={{
              fontSize: size * 0.165,
              color: '#34D399',
              fontWeight: 500,
              padding: `0 ${size * 0.14}px`,
              borderLeft: i > 0 ? '1px solid #10B98155' : 'none',
              display: 'flex',
              alignItems: 'center',
              gap: 4,
            }}
          >
            <span style={{ opacity: 0.9 }}>{f.icon}</span> {f.label}
          </span>
        ))}
      </div>
    </div>
  );
}
