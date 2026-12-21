package com.otms.employeeportal.location;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;
import java.util.Optional;

public interface WorkplaceLocationRepository extends JpaRepository<WorkplaceLocation, Long> {
    Optional<WorkplaceLocation> findByTenantIdAndLocationCodeIgnoreCase(String tenantId, String locationCode);
    Optional<WorkplaceLocation> findByIdAndTenantId(Long id, String tenantId);
    List<WorkplaceLocation> findByTenantIdOrderByNameAsc(String tenantId);
    List<WorkplaceLocation> findByTenantIdAndActiveTrueOrderByNameAsc(String tenantId);
}
