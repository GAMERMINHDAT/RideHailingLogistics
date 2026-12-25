package com.ridehailing.ridehailinglogistics.repository;

import com.ridehailing.ridehailinglogistics.entity.Driver;
import org.springframework.data.jpa.repository.JpaRepository;

public interface DriverRepository extends JpaRepository<Driver, Long> {
}