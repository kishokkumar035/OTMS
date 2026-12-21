/**
 * Returns today's date in YYYY-MM-DD format using local time (not UTC).
 * Fixes the UTC offset bug where new Date().toISOString() returns
 * yesterday's date in IST (UTC+5:30) after midnight UTC.
 */
export function getTodayLocal() {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-${String(d.getDate()).padStart(2, '0')}`;
}

/**
 * Returns the first day of the current month in YYYY-MM-01 format using local time.
 */
export function getFirstOfMonthLocal() {
  const d = new Date();
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, '0')}-01`;
}
