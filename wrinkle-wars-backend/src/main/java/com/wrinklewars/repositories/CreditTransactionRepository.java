package com.wrinklewars.repositories;

import com.wrinklewars.entities.CreditTransaction;
import org.springframework.data.jpa.repository.JpaRepository;

/**
 * Provides Spring Data persistence operations for credit transaction records, including the queries declared below.
 */
public interface CreditTransactionRepository extends JpaRepository<CreditTransaction, Long> {
    java.util.List<com.wrinklewars.entities.CreditTransaction> findByUserIdOrderByCreatedAtDesc(Integer userId);
    /** Positive player rewards in a half-open calendar-day interval, excluding purchases and adjustments. */
    @org.springframework.data.jpa.repository.Query("select coalesce(sum(t.amount),0) from CreditTransaction t where t.userId=:uid and t.amount>0 and t.transactionTypeReference.name in ('DAILY_LOGIN','CHALLENGE_REWARD') and t.createdAt>=:start and t.createdAt<:end")
    long sumDailyRewards(@org.springframework.data.repository.query.Param("uid") Integer uid,
        @org.springframework.data.repository.query.Param("start") java.time.Instant start,
        @org.springframework.data.repository.query.Param("end") java.time.Instant end);

}

