package com.otms.employeeportal.authentication;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import java.util.List;
import java.util.Optional;

public interface EmployeeAccountRepository extends JpaRepository<EmployeeAccount, Long> {
    Optional<EmployeeAccount> findByEmployeeCodeIgnoreCase(String employeeCode);
    Optional<EmployeeAccount> findByTenantIdAndEmployeeCodeIgnoreCase(String tenantId, String employeeCode);
    List<EmployeeAccount> findAllByEmployeeCodeIgnoreCase(String employeeCode);
    List<EmployeeAccount> findByTenantId(String tenantId);
    Optional<EmployeeAccount> findByIdAndTenantId(Long id, String tenantId);
    Optional<EmployeeAccount> findByExternalEmployeeId(String externalEmployeeId);
    boolean existsByTenantIdAndEmployeeCodeIgnoreCase(String tenantId, String employeeCode);
    boolean existsByExternalEmployeeId(String externalEmployeeId);

    @Query("SELECT DISTINCT a.tenantId FROM EmployeeAccount a")
    List<String> findAllDistinctTenantIds();

    List<EmployeeAccount> findByTenantIdAndAccountStatus(String tenantId, String accountStatus);
}
