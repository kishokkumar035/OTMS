# OTMS Attendance 2.0 (Java + Spring Boot + MongoDB + React + Tailwind + 3D/2D)

Modernized full-stack conversion of the PHP `otms_attendance` project.

## Tech Stack
- **Backend:** Java 17+, Spring Boot 3.4, Spring Data MongoDB, Spring Security (JWT + BCrypt)
- **Database:** MongoDB (`otms_attendance`)
- **Frontend:** React 18, Vite, Tailwind CSS v4, Three.js (WebGL 3D Core & Particle Field), Framer Motion (2D physics & transitions), Recharts, Lucide Icons

## Converted Features + Innovations
1. **JWT Authentication & Auto-Seeded Admin Accounts**
   - `kishok` / `Admin@123` (from `create_secure_admin.php`)
   - `kishokkumar` / `batman@1624` (from `login.php` hint)
2. **3D/2D Interactive Dashboard**
   - Live Three.js WebGL 3D Core + orbital rings + mouse-reactive particle field
   - 3D perspective tilt KPI cards with animated numeric counters
   - Interactive 7-day Present/Absent/Late area chart + Terminated & Deactivated employee tables
3. **Attendance Table**
   - Date selector with Past-Date lock, live summary counters, Mark All Present, interactive status pills (`present`, `absent`, `permission`, `halfday`, `late`), and per-employee remarks
4. **Smart Check-In Kiosk (New Innovation)**
   - Live digital clock + automatic Present vs Late detection using `workStartTime` from Settings
5. **Employee Management**
   - Add/Edit slide-down form, search by name/email/EMP-ID, department & status filters, quick status switcher, and animated details modal
6. **Reports & CSV Export**
   - Filter by date range, employee, and department + authenticated CSV download
7. **Total Attendance**
   - Monthly per-employee summary with attendance % progress bars + detailed daily history
8. **Settings, Manual Cleanup & Admin Audit History + About**
   - Company & shift configuration, manual cleanup of older records, admin-only cleanup history, `Ctrl+K` Command Palette, and Dark/Daylight theme toggle

## Running Locally
1. Ensure **MongoDB** is running on `mongodb://localhost:27017` (or set `MONGODB_URI`).
2. **Start Backend:**
   ```bash
   cd backend
   mvn spring-boot:run
   ```
3. **Start Frontend:**
   ```bash
   cd frontend
   npm install
   npm run dev
   ```
4. Open `http://localhost:5173`.
