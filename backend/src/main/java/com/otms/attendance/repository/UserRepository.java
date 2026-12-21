package com.otms.attendance.repository;

import com.otms.attendance.model.User;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface UserRepository extends MongoRepository<User, String> {
    Optional<User> findByUsername(String username);
    Optional<User> findByUsernameIgnoreCase(String username);
    List<User> findAllByEmailIgnoreCase(String email);
    List<User> findByTenantId(String tenantId);
    long countByTenantId(String tenantId);
}
