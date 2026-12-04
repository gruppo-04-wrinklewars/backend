package com.wrinklewars.repositories;

import com.wrinklewars.entities.OfferedTradeCard;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

/**
 * Provides Spring Data persistence operations for offered trade card records, including the queries declared below.
 */
public interface OfferedTradeCardRepository extends JpaRepository<OfferedTradeCard, Long> {
    List<OfferedTradeCard> findByTradeId(Long tradeId);
}
