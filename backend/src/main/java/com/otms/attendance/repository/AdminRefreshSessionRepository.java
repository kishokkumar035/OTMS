package com.otms.attendance.repository;

import com.otms.attendance.model.AdminRefreshSession;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface AdminRefreshSessionRepository extends MongoRepository<AdminRefreshSession, String> {
    Optional<AdminRefreshSession> findByTokenHash(String tokenHash);
    List<AdminRefreshSession> findByUserIdAndRevokedFalse(String userId);
}
