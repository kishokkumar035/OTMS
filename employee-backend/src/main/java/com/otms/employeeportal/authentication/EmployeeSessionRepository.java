package com.otms.employeeportal.authentication;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface EmployeeSessionRepository extends JpaRepository<EmployeeSession, Long> {
    Optional<EmployeeSession> findByRefreshTokenHash(String refreshTokenHash);
    List<EmployeeSession> findByAccountIdAndRevokedFalse(Long accountId);
}
