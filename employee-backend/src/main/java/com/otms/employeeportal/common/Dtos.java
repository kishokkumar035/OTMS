package com.otms.employeeportal.common;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;

public final class Dtos {
    private Dtos() {}

    // --- Authentication ---
    public record EmployeeLoginRequest(
            String tenantId,
            @NotBlank(message = "Employee ID is required.") String employeeId,
            @NotBlank(message = "Password is required.") String password
    ) {}

    public record RefreshTokenRequest(@NotBlank(message = "Refresh token is required.") String refreshToken) {}

    public record ForgotPasswordRequest(
            String tenantId,
            @NotBlank(message = "Employee ID is required.") String employeeId
    ) {}

    public record ResetPasswordRequest(
            @NotBlank(message = "Reset token is required.") String token,
            @NotBlank(message = "New password is required.") @Size(min = 8, message = "Password must be at least 8 characters.") String newPassword
    ) {}

    public record ChangePasswordRequest(
            @NotBlank(message = "Current password is required.") String currentPassword,
            @NotBlank(message = "New password is required.") @Size(min = 8, message = "Password must be at least 8 characters.") String newPassword,
            String otp,
            String verificationToken
    ) {
        public ChangePasswordRequest(String currentPassword, String newPassword) {
            this(currentPassword, newPassword, null, null);
        }
    }

    public record OtpPasswordForgotRequest(
            String tenantId,
            @NotBlank(message = "Employee ID or registered email is required.") String identifier
    ) {}

    public record OtpVerifyRequest(
            String tenantId,
            String identifier,
            @NotBlank(message = "6-digit OTP is required.") String otp
    ) {}

    public record OtpPasswordResetRequest(
            String tenantId,
            @NotBlank(message = "Employee ID or registered email is required.") String identifier,
            String otp,
            String verificationToken,
            @NotBlank(message = "New password is required.") @Size(min = 8, message = "Password must be at least 8 characters.") String newPassword
    ) {}

    public record EmployeeUserDto(
            Long accountId,
            String tenantId,
            String companyName,
            String externalEmployeeId,
            String employeeCode,
            String fullName,
            String email,
            String phone,
            String department,
            String designation,
            String joinDate,
            String employmentStatus,
            String accountStatus,
            boolean mustChangePassword,
            WorkplaceLocationDto assignedWorkplace
    ) {}

    public record LoginResponse(
            String accessToken,
            String refreshToken,
            long expiresInMs,
            EmployeeUserDto employee
    ) {}

    // --- Profile & Preferences ---
    public record UpdatePersonalProfileRequest(
            @Email(message = "Enter a valid personal email.") String personalEmail,
            @Size(max = 40) String personalPhone,
            @Size(max = 120) String emergencyContactName,
            @Size(max = 40) String emergencyContactPhone,
            @Size(max = 500) String addressLine,
            @Size(max = 500) String bio,
            String theme,
            Boolean emailNotifications,
            Boolean portalNotifications
    ) {}

    // --- Locations ---
    public record WorkplaceLocationDto(
            Long id,
            String locationCode,
            String name,
            String address,
            double latitude,
            double longitude,
            double radiusMeters,
            double maxAccuracyMeters,
            boolean active
    ) {}

    public record WorkplaceLocationRequest(
            @NotBlank(message = "Location code is required.") String locationCode,
            @NotBlank(message = "Location name is required.") String name,
            String address,
            @NotNull @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
            @NotNull @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
            @Positive Double radiusMeters,
            @Positive Double maxAccuracyMeters,
            Boolean active
    ) {}

    public record AssignWorkplaceRequest(
            @NotBlank(message = "Employee ID or subject ID is required.") String subjectId,
            @NotNull(message = "Location ID is required.") Long locationId
    ) {}

    // --- GPS & QR Attendance ---
    public record GpsAttendanceRequest(
            @NotNull(message = "Latitude is required.") @DecimalMin("-90.0") @DecimalMax("90.0") Double latitude,
            @NotNull(message = "Longitude is required.") @DecimalMin("-180.0") @DecimalMax("180.0") Double longitude,
            @NotNull(message = "GPS accuracy is required.") @Positive(message = "GPS accuracy must be positive.") Double accuracyMeters
    ) {}

    public record QrCheckInRequest(
            @NotBlank(message = "QR token is required.") String qrToken
    ) {}

    public record CheckOutRequest(
            Double latitude,
            Double longitude,
            Double accuracyMeters
    ) {}

    public record AttendanceRecordDto(
            Long id,
            String subjectType,
            String subjectId,
            String employeeName,
            String department,
            LocalDate attendanceDate,
            Instant checkInTime,
            Instant checkOutTime,
            Integer totalWorkingMinutes,
            String status,
            boolean gpsVerified,
            String verificationStatus,
            Double checkInDistanceMeters,
            Double checkOutDistanceMeters,
            Double checkInAccuracyMeters,
            String workplaceName,
            String source,
            String manualReason,
            String modifiedByAdminId,
            Instant modifiedAt,
            String qrTokenId,
            Long shiftId,
            String shiftName,
            Integer lateMinutes,
            Integer overtimeMinutes
    ) {}

    public record ManualAttendanceCorrectionRequest(
            @NotBlank(message = "Employee ID is required.") String employeeCode,
            @NotNull(message = "Attendance date is required.") LocalDate attendanceDate,
            String checkInTimeIso,
            String checkOutTimeIso,
            @NotBlank(message = "Attendance status is required.") String status,
            @NotBlank(message = "Reason for manual correction is required.") String reason,
            Boolean confirmOverrideGps
    ) {}

    // --- Leave ---
    public record LeaveReviewRequest(
            @NotBlank(message = "Decision is required (APPROVED or REJECTED).") String decision,
            String remarks
    ) {}

    public record LeaveApplicationDto(
            Long id,
            String employeeCode,
            String employeeName,
            String department,
            String leaveType,
            LocalDate startDate,
            LocalDate endDate,
            int totalDays,
            String reason,
            String documentName,
            boolean hasDocument,
            String status,
            String adminRemarks,
            String reviewedByAdminId,
            Instant reviewedAt,
            Instant createdAt
    ) {}

    // --- Admin Account Provisioning ---
    public record ProvisionEmployeeAccountRequest(
            @NotBlank(message = "External employee ID is required.") String externalEmployeeId,
            String customEmployeeCode,
            @NotBlank(message = "Initial password is required.") @Size(min = 8, message = "Password must be at least 8 characters.") String initialPassword,
            Long locationId,
            Boolean mustChangePassword
    ) {}

    public record ResetEmployeePasswordByAdminRequest(
            @NotBlank(message = "New password is required.") @Size(min = 8, message = "Password must be at least 8 characters.") String newPassword,
            Boolean mustChangePassword
    ) {}

    public record AccountStatusRequest(@NotBlank String status) {}

    public record AnnouncementRequest(
            @NotBlank String title,
            @NotBlank String description,
            String targetEmployeeCode
    ) {}
}
