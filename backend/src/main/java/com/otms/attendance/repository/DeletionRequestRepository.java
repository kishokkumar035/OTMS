package com.otms.attendance.repository;

import com.otms.attendance.model.DeletionRequest;
import com.otms.attendance.model.DeletionRequest.Status;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;

public interface DeletionRequestRepository extends MongoRepository<DeletionRequest, String> {
    List<DeletionRequest> findAllByOrderByCreatedAtDesc();
    List<DeletionRequest> findByStatusOrderByCreatedAtDesc(Status status);
    List<DeletionRequest> findByTenantIdOrderByCreatedAtDesc(String tenantId);
    long countByStatus(Status status);
    boolean existsByRequestingUserIdAndStatus(String userId, Status status);
}
