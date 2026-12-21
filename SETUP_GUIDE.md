# OTMS (Office Time Management System) — Commercial SaaS & Mobile Setup Guide

Welcome! This guide walks you step-by-step through configuring and running the complete **OTMS (Office Time Management System)** commercial multi-tenant platform:
1. **Admin Web Dashboard** (`http://localhost:5173`) — includes Core Attendance, **Kiosk (`kioskPin`)**, **Employee Management**, **My Attendance**, and **Platform Owner Console**.
2. **Employee Web Portal** (`http://localhost:5173/employee/login`) — standalone self-service portal for employees.
3. **Employee Android App** (`android-employee-app/`) — native Kotlin + Jetpack Compose mobile app for GPS Check-In/Out, History, Leaves, Notifications, Profile, and Salary.
4. **Core Backend (`backend`, Port `8080`)** — Java Spring Boot + MongoDB (`otms_attendance`).
5. **Employee Portal Backend (`employee-backend`, Port `8081`)** — Java Spring Boot + PostgreSQL (`otms_employee_db`) + read-only tenant-scoped sync to MongoDB.

---

## 1. Prerequisites
- **Java 17+** (`java -version`)
- **Apache Maven 3.9+** (`mvn -version`)
- **Node.js 18+** & **npm** (`node -v`)
- **MongoDB** running on `127.0.0.1:27017`
- **PostgreSQL** running on `localhost:5432`
- **Android Studio** (or Android SDK 34 + Gradle 8.14) to run/build `android-employee-app`

---

## 2. Database Setup (PostgreSQL + MongoDB)

### Step A: Create `otms_employee_db` in PostgreSQL
Open **pgAdmin** or **SQL Shell (`psql`)** (or run `createdb.exe`) using the **postgres superuser password** you chose when installing PostgreSQL:
```powershell
& "C:\Program Files\PostgreSQL\18\bin\createdb.exe" -h localhost -p 5432 -U postgres otms_employee_db
```
> Flyway (`V1__init_employee_portal.sql` & `V2__multi_tenant_and_security.sql`) automatically creates/migrates all tables and adds `tenant_id` isolation when `employee-backend` starts.

### Step B: Configure Local PostgreSQL Password & JWT Secret
Run the setup helper or edit `employee-backend/application-local.yml`:
```powershell
.\setup-employee-backend.ps1 -PgPassword "YOUR_POSTGRES_PASSWORD"
```
> **Important:** Make sure `app.jwt.secret` in `backend/src/main/resources/application.yml` and `employee-backend/application-local.yml` match (already pre-matched in this project). Never commit production passwords or JWT secrets to Git; use `OTMS_EMP_DB_PASSWORD` and `JWT_SECRET` environment variables in production!

---

## 3. Start the Web & Backend Services (3 Terminals)

### Terminal 1 — Core Admin Backend (Port `8080`)
```powershell
cd otms-attendance\backend
mvn spring-boot:run
```

### Terminal 2 — Employee Portal Backend (Port `8081`)
```powershell
cd otms-attendance\employee-backend
$env:OTMS_EMP_DB_PASSWORD="YOUR_POSTGRES_PASSWORD"
mvn spring-boot:run
```

### Terminal 3 — Web Frontend (Port `5173`)
```powershell
cd otms-attendance\frontend
npm install
npm run dev
```

---

## 4. Roles, Multi-Tenant SaaS & Security Overview

### Platform Owner vs Client Admin
- **Platform Owner (`super_admin`)**: Seeded account `kishok` / `Admin@123`. Has access to **Platform Tenants & Health** (`/platform/tenants`), **Settings -> Platform Infrastructure Health**, and can suspend/activate commercial client organizations.
- **Client Company Admin (`admin`)**: New companies self-register at **`http://localhost:5173/register`** (**Register Your Company**). Registration automatically provisions an isolated `tenantId` (`TNT-XXXXXX`), `CompanySettings`, and Company Admin login without requiring any hardcoded registration secret. Client Admins and Employees **never** see internal MongoDB/PostgreSQL connection status or infrastructure details.
- **Legacy Workspace**: Existing OTMS records are preserved under default workspace **`TNT-DEFAULT`**.

### Kiosk Security PIN (`kioskPin`)
- Go to **Settings -> Company & Shift Settings -> Kiosk Security PIN** to set or clear a 4–12 character PIN.
- PINs are stored as **BCrypt hashes** on the backend and never returned in API responses.
- When configured, `/kiosk` prompts for the **Workspace Tenant ID** and **Kiosk Security PIN** before displaying employees or allowing 1-click check-ins.

### Strong Password Policy & Protection
- All admin, employee, and reset passwords require **8+ characters with uppercase, lowercase, digit, and special character**.
- Brute-force protection locks accounts for **15 minutes after 5 failed attempts** + API rate limiting on `/api/auth/**`, `/api/kiosk/**`, and `/api/employee/auth/**`.

---

## 5. Run the Employee Android App (`android-employee-app`)

1. Open `d:\Project\otms-attendance\android-employee-app` in **Android Studio** (or build via Gradle).
2. Ensure `employee-backend` is running on port **`8081`**.
3. On the Android **Sign In** screen, tap **Server URL** if needed:
   - **Android Emulator**: `http://10.0.2.2:8081` *(default)*
   - **Physical Android Phone (same Wi-Fi)**: `http://<YOUR-PC-IP>:8081`
4. Enter optional **Company / Tenant ID** (e.g., `TNT-DEFAULT` or your `TNT-XXXXXX` workspace ID), **Employee ID** (e.g., `EMP-00001`), and **Password**.
5. Grant **Precise Location (`ACCESS_FINE_LOCATION`)** permission and test **GPS Check-In / Check-Out**, **Attendance History**, **Apply/Cancel Leave**, **Notifications**, **Profile / Change Password**, and **Salary Coming Soon**.
