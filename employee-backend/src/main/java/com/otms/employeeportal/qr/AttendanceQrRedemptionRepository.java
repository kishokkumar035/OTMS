package com.otms.employeeportal.qr;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface AttendanceQrRedemptionRepository extends JpaRepository<AttendanceQrRedemption, Long> {
    boolean existsByTokenIdAndEmployeeCodeIgnoreCase(String tokenId, String employeeCode);
    List<AttendanceQrRedemption> findTop50ByTenantIdOrderByRedeemedAtDesc(String tenantId);
}
