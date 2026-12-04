package com.wrinklewars.repositories;

import com.wrinklewars.entities.Trade;
import jakarta.persistence.LockModeType;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/**
 * Provides Spring Data persistence operations for trade records, including the queries declared below.
 */
public interface TradeRepository extends JpaRepository<Trade, Long> {
    /** Acquires a write lock on the trade before changing its state or transferring cards. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select s from Trade s where s.id = :id")
    Optional<Trade> findForUpdate(@Param("id") Long id);
}
