package com.ridehailing.ridehailinglogistics.repository;

import com.ridehailing.ridehailinglogistics.entity.Refund;
import org.springframework.data.jpa.repository.JpaRepository;

public interface RefundRepository extends JpaRepository<Refund, Long> {
}