package com.ridehailing.ridehailinglogistics.repository;

import com.ridehailing.ridehailinglogistics.entity.EmailVerification;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

public interface EmailVerificationRepository extends JpaRepository<EmailVerification, Long> {
    Optional<EmailVerification> findTopByEmailAndCodeAndUsedFalseAndExpiresAtAfterOrderByIdDesc(
            String email, String code, LocalDateTime now);

    List<EmailVerification> findAllByEmailAndUsedFalse(String email);
}