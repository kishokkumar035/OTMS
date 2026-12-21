package com.otms.attendance.dto;

import java.util.List;

public class Dtos {

    public record LoginRequest(String username, String password) {}

    public record RefreshRequest(String refreshToken) {}

    public record RegisterAdminRequest(
            String companyName,
            String industry,
            String companyEmail,
            String companyPhone,
            String companyAddress,
            String kioskPin,
            String username,
            String password,
            String fullName,
            String email,
            String phone,
            String department,
            String designation
    ) {}

    public record UserProfile(String id, String username, String fullName, String role, String tenantId, String companyName) {
        public UserProfile(String id, String username, String fullName, String role) {
            this(id, username, fullName, role, "TNT-DEFAULT", "OTMS");
        }
    }

    public record LoginResponse(String token, String refreshToken, UserProfile user) {
        public LoginResponse(String token, UserProfile user) {
            this(token, null, user);
        }
    }

    public record EmployeeRequest(
            String name,
            String email,
            String phone,
            String department,
            String role,
            String status,
            String joinDate
    ) {}

    public record StatusUpdateRequest(String status) {}

    public record AttendanceItemRequest(String employeeId, String status, String remarks) {}

    public record AttendanceBulkRequest(String date, List<AttendanceItemRequest> items) {}

    public record KioskCheckInRequest(String employeeId, String remarks, String tenantId, String kioskPin) {
        public KioskCheckInRequest(String employeeId, String remarks) {
            this(employeeId, remarks, null, null);
        }
    }

    public record KioskPinVerifyRequest(String tenantId, String kioskPin) {}

    public record SettingsRequest(
            String companyName,
            String companyTagline,
            String address,
            String phone,
            String email,
            String workStartTime,
            String workEndTime,
            String appVersion,
            String kioskPin,
            Boolean clearKioskPin
    ) {}

    public record CleanupRequest(String beforeDate) {}

    public record ChangePasswordRequest(String currentPassword, String newPassword, String otp, String verificationToken) {
        public ChangePasswordRequest(String currentPassword, String newPassword) {
            this(currentPassword, newPassword, null, null);
        }
    }

    public record AdminForgotOtpRequest(String identifier) {}
    public record AdminVerifyOtpRequest(String identifier, String otp) {}
    public record AdminResetPasswordOtpRequest(String identifier, String otp, String verificationToken, String newPassword) {}
}
