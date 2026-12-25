package com.ridehailing.ridehailinglogistics.repository;

import com.ridehailing.ridehailinglogistics.entity.WalletTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

public interface WalletTransactionRepository extends JpaRepository<WalletTransaction, Long> {
}