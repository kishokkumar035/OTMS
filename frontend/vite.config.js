import { defineConfig } from 'vite';
import react from '@vitejs/plugin-react';
import tailwindcss from '@tailwindcss/vite';

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    port: 5173,
    proxy: {
      // Admin employee-management APIs → port 8081 (must come before /api/employee/)
      '/api/admin/emp-mgmt': {
        target: 'http://localhost:8081',
        changeOrigin: true,
      },
      '/api/qr-login': {
        target: 'http://localhost:8081',
        changeOrigin: true,
      },
      '/api/mobile': {
        target: 'http://localhost:8081',
        changeOrigin: true,
      },
      // Employee portal APIs → port 8081 (exact prefix, NOT matching /api/employees)
      '/api/employee/': {
        target: 'http://localhost:8081',
        changeOrigin: true,
      },
      // /api/employees, /api/attendance, /api/dashboard, /api/reports, etc. → port 8080
      '/api/employees': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/api/attendance': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/api/dashboard': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/api/reports': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/api/settings': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/api/cleanup': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/api/kiosk': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/api/platform': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/api/tenants': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/api/auth': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
      '/api/health': {
        target: 'http://localhost:8080',
        changeOrigin: true,
      },
    },
  },
});
