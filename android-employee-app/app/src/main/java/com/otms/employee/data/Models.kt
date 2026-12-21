package com.otms.employee.data

data class WorkplaceLocationDto(
    val id: Long? = null,
    val locationCode: String? = null,
    val name: String? = null,
    val address: String? = null,
    val latitude: Double = 0.0,
    val longitude: Double = 0.0,
    val radiusMeters: Double = 50.0,
    val maxAccuracyMeters: Double = 500.0,
    val active: Boolean = true
)

data class EmployeeUserDto(
    val accountId: Long? = null,
    val tenantId: String? = null,
    val companyName: String? = null,
    val externalEmployeeId: String? = null,
    val employeeCode: String? = null,
    val fullName: String? = null,
    val email: String? = null,
    val phone: String? = null,
    val department: String? = null,
    val designation: String? = null,
    val employmentStatus: String? = null,
    val accountStatus: String? = null,
    val mustChangePassword: Boolean = false,
    val assignedWorkplace: WorkplaceLocationDto? = null
)

data class AdminUserDto(
    val id: String? = null,
    val username: String? = null,
    val fullName: String? = null,
    val role: String? = null,
    val tenantId: String? = null,
    val companyName: String? = null
)

data class LoginResponse(
    val accessToken: String? = null,
    val refreshToken: String? = null,
    val expiresInMs: Long? = null,
    val employee: EmployeeUserDto? = null
)

data class AdminLoginResponse(
    val token: String? = null,
    val refreshToken: String? = null,
    val user: AdminUserDto? = null
)

data class AttendanceRecordDto(
    val id: Long? = null,
    val subjectType: String? = null,
    val subjectId: String? = null,
    val employeeName: String? = null,
    val department: String? = null,
    val attendanceDate: String? = null,
    val checkInTime: String? = null,
    val checkOutTime: String? = null,
    val totalWorkingMinutes: Int? = null,
    val status: String? = null,
    val gpsVerified: Boolean = false,
    val verificationStatus: String? = null,
    val checkInDistanceMeters: Double? = null,
    val checkOutDistanceMeters: Double? = null,
    val checkInAccuracyMeters: Double? = null,
    val workplaceName: String? = null,
    val source: String? = null,
    val manualReason: String? = null,
    val shiftName: String? = null,
    val lateMinutes: Int? = null,
    val overtimeMinutes: Int? = null
)

data class ShiftDetailsDto(
    val id: Long? = null,
    val name: String? = null,
    val startTime: String? = null,
    val endTime: String? = null,
    val overnight: Boolean = false,
    val graceMinutes: Int = 15
)

data class UpcomingReminderDto(
    val type: String? = null,
    val title: String? = null,
    val localTime: String? = null,
    val date: String? = null,
    val message: String? = null
)

data class ShiftInfoDto(
    val timezone: String? = null,
    val assigned: Boolean = false,
    val isWorkingDayToday: Boolean = true,
    val shift: ShiftDetailsDto? = null,
    val upcomingReminders: List<UpcomingReminderDto> = emptyList()
)

data class DashboardCardsDto(
    val todayStatus: String? = null,
    val checkInTime: String? = null,
    val checkOutTime: String? = null,
    val totalPresentDays: Long = 0,
    val totalAbsentDays: Long = 0,
    val approvedLeaves: Long = 0,
    val pendingLeaveRequests: Long = 0
)

data class DashboardResponse(
    val today: String? = null,
    val employee: EmployeeUserDto? = null,
    val todayAttendance: AttendanceRecordDto? = null,
    val cards: DashboardCardsDto? = null,
    val unreadNotifications: Long = 0,
    val shiftInfo: ShiftInfoDto? = null,
    val recentNotifications: List<NotificationItemDto> = emptyList()
)

data class GpsActionResponse(
    val message: String? = null,
    val method: String? = null,
    val distanceMeters: Double? = null,
    val allowedRadiusMeters: Double? = null,
    val record: AttendanceRecordDto? = null
)

data class AttendanceSummaryDto(
    val totalRecords: Long = 0,
    val presentDays: Long = 0,
    val absentDays: Long = 0,
    val halfDays: Long = 0,
    val gpsVerifiedCount: Long = 0,
    val qrVerifiedCount: Long = 0,
    val totalWorkingMinutes: Long = 0
)

data class AttendanceHistoryResponse(
    val records: List<AttendanceRecordDto> = emptyList(),
    val summary: AttendanceSummaryDto? = null
)

data class LeaveApplicationDto(
    val id: Long = 0,
    val employeeCode: String? = null,
    val employeeName: String? = null,
    val leaveType: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val totalDays: Int = 0,
    val reason: String? = null,
    val status: String? = null,
    val adminRemarks: String? = null,
    val createdAt: String? = null
)

data class NotificationItemDto(
    val id: Long = 0,
    val title: String? = null,
    val description: String? = null,
    val category: String? = null,
    val read: Boolean = false,
    val createdAt: String? = null
)

data class NotificationsResponse(
    val unreadCount: Long = 0,
    val notifications: List<NotificationItemDto> = emptyList()
)

data class SalaryPlaceholderDto(
    val key: String? = null,
    val title: String? = null,
    val status: String? = null
)

data class SalaryResponse(
    val employeeCode: String? = null,
    val status: String? = null,
    val message: String? = null,
    val placeholders: List<SalaryPlaceholderDto> = emptyList()
)

data class ProfileFullResponse(
    val employee: EmployeeUserDto? = null,
    val personal: PersonalProfileDto? = null
)

data class PersonalProfileDto(
    val personalEmail: String? = null,
    val personalPhone: String? = null,
    val emergencyContactName: String? = null,
    val emergencyContactPhone: String? = null,
    val addressLine: String? = null,
    val bio: String? = null
)

data class QrLoginInspectResponse(
    val challengeId: String? = null,
    val portalType: String? = null,
    val status: String? = null,
    val expiresAt: String? = null,
    val requesterIp: String? = null,
    val requesterUa: String? = null,
    val accountCode: String? = null,
    val accountName: String? = null,
    val tenantId: String? = null
)

data class ApiErrorBody(
    val message: String? = null,
    val code: String? = null
)

// ── Admin management DTOs ─────────────────────────────────────────────────────

data class AdminAttendanceListResponse(
    val content: List<AttendanceRecordDto> = emptyList(),
    val totalElements: Long = 0
)

data class AdminLeaveDto(
    val id: Long = 0,
    val employeeCode: String? = null,
    val employeeName: String? = null,
    val leaveType: String? = null,
    val startDate: String? = null,
    val endDate: String? = null,
    val totalDays: Int = 0,
    val reason: String? = null,
    val status: String? = null,
    val adminRemarks: String? = null,
    val createdAt: String? = null
)

/**
 * Matches the exact JSON keys returned by
 * GET /api/admin/emp-mgmt/employees  (listUnifiedEmployees in AdminIntegrationService).
 *
 * Key differences from EmployeeUserDto:
 *   "name"             instead of "fullName"
 *   "canonicalEmpCode" instead of "employeeCode"
 *   "portalEmployeeId" is the portal-assigned employee code
 *   "accountStatus"    "ACTIVE" / "DEACTIVATED" / "NOT_PROVISIONED"
 *   "employmentStatus" from the MongoDB core directory
 *   "hasPortalAccount" boolean
 */
data class AdminUnifiedEmployeeDto(
    val externalEmployeeId: String? = null,
    val employeeNumber: Long? = null,
    val canonicalEmpCode: String? = null,       // e.g. "EMP-00001"
    val portalEmployeeId: String? = null,        // portal login ID
    val accountId: Long? = null,
    val hasPortalAccount: Boolean = false,
    val accountStatus: String? = null,           // ACTIVE / DEACTIVATED / NOT_PROVISIONED
    val mustChangePassword: Boolean = false,
    val lastLoginAt: String? = null,
    val name: String? = null,                    // display name  ← was "fullName"
    val email: String? = null,
    val phone: String? = null,
    val department: String? = null,
    val designation: String? = null,
    val employmentStatus: String? = null,
    val joinDate: String? = null,
    val tenantId: String? = null,
    val assignedLocation: WorkplaceLocationDto? = null
)

data class AdminEmployeeListResponse(
    val content: List<EmployeeUserDto> = emptyList(),
    val totalElements: Long = 0
)

data class AdminDashboardResponse(
    val totalEmployees: Long? = null,
    val presentToday: Long? = null,
    val absentToday: Long? = null,
    val pendingLeaves: Long? = null,
    val onLeaveToday: Long? = null
)
