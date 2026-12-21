import { StrictMode } from 'react';
import { createRoot } from 'react-dom/client';
import './index.css';
import App from './App.jsx';

// One-time migration: remove old plain-text keys from before obfuscation was added.
// New keys are _ox1–_ox6. If the old readable keys still exist, wipe them so the
// user is redirected to login cleanly instead of getting a decode error.
(function migrateLegacyStorage() {
  const legacyKeys = [
    'otms_token', 'otms_user', 'otms_refresh',
    'otms_emp_token', 'otms_emp_refresh', 'otms_emp_user',
  ];
  if (legacyKeys.some((k) => localStorage.getItem(k) !== null)) {
    legacyKeys.forEach((k) => localStorage.removeItem(k));
  }
})();

createRoot(document.getElementById('root')).render(
  <StrictMode>
    <App />
  </StrictMode>
);
