package com.wrinklewars.repositories;

import com.wrinklewars.entities.CreditTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CreditTransactionRepository extends JpaRepository<CreditTransaction, Long> {
    java.util.List<com.wrinklewars.entities.CreditTransaction> findByUserIdOrderByCreatedAtDesc(Integer userId);

}

