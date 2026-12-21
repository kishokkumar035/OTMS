package com.otms.attendance.repository;

import com.otms.attendance.model.Employee;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface EmployeeRepository extends MongoRepository<Employee, String> {
    List<Employee> findAllByOrderByEmployeeNumberAsc();
    List<Employee> findAllByOrderByEmployeeNumberDesc();
    List<Employee> findByStatusOrderByNameAsc(String status);
    Optional<Employee> findTopByOrderByEmployeeNumberDesc();
    long countByStatus(String status);

    // Tenant-scoped queries
    List<Employee> findByTenantIdOrderByEmployeeNumberAsc(String tenantId);
    List<Employee> findByTenantIdOrderByEmployeeNumberDesc(String tenantId);
    List<Employee> findByTenantIdAndStatusOrderByNameAsc(String tenantId, String status);
    Optional<Employee> findTopByTenantIdOrderByEmployeeNumberDesc(String tenantId);
    Optional<Employee> findByIdAndTenantId(String id, String tenantId);
    long countByTenantId(String tenantId);
    void deleteByTenantId(String tenantId);
}
