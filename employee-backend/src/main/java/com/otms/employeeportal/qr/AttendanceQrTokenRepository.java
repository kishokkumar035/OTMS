package com.otms.employeeportal.qr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface AttendanceQrTokenRepository extends JpaRepository<AttendanceQrToken, Long> {
    Optional<AttendanceQrToken> findByTokenId(String tokenId);
    List<AttendanceQrToken> findByTenantIdAndRevokedFalse(String tenantId);
    List<AttendanceQrToken> findTop25ByTenantIdOrderByCreatedAtDesc(String tenantId);
}
