package com.otms.attendance.repository;

import com.otms.attendance.model.Tenant;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface TenantRepository extends MongoRepository<Tenant, String> {
    Optional<Tenant> findByTenantIdIgnoreCase(String tenantId);
    boolean existsByTenantIdIgnoreCase(String tenantId);
    List<Tenant> findAllByOrderByCreatedAtDesc();
}
