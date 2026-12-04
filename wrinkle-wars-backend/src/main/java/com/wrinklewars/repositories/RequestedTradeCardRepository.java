package com.wrinklewars.repositories;

import com.wrinklewars.entities.RequestedTradeCard;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

/**
 * Provides Spring Data persistence operations for requested trade card records, including the queries declared below.
 */
public interface RequestedTradeCardRepository extends JpaRepository<RequestedTradeCard, Long> {
    List<RequestedTradeCard> findByTradeId(Long tradeId);
}
