package com.otms.employeeportal.shift;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface WorkShiftRepository extends JpaRepository<WorkShift, Long> {
    List<WorkShift> findByTenantIdOrderByStartTimeAsc(String tenantId);
    Optional<WorkShift> findByIdAndTenantId(Long id, String tenantId);
    Optional<WorkShift> findByTenantIdAndNameIgnoreCase(String tenantId, String name);
}
