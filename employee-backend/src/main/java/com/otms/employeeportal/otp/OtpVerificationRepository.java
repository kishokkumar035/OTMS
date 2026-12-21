package com.otms.employeeportal.otp;

import org.springframework.data.jpa.repository.JpaRepository;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface OtpVerificationRepository extends JpaRepository<OtpVerification, Long> {
    Optional<OtpVerification> findTopByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndPurposeAndUsedFalseOrderByCreatedAtDesc(
            String tenantId, String subjectType, String subjectId, String purpose);

    Optional<OtpVerification> findByVerifyTokenHashAndUsedFalse(String verifyTokenHash);

    List<OtpVerification> findByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndPurposeAndUsedFalse(
            String tenantId, String subjectType, String subjectId, String purpose);

    long countByTenantIdAndSubjectTypeAndSubjectIdIgnoreCaseAndCreatedAtAfter(
            String tenantId, String subjectType, String subjectId, Instant after);
}
