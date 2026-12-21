package com.otms.employeeportal.qrlogin;

import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface QrLoginChallengeRepository extends JpaRepository<QrLoginChallenge, Long> {
    Optional<QrLoginChallenge> findByChallengeId(String challengeId);
}
