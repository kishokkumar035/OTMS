package com.otms.employee.data

import com.google.gson.Gson
import com.google.gson.reflect.TypeToken
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

class ApiException(val statusCode: Int, val code: String?, override val message: String) : Exception(message)

class OtmsApiClient(private val session: SessionManager) {
    private val gson = Gson()
    private val jsonMedia = "application/json; charset=utf-8".toMediaType()
    private val client = OkHttpClient.Builder()
        .connectTimeout(12, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .writeTimeout(20, TimeUnit.SECONDS)
        .build()

    // --- Employee Auth ---
    suspend fun login(tenantId: String?, employeeId: String, password: String): LoginResponse {
        val payload = mapOf(
            "tenantId" to tenantId?.trim()?.ifBlank { null },
            "employeeId" to employeeId.trim(),
            "password" to password
        )
        val res = postJson<LoginResponse>("/api/employee/auth/login", payload, authRequired = false)
        session.saveEmployeeSession(res.accessToken, res.refreshToken, res.employee)
        return res
    }

    suspend fun loginEmployeeWithBiometricToken(): LoginResponse {
        val refresh = session.getEmployeeBiometricRefreshToken()
            ?: throw ApiException(401, "BIOMETRIC_NOT_SETUP", "Fingerprint login is not configured on this device.")
        return runCatching {
            val res = postJson<LoginResponse>("/api/employee/auth/refresh", mapOf("refreshToken" to refresh), authRequired = false)
            session.saveEmployeeSession(res.accessToken, res.refreshToken, res.employee)
            res
        }.getOrElse { ex ->
            if (ex is ApiException && (ex.statusCode == 401 || ex.statusCode == 403)) {
                session.disableEmployeeBiometric()
            }
            throw ex
        }
    }

    // --- Admin Auth ---
    suspend fun adminLogin(username: String, password: String): AdminLoginResponse {
        val res = postJson<AdminLoginResponse>(
            "/api/mobile/admin/auth/login",
            mapOf("username" to username.trim(), "password" to password),
            authRequired = false
        )
        session.saveAdminSession(res.token, res.refreshToken, res.user)
        return res
    }

    suspend fun loginAdminWithBiometricToken(): AdminLoginResponse {
        val refresh = session.getAdminBiometricRefreshToken()
            ?: throw ApiException(401, "BIOMETRIC_NOT_SETUP", "Admin fingerprint login is not configured on this device.")
        return runCatching {
            val res = postJson<AdminLoginResponse>(
                "/api/mobile/admin/auth/refresh",
                mapOf("refreshToken" to refresh),
                authRequired = false
            )
            session.saveAdminSession(res.token, res.refreshToken, res.user)
            res
        }.getOrElse { ex ->
            if (ex is ApiException && (ex.statusCode == 401 || ex.statusCode == 403)) {
                session.disableAdminBiometric()
            }
            throw ex
        }
    }

    // --- Employee Forgot / Change Password with 6-Digit Email OTP ---
    suspend fun forgotPasswordRequestOtp(tenantId: String?, identifier: String): Map<String, Any?> {
        return postJsonMap(
            "/api/employee/auth/forgot-password/request-otp",
            mapOf("tenantId" to tenantId?.trim()?.ifBlank { null }, "identifier" to identifier.trim()),
            authRequired = false
        )
    }

    suspend fun forgotPasswordVerifyOtp(tenantId: String?, identifier: String, otp: String): Map<String, Any?> {
        return postJsonMap(
            "/api/employee/auth/forgot-password/verify-otp",
            mapOf("tenantId" to tenantId?.trim()?.ifBlank { null }, "identifier" to identifier.trim(), "otp" to otp.trim()),
            authRequired = false
        )
    }

    suspend fun forgotPasswordReset(
        tenantId: String?,
        identifier: String,
        otp: String,
        verificationToken: String?,
        newPassword: String
    ): Map<String, Any?> {
        return postJsonMap(
            "/api/employee/auth/forgot-password/reset",
            mapOf(
                "tenantId" to tenantId?.trim()?.ifBlank { null },
                "identifier" to identifier.trim(),
                "otp" to otp.trim(),
                "verificationToken" to verificationToken,
                "newPassword" to newPassword
            ),
            authRequired = false
        )
    }

    suspend fun requestChangePasswordOtp(): Map<String, Any?> {
        return postJsonMap("/api/employee/auth/change-password/request-otp", emptyMap<String, String>(), authRequired = true)
    }

    suspend fun verifyChangePasswordOtp(otp: String): Map<String, Any?> {
        return postJsonMap("/api/employee/auth/change-password/verify-otp", mapOf("otp" to otp.trim()), authRequired = true)
    }

    suspend fun changePassword(currentPassword: String, newPassword: String, otp: String?, verificationToken: String?) {
        postJsonMap(
            "/api/employee/auth/change-password",
            mapOf(
                "currentPassword" to currentPassword,
                "newPassword" to newPassword,
                "otp" to otp,
                "verificationToken" to verificationToken
            ),
            authRequired = true
        )
    }

    suspend fun logout() {
        val isAdmin = session.isAdminLoggedIn()
        val path = if (isAdmin) "/api/mobile/admin/auth/logout" else "/api/employee/auth/logout"
        runCatching {
            postJsonMap(path, mapOf("refreshToken" to (session.refreshToken ?: "")), authRequired = true)
        }
        session.clearSession()
    }

    // --- Employee Dashboard, GPS Check-In, Company QR Check-In & Common Check-Out ---
    suspend fun getDashboard(): DashboardResponse = getJson("/api/employee/me/dashboard")

    suspend fun gpsCheckIn(latitude: Double, longitude: Double, accuracyMeters: Double): GpsActionResponse {
        return postJson(
            "/api/employee/attendance/check-in",
            mapOf("latitude" to latitude, "longitude" to longitude, "accuracyMeters" to accuracyMeters),
            authRequired = true
        )
    }

    suspend fun qrCheckIn(qrToken: String): GpsActionResponse {
        return postJson(
            "/api/employee/attendance/qr-check-in",
            mapOf("qrToken" to qrToken.trim()),
            authRequired = true
        )
    }

    suspend fun commonCheckOut(): GpsActionResponse {
        return postJson(
            "/api/employee/attendance/check-out",
            emptyMap<String, Any>(),
            authRequired = true
        )
    }

    // --- QR-Based Computer Web Login Approval ---
    suspend fun inspectWebLoginQr(qrToken: String): QrLoginInspectResponse {
        return postJson(
            "/api/qr-login/inspect",
            mapOf("qrToken" to qrToken.trim()),
            authRequired = true
        )
    }

    suspend fun approveWebLoginQr(qrToken: String): Map<String, Any?> {
        return postJsonMap(
            "/api/qr-login/approve",
            mapOf("qrToken" to qrToken.trim(), "biometricVerified" to true),
            authRequired = true
        )
    }

    suspend fun rejectWebLoginQr(qrToken: String): Map<String, Any?> {
        return postJsonMap(
            "/api/qr-login/reject",
            mapOf("qrToken" to qrToken.trim()),
            authRequired = true
        )
    }

    suspend fun getAttendanceHistory(year: Int? = null, month: Int? = null): AttendanceHistoryResponse {
        val query = if (year != null && month != null) "?year=$year&month=$month" else ""
        return getJson("/api/employee/attendance/history$query")
    }

    suspend fun getLeaveHistory(): List<LeaveApplicationDto> {
        val raw = executeRaw("GET", "/api/employee/leave/history", null, authRequired = true)
        val type = object : TypeToken<List<LeaveApplicationDto>>() {}.type
        return gson.fromJson(raw, type)
    }

    suspend fun applyLeave(leaveType: String, startDate: String, endDate: String, reason: String): LeaveApplicationDto {
        return postJson(
            "/api/employee/leave/apply",
            mapOf(
                "leaveType" to leaveType,
                "startDate" to startDate.trim(),
                "endDate" to endDate.trim(),
                "reason" to reason.trim()
            ),
            authRequired = true
        )
    }

    suspend fun cancelLeave(leaveId: Long): LeaveApplicationDto {
        return postJson("/api/employee/leave/$leaveId/cancel", emptyMap<String, String>(), authRequired = true)
    }

    suspend fun getNotifications(): NotificationsResponse = getJson("/api/employee/notifications")

    suspend fun markNotificationRead(id: Long) {
        patchJson("/api/employee/notifications/$id/read")
    }

    suspend fun getProfile(): ProfileFullResponse = getJson("/api/employee/me")

    suspend fun getSalary(): SalaryResponse = getJson("/api/employee/me/salary")

    // --- Admin Management ---

    suspend fun adminGetTodayAttendance(): List<AttendanceRecordDto> {
        // API returns a JSON array directly — parse as List, not a wrapper object
        val raw = executeRaw("GET", "/api/admin/emp-mgmt/attendance", null, authRequired = true)
        val type = object : TypeToken<List<AttendanceRecordDto>>() {}.type
        return gson.fromJson(raw, type) ?: emptyList()
    }

    suspend fun adminGetPendingLeaves(): List<AdminLeaveDto> {
        // API returns a JSON array directly — parse as List
        val raw = executeRaw("GET", "/api/admin/emp-mgmt/leaves?status=PENDING", null, authRequired = true)
        val type = object : TypeToken<List<AdminLeaveDto>>() {}.type
        return gson.fromJson(raw, type) ?: emptyList()
    }

    suspend fun adminApproveLeave(leaveId: Long, remarks: String = ""): Map<String, Any?> {
        // Correct endpoint is /review with decision field
        return postJsonMap(
            "/api/admin/emp-mgmt/leaves/$leaveId/review",
            mapOf("decision" to "APPROVED", "remarks" to remarks),
            authRequired = true
        )
    }

    suspend fun adminRejectLeave(leaveId: Long, remarks: String): Map<String, Any?> {
        // Correct endpoint is /review with decision field
        return postJsonMap(
            "/api/admin/emp-mgmt/leaves/$leaveId/review",
            mapOf("decision" to "REJECTED", "remarks" to remarks),
            authRequired = true
        )
    }

    suspend fun adminGetEmployees(): List<AdminUnifiedEmployeeDto> {
        // API returns List<Map<String,Object>> — use AdminUnifiedEmployeeDto that matches exact field names
        val raw = executeRaw("GET", "/api/admin/emp-mgmt/employees", null, authRequired = true)
        val type = object : TypeToken<List<AdminUnifiedEmployeeDto>>() {}.type
        return gson.fromJson(raw, type) ?: emptyList()
    }

    suspend fun adminGetDashboard(): AdminDashboardResponse {
        return getJsonAdmin("/api/admin/dashboard")
    }

    private suspend inline fun <reified T> getJsonAdmin(path: String): T {
        val raw = executeRaw("GET", path, null, authRequired = true)
        return gson.fromJson(raw, T::class.java)
    }

    private suspend inline fun <reified T> getJson(path: String): T {
        val raw = executeRaw("GET", path, null, authRequired = true)
        return gson.fromJson(raw, T::class.java)
    }

    private suspend inline fun <reified T> postJson(path: String, bodyObj: Any, authRequired: Boolean): T {
        val raw = executeRaw("POST", path, gson.toJson(bodyObj), authRequired)
        return gson.fromJson(raw, T::class.java)
    }

    private suspend fun postJsonMap(path: String, bodyObj: Any, authRequired: Boolean): Map<String, Any?> {
        val raw = executeRaw("POST", path, gson.toJson(bodyObj), authRequired)
        val type = object : TypeToken<Map<String, Any?>>() {}.type
        return gson.fromJson(raw, type) ?: emptyMap()
    }

    private suspend fun patchJson(path: String) {
        executeRaw("PATCH", path, "{}", authRequired = true)
    }

    private suspend fun executeRaw(
        method: String,
        path: String,
        jsonBody: String?,
        authRequired: Boolean,
        retried: Boolean = false
    ): String = withContext(Dispatchers.IO) {
        val url = "${session.baseUrl}$path"
        val builder = Request.Builder().url(url)
        if (authRequired && !session.accessToken.isNullOrBlank()) {
            builder.header("Authorization", "Bearer ${session.accessToken}")
        }
        when (method) {
            "POST" -> builder.post((jsonBody ?: "{}").toRequestBody(jsonMedia))
            "PATCH" -> builder.patch((jsonBody ?: "{}").toRequestBody(jsonMedia))
            else -> builder.get()
        }

        val response = try {
            client.newCall(builder.build()).execute()
        } catch (e: IOException) {
            throw ApiException(0, "NETWORK_ERROR", "Cannot reach OTMS server at ${session.baseUrl}: ${e.localizedMessage ?: "Network error"}")
        }

        if (response.code == 401 && authRequired && !retried && !path.contains("/auth/")) {
            response.close()
            if (tryRefreshToken()) {
                return@withContext executeRaw(method, path, jsonBody, authRequired = true, retried = true)
            }
            session.clearSession()
            throw ApiException(401, "SESSION_EXPIRED", "Session expired. Please sign in again.")
        }

        val bodyStr = response.body?.string().orEmpty()
        if (!response.isSuccessful) {
            val err = runCatching { gson.fromJson(bodyStr, ApiErrorBody::class.java) }.getOrNull()
            throw ApiException(
                response.code,
                err?.code,
                err?.message ?: "Request failed (${response.code})"
            )
        }
        bodyStr
    }

    private fun tryRefreshToken(): Boolean {
        val refresh = session.refreshToken ?: return false
        val isAdmin = session.isAdminLoggedIn()
        val body = gson.toJson(mapOf("refreshToken" to refresh)).toRequestBody(jsonMedia)
        val url = if (isAdmin) "${session.baseUrl}/api/mobile/admin/auth/refresh" else "${session.baseUrl}/api/employee/auth/refresh"
        val req = Request.Builder().url(url).post(body).build()
        return runCatching {
            client.newCall(req).execute().use { res ->
                if (!res.isSuccessful) return false
                val bodyStr = res.body?.string().orEmpty()
                if (isAdmin) {
                    val data = gson.fromJson(bodyStr, AdminLoginResponse::class.java)
                    session.saveAdminSession(data.token, data.refreshToken, data.user)
                } else {
                    val data = gson.fromJson(bodyStr, LoginResponse::class.java)
                    session.saveEmployeeSession(data.accessToken, data.refreshToken, data.employee)
                }
                true
            }
        }.getOrDefault(false)
    }
}
