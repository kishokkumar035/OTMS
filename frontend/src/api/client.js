// ── Storage keys ─────────────────────────────────────────────────────────────
const TOKEN_KEY   = '_ox1';
const REFRESH_KEY = '_ox2';
const USER_KEY    = '_ox3';

const EMP_TOKEN_KEY   = '_ox4';
const EMP_REFRESH_KEY = '_ox5';
const EMP_USER_KEY    = '_ox6';

// ── Obfuscation ───────────────────────────────────────────────────────────────
// Derives a stable per-origin key from the hostname so the encoded value
// differs across deployments. Not a security guarantee — tokens are still
// in localStorage — but prevents plain-text exposure in the Application tab.
function _dk() {
  const base = location.hostname + ':otms:v1';
  let h = 0x811c9dc5;
  for (let i = 0; i < base.length; i++) {
    h ^= base.charCodeAt(i);
    h = (h * 0x01000193) >>> 0;
  }
  // Stretch to 64 chars
  let key = h.toString(16).padStart(8, '0');
  while (key.length < 64) key += key;
  return key.slice(0, 64);
}

const _KEY = _dk();

function _enc(value) {
  if (!value) return value;
  try {
    const str = typeof value === 'string' ? value : JSON.stringify(value);
    const encoded = Array.from(str)
      .map((c, i) => String.fromCharCode(c.charCodeAt(0) ^ _KEY.charCodeAt(i % _KEY.length)))
      .join('');
    return btoa(encoded);
  } catch {
    return value;
  }
}

function _dec(raw) {
  if (!raw) return null;
  try {
    const decoded = atob(raw);
    return Array.from(decoded)
      .map((c, i) => String.fromCharCode(c.charCodeAt(0) ^ _KEY.charCodeAt(i % _KEY.length)))
      .join('');
  } catch {
    return null;
  }
}

function _set(key, value) {
  localStorage.setItem(key, _enc(value));
}

function _get(key) {
  return _dec(localStorage.getItem(key));
}

function _del(key) {
  localStorage.removeItem(key);
}

// ── Admin auth ────────────────────────────────────────────────────────────────
export function getToken() {
  return _get(TOKEN_KEY);
}

export function getStoredUser() {
  try {
    const raw = _get(USER_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function setAuth(token, user, refreshToken) {
  _set(TOKEN_KEY, token);
  _set(USER_KEY, JSON.stringify(user));
  if (refreshToken) _set(REFRESH_KEY, refreshToken);
}

export function clearAuth() {
  _del(TOKEN_KEY);
  _del(USER_KEY);
  _del(REFRESH_KEY);
}

// ── Admin API fetch ───────────────────────────────────────────────────────────
export async function apiFetch(path, options = {}) {
  const token = getToken();
  const headers = {
    ...(options.body && !(options.body instanceof FormData) ? { 'Content-Type': 'application/json' } : {}),
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...(options.headers || {}),
  };

  const res = await fetch(path, { ...options, headers });

  if ((res.status === 401 || res.status === 403) && !path.includes('/auth/login') && !options.skipAuthRedirect) {
    clearAuth();
    window.location.href = '/login';
    throw new Error('Session expired. Please login again.');
  }

  if (!res.ok) {
    let message = `Request failed (${res.status})`;
    let code = '';
    try {
      const err = await res.json();
      if (err?.message) message = err.message;
      if (err?.code) code = err.code;
    } catch { /* ignore */ }
    const error = new Error(message);
    error.status = res.status;
    error.code = code;
    throw error;
  }

  const contentType = res.headers.get('content-type') || '';
  return contentType.includes('application/json') ? res.json() : res;
}

// ── Employee portal auth ──────────────────────────────────────────────────────
export function getEmpToken() {
  return _get(EMP_TOKEN_KEY);
}

export function getEmpRefreshToken() {
  return _get(EMP_REFRESH_KEY);
}

export function getStoredEmpUser() {
  try {
    const raw = _get(EMP_USER_KEY);
    return raw ? JSON.parse(raw) : null;
  } catch {
    return null;
  }
}

export function setEmpAuth(accessToken, refreshToken, employee) {
  _set(EMP_TOKEN_KEY, accessToken);
  if (refreshToken) _set(EMP_REFRESH_KEY, refreshToken);
  _set(EMP_USER_KEY, JSON.stringify(employee));
}

export function clearEmpAuth() {
  _del(EMP_TOKEN_KEY);
  _del(EMP_REFRESH_KEY);
  _del(EMP_USER_KEY);
}

// ── Employee API fetch ────────────────────────────────────────────────────────
async function tryRefreshEmployeeToken() {
  const refreshToken = getEmpRefreshToken();
  if (!refreshToken) return false;
  try {
    const res = await fetch('/api/employee/auth/refresh', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ refreshToken }),
    });
    if (!res.ok) return false;
    const data = await res.json();
    setEmpAuth(data.accessToken, data.refreshToken, data.employee);
    return true;
  } catch {
    return false;
  }
}

export async function empApiFetch(path, options = {}, retried = false) {
  const token = getEmpToken();
  const headers = {
    ...(options.body && !(options.body instanceof FormData) ? { 'Content-Type': 'application/json' } : {}),
    ...(token ? { Authorization: `Bearer ${token}` } : {}),
    ...(options.headers || {}),
  };

  const res = await fetch(path, { ...options, headers });

  if (res.status === 401 && !retried && !path.includes('/auth/')) {
    const refreshed = await tryRefreshEmployeeToken();
    if (refreshed) return empApiFetch(path, options, true);
    clearEmpAuth();
    window.location.href = '/employee/login';
    throw new Error('Employee session expired. Please log in again.');
  }

  if (!res.ok) {
    let message = `Request failed (${res.status})`;
    let code = '';
    try {
      const err = await res.json();
      if (err?.message) message = err.message;
      if (err?.code) code = err.code;
    } catch { /* ignore */ }
    const error = new Error(message);
    error.status = res.status;
    error.code = code;
    throw error;
  }

  const contentType = res.headers.get('content-type') || '';
  return contentType.includes('application/json') ? res.json() : res;
}
