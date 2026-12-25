package com.ridehailing.ridehailinglogistics.repository;

import com.ridehailing.ridehailinglogistics.entity.Trip;
import org.springframework.data.jpa.repository.JpaRepository;
import java.time.LocalDateTime;
import java.util.List;

public interface TripRepository extends JpaRepository<Trip, String> {
    List<Trip> findByStatus(String status);
    List<Trip> findByStatusAndPaymentExpiresAtBefore(String status, LocalDateTime now);
    List<Trip> findByCustomerIdOrderByCreatedAtDesc(Long customerId);
    List<Trip> findByDriverIdOrderByCreatedAtDesc(Long driverId);
    long countByStatus(String status);
}