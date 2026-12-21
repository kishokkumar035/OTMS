import { useCallback, useEffect, useRef, useState } from 'react';
import { QRCodeSVG } from 'qrcode.react';
import { Fingerprint, RefreshCw, CheckCircle2, XCircle, Clock, Smartphone, Loader2 } from 'lucide-react';

export default function QrLoginWidget({ portalType = 'EMPLOYEE', onAuthenticated }) {
  const [challenge, setChallenge] = useState(null);
  const [status, setStatus] = useState('LOADING'); // LOADING | PENDING | SCANNED | APPROVED | REJECTED | EXPIRED | ERROR
  const [secondsLeft, setSecondsLeft] = useState(0);
  const [errorMsg, setErrorMsg] = useState('');
  const completedRef = useRef(false);

  const createChallenge = useCallback(async () => {
    completedRef.current = false;
    setStatus('LOADING');
    setErrorMsg('');
    try {
      const res = await fetch('/api/qr-login/create', {
        method: 'POST',
        headers: { 'Content-Type': 'application/json' },
        body: JSON.stringify({ portalType }),
      });
      const data = await res.json();
      if (!res.ok) throw new Error(data?.message || 'Failed to generate login QR');
      setChallenge(data);
      setSecondsLeft(data.expiresInSeconds || 120);
      setStatus('PENDING');
    } catch (err) {
      setErrorMsg(err.message || 'Could not generate QR code.');
      setStatus('ERROR');
    }
  }, [portalType]);

  useEffect(() => {
    createChallenge();
  }, [createChallenge]);

  // Countdown timer
  useEffect(() => {
    if (!challenge || (status !== 'PENDING' && status !== 'SCANNED')) return;
    const t = setInterval(() => {
      const diff = Math.max(0, Math.floor((new Date(challenge.expiresAt).getTime() - Date.now()) / 1000));
      setSecondsLeft(diff);
      if (diff <= 0) setStatus('EXPIRED');
    }, 1000);
    return () => clearInterval(t);
  }, [challenge, status]);

  // Poll status every 2 seconds
  useEffect(() => {
    if (!challenge?.challengeId || !challenge?.pollSecret) return;
    if (status !== 'PENDING' && status !== 'SCANNED') return;

    const timer = setInterval(async () => {
      if (completedRef.current) return;
      try {
        const res = await fetch(
          `/api/qr-login/status/${encodeURIComponent(challenge.challengeId)}?pollSecret=${encodeURIComponent(challenge.pollSecret)}`
        );
        const data = await res.json();
        if (!res.ok) return;
        if (data.status === 'SCANNED') setStatus('SCANNED');
        else if (data.status === 'REJECTED') setStatus('REJECTED');
        else if (data.status === 'EXPIRED') setStatus('EXPIRED');
        else if (data.status === 'APPROVED' && data.session) {
          completedRef.current = true;
          setStatus('APPROVED');
          onAuthenticated(data.session);
        }
      } catch {
        // ignore transient polling error
      }
    }, 2000);

    return () => clearInterval(timer);
  }, [challenge, status, onAuthenticated]);

  return (
    <div className="space-y-4 text-center">
      <div className="inline-flex items-center gap-2 px-3 py-1 rounded-full bg-cyan-500/15 border border-cyan-400/30 text-cyan-300 text-xs font-medium">
        <Fingerprint className="w-3.5 h-3.5" />
        Scan with OTMS Mobile App ({portalType === 'ADMIN' ? 'Admin' : 'Employee'})
      </div>

      {status === 'LOADING' && (
        <div className="py-12 flex flex-col items-center gap-2 text-xs text-slate-400">
          <Loader2 className="w-6 h-6 animate-spin text-cyan-400" />
          Generating secure login QR code...
        </div>
      )}

      {(status === 'PENDING' || status === 'SCANNED') && challenge?.qrToken && (
        <>
          <div className="mx-auto w-fit p-4 rounded-2xl bg-white shadow-xl border-4 border-cyan-500/20">
            <QRCodeSVG value={challenge.qrToken} size={196} level="M" includeMargin={false} />
          </div>

          <div className="flex items-center justify-center gap-2 text-xs">
            {status === 'SCANNED' ? (
              <span className="inline-flex items-center gap-1.5 text-amber-300 font-semibold">
                <Smartphone className="w-4 h-4 animate-pulse" />
                Scanned! Verify your fingerprint on the mobile app to sign in.
              </span>
            ) : (
              <span className="inline-flex items-center gap-1.5 text-slate-300">
                <Clock className="w-3.5 h-3.5 text-cyan-400" />
                Expires in <strong className="font-mono text-cyan-300">{secondsLeft}s</strong>
              </span>
            )}
          </div>

          <p className="text-[11px] text-slate-400 leading-relaxed max-w-xs mx-auto">
            Open the OTMS Mobile App → Sign in as {portalType === 'ADMIN' ? 'Admin' : 'Employee'} → Tap <strong>QR Web Login</strong> → Scan &amp; verify fingerprint.
          </p>
        </>
      )}

      {status === 'APPROVED' && (
        <div className="py-10 flex flex-col items-center gap-2 text-emerald-300">
          <CheckCircle2 className="w-10 h-10" />
          <p className="text-sm font-semibold">Fingerprint Approved! Redirecting...</p>
        </div>
      )}

      {(status === 'REJECTED' || status === 'EXPIRED' || status === 'ERROR') && (
        <div className="py-8 space-y-3">
          <div className="inline-flex items-center gap-2 text-rose-300 text-xs font-semibold">
            <XCircle className="w-5 h-5" />
            {status === 'REJECTED'
              ? 'Login request was rejected from the mobile app.'
              : status === 'EXPIRED'
              ? 'This login QR code has expired.'
              : errorMsg}
          </div>
          <div>
            <button
              type="button"
              onClick={createChallenge}
              className="inline-flex items-center gap-1.5 px-4 py-2 rounded-xl bg-cyan-600 hover:bg-cyan-500 text-white text-xs font-semibold cursor-pointer"
            >
              <RefreshCw className="w-3.5 h-3.5" /> Generate New QR Code
            </button>
          </div>
        </div>
      )}

      {(status === 'PENDING' || status === 'SCANNED') && (
        <button
          type="button"
          onClick={createChallenge}
          className="inline-flex items-center gap-1.5 text-xs text-slate-400 hover:text-cyan-300 cursor-pointer"
        >
          <RefreshCw className="w-3.5 h-3.5" /> Refresh QR
        </button>
      )}
    </div>
  );
}
