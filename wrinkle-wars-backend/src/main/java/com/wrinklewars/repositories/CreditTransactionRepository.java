package com.wrinklewars.repositories;

import com.wrinklewars.entities.CreditTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides Spring Data persistence operations for credit transaction records, including the queries declared below.
 */
public interface CreditTransactionRepository extends JpaRepository<CreditTransaction, Long> {
    java.util.List<com.wrinklewars.entities.CreditTransaction> findByUserIdOrderByCreatedAtDesc(Integer userId);

}

