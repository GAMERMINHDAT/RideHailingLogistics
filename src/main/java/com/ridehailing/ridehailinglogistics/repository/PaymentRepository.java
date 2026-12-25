package com.ridehailing.ridehailinglogistics.repository;

import com.ridehailing.ridehailinglogistics.entity.Payment;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.Optional;

public interface PaymentRepository extends JpaRepository<Payment, Long> {
    Optional<Payment> findTopByTripIdAndStatusOrderByIdDesc(String tripId, String status);
    Optional<Payment> findTopByTripIdOrderByIdDesc(String tripId);
}