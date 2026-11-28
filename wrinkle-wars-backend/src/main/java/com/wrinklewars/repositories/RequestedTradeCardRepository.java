package com.wrinklewars.repositories;

import com.wrinklewars.entities.RequestedTradeCard;
import org.springframework.data.jpa.repository.JpaRepository;
import java.util.List;

public interface RequestedTradeCardRepository extends JpaRepository<RequestedTradeCard, Long> {
    List<RequestedTradeCard> findByTradeId(Long tradeId);
}
