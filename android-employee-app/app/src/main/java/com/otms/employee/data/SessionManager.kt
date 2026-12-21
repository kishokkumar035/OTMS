package com.otms.employee.data

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import com.google.gson.Gson

class SessionManager(context: Context) {

    private val prefs: SharedPreferences = createSecurePrefs(context)
    private val gson = Gson()

    companion object {
        const val DEFAULT_BASE_URL = "http://10.0.2.2:8081"
        const val ROLE_EMPLOYEE = "EMPLOYEE"
        const val ROLE_ADMIN = "ADMIN"

        private const val KEY_BASE_URL = "base_url"
        private const val KEY_ACTIVE_ROLE = "active_role"
        private const val KEY_TENANT_ID = "tenant_id"

        // Employee Session
        private const val KEY_EMP_ACCESS = "access_token"
        private const val KEY_EMP_REFRESH = "refresh_token"
        private const val KEY_EMP_USER = "employee_user"
        private const val KEY_EMP_BIO_ENABLED = "emp_bio_enabled"
        private const val KEY_EMP_BIO_REFRESH = "emp_bio_refresh"
        private const val KEY_EMP_BIO_LABEL = "emp_bio_label"

        // Admin Session
        private const val KEY_ADMIN_ACCESS = "admin_access_token"
        private const val KEY_ADMIN_REFRESH = "admin_refresh_token"
        private const val KEY_ADMIN_USER = "admin_user"
        private const val KEY_ADMIN_BIO_ENABLED = "admin_bio_enabled"
        private const val KEY_ADMIN_BIO_REFRESH = "admin_bio_refresh"
        private const val KEY_ADMIN_BIO_LABEL = "admin_bio_label"

        // Last-used identity (persists across logouts so the user is not asked to re-enter ID)
        private const val KEY_LAST_EMP_ID     = "last_emp_id"
        private const val KEY_LAST_EMP_TENANT = "last_emp_tenant"
        private const val KEY_LAST_ADMIN_USER = "last_admin_username"

        private fun createSecurePrefs(context: Context): SharedPreferences {
            return runCatching {
                val masterKey = MasterKey.Builder(context)
                    .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                    .build()
                EncryptedSharedPreferences.create(
                    context,
                    "otms_secure_prefs",
                    masterKey,
                    EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                    EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
                )
            }.getOrElse {
                context.getSharedPreferences("otms_employee_prefs", Context.MODE_PRIVATE)
            }
        }
    }

    var baseUrl: String
        get() = (prefs.getString(KEY_BASE_URL, DEFAULT_BASE_URL) ?: DEFAULT_BASE_URL).trimEnd('/')
        set(value) {
            val cleaned = value.trim().trimEnd('/').ifBlank { DEFAULT_BASE_URL }
            prefs.edit().putString(KEY_BASE_URL, cleaned).apply()
        }

    var tenantId: String
        get() = prefs.getString(KEY_TENANT_ID, "") ?: ""
        set(value) {
            prefs.edit().putString(KEY_TENANT_ID, value.trim()).apply()
        }

    val activeRole: String?
        get() = prefs.getString(KEY_ACTIVE_ROLE, null)

    val accessToken: String?
        get() = if (activeRole == ROLE_ADMIN) prefs.getString(KEY_ADMIN_ACCESS, null)
        else prefs.getString(KEY_EMP_ACCESS, null)

    val refreshToken: String?
        get() = if (activeRole == ROLE_ADMIN) prefs.getString(KEY_ADMIN_REFRESH, null)
        else prefs.getString(KEY_EMP_REFRESH, null)

    fun saveEmployeeSession(access: String?, refresh: String?, user: EmployeeUserDto?) {
        val ed = prefs.edit()
        ed.putString(KEY_ACTIVE_ROLE, ROLE_EMPLOYEE)
        if (access != null) ed.putString(KEY_EMP_ACCESS, access)
        if (refresh != null) {
            ed.putString(KEY_EMP_REFRESH, refresh)
            if (isEmployeeBiometricEnabled()) {
                ed.putString(KEY_EMP_BIO_REFRESH, refresh)
            }
        }
        if (user != null) {
            ed.putString(KEY_EMP_USER, gson.toJson(user))
            if (!user.tenantId.isNullOrBlank()) ed.putString(KEY_TENANT_ID, user.tenantId)
            ed.putString(KEY_EMP_BIO_LABEL, "${user.fullName ?: user.employeeCode} (${user.employeeCode})")
            // Persist identity so next launch can show the account chip
            val empCode = user.externalEmployeeId ?: user.employeeCode ?: ""
            if (empCode.isNotBlank()) {
                ed.putString(KEY_LAST_EMP_ID, empCode)
                ed.putString(KEY_LAST_EMP_TENANT, user.tenantId ?: "")
            }
        }
        ed.apply()
    }

    fun saveAdminSession(access: String?, refresh: String?, user: AdminUserDto?) {
        val ed = prefs.edit()
        ed.putString(KEY_ACTIVE_ROLE, ROLE_ADMIN)
        if (access != null) ed.putString(KEY_ADMIN_ACCESS, access)
        if (refresh != null) {
            ed.putString(KEY_ADMIN_REFRESH, refresh)
            if (isAdminBiometricEnabled()) {
                ed.putString(KEY_ADMIN_BIO_REFRESH, refresh)
            }
        }
        if (user != null) {
            ed.putString(KEY_ADMIN_USER, gson.toJson(user))
            ed.putString(KEY_ADMIN_BIO_LABEL, "${user.fullName ?: user.username} (${user.username})")
            // Persist identity so next launch can show the account chip
            val uname = user.username ?: ""
            if (uname.isNotBlank()) ed.putString(KEY_LAST_ADMIN_USER, uname)
        }
        ed.apply()
    }

    fun getUser(): EmployeeUserDto? {
        val raw = prefs.getString(KEY_EMP_USER, null) ?: return null
        return runCatching { gson.fromJson(raw, EmployeeUserDto::class.java) }.getOrNull()
    }

    fun getAdminUser(): AdminUserDto? {
        val raw = prefs.getString(KEY_ADMIN_USER, null) ?: return null
        return runCatching { gson.fromJson(raw, AdminUserDto::class.java) }.getOrNull()
    }

    fun isLoggedIn(): Boolean = !accessToken.isNullOrBlank() && !activeRole.isNullOrBlank()

    fun isAdminLoggedIn(): Boolean = activeRole == ROLE_ADMIN && !prefs.getString(KEY_ADMIN_ACCESS, null).isNullOrBlank()

    // --- Biometric Credential Management (Stores encrypted refresh token only; never fingerprints) ---
    fun isEmployeeBiometricEnabled(): Boolean =
        prefs.getBoolean(KEY_EMP_BIO_ENABLED, false) && !prefs.getString(KEY_EMP_BIO_REFRESH, null).isNullOrBlank()

    fun isAdminBiometricEnabled(): Boolean =
        prefs.getBoolean(KEY_ADMIN_BIO_ENABLED, false) && !prefs.getString(KEY_ADMIN_BIO_REFRESH, null).isNullOrBlank()

    fun getEmployeeBiometricLabel(): String = prefs.getString(KEY_EMP_BIO_LABEL, "") ?: ""
    fun getAdminBiometricLabel(): String = prefs.getString(KEY_ADMIN_BIO_LABEL, "") ?: ""

    fun getEmployeeBiometricRefreshToken(): String? = prefs.getString(KEY_EMP_BIO_REFRESH, null)
    fun getAdminBiometricRefreshToken(): String? = prefs.getString(KEY_ADMIN_BIO_REFRESH, null)

    fun enableEmployeeBiometric() {
        val tok = prefs.getString(KEY_EMP_REFRESH, null) ?: return
        prefs.edit().putBoolean(KEY_EMP_BIO_ENABLED, true).putString(KEY_EMP_BIO_REFRESH, tok).apply()
    }

    fun disableEmployeeBiometric() {
        prefs.edit().putBoolean(KEY_EMP_BIO_ENABLED, false).remove(KEY_EMP_BIO_REFRESH).apply()
    }

    fun enableAdminBiometric() {
        val tok = prefs.getString(KEY_ADMIN_REFRESH, null) ?: return
        prefs.edit().putBoolean(KEY_ADMIN_BIO_ENABLED, true).putString(KEY_ADMIN_BIO_REFRESH, tok).apply()
    }

    fun disableAdminBiometric() {
        prefs.edit().putBoolean(KEY_ADMIN_BIO_ENABLED, false).remove(KEY_ADMIN_BIO_REFRESH).apply()
    }

    // ── Last-used identity ─────────────────────────────────────────────────────
    // Saved on every successful login; never cleared on logout so the next
    // launch can pre-fill the account chip without asking for credentials again.

    fun saveLastEmployeeIdentity(employeeId: String, tenantId: String) {
        prefs.edit()
            .putString(KEY_LAST_EMP_ID, employeeId.trim())
            .putString(KEY_LAST_EMP_TENANT, tenantId.trim())
            .apply()
    }

    fun saveLastAdminIdentity(username: String) {
        prefs.edit().putString(KEY_LAST_ADMIN_USER, username.trim()).apply()
    }

    /** Returns (employeeId, tenantId) or null if never logged in. */
    fun getLastEmployeeIdentity(): Pair<String, String>? {
        val id = prefs.getString(KEY_LAST_EMP_ID, null)?.takeIf { it.isNotBlank() } ?: return null
        val tenant = prefs.getString(KEY_LAST_EMP_TENANT, "") ?: ""
        return Pair(id, tenant)
    }

    fun getLastAdminIdentity(): String? =
        prefs.getString(KEY_LAST_ADMIN_USER, null)?.takeIf { it.isNotBlank() }

    fun hasLastEmployeeIdentity(): Boolean = getLastEmployeeIdentity() != null
    fun hasLastAdminIdentity(): Boolean    = getLastAdminIdentity() != null

    fun clearLastEmployeeIdentity() {
        prefs.edit().remove(KEY_LAST_EMP_ID).remove(KEY_LAST_EMP_TENANT).apply()
    }

    fun clearLastAdminIdentity() {
        prefs.edit().remove(KEY_LAST_ADMIN_USER).apply()
    }

    fun clearSession() {
        prefs.edit()
            .remove(KEY_ACTIVE_ROLE)
            .remove(KEY_EMP_ACCESS)
            .remove(KEY_EMP_REFRESH)
            .remove(KEY_ADMIN_ACCESS)
            .remove(KEY_ADMIN_REFRESH)
            .apply()
    }
}
