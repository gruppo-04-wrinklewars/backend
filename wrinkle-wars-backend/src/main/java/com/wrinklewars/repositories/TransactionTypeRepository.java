package com.wrinklewars.repositories;

import com.wrinklewars.entities.TransactionType;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides Spring Data persistence operations for transaction type records, including the queries declared below.
 */
public interface TransactionTypeRepository extends JpaRepository<TransactionType, Integer> {
}
