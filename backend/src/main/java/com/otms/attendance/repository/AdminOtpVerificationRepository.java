package com.otms.attendance.repository;

import com.otms.attendance.model.AdminOtpVerification;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface AdminOtpVerificationRepository extends MongoRepository<AdminOtpVerification, String> {
    Optional<AdminOtpVerification> findTopByUserIdAndPurposeAndUsedFalseOrderByCreatedAtDesc(String userId, String purpose);
    Optional<AdminOtpVerification> findByVerifyTokenHashAndUsedFalse(String verifyTokenHash);
    List<AdminOtpVerification> findByUserIdAndPurposeAndUsedFalse(String userId, String purpose);
    long countByUserIdAndCreatedAtAfter(String userId, Instant after);
}
